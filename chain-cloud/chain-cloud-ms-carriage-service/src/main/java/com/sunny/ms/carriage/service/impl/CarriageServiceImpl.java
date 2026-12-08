package com.sunny.ms.carriage.service.impl;

import cn.hutool.core.collection.CollStreamUtil;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.stream.StreamUtil;
import cn.hutool.core.util.ArrayUtil;
import cn.hutool.core.util.EnumUtil;
import cn.hutool.core.util.NumberUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.sunny.chaincloud.api.base.common.AreaFeign;
import com.sunny.chaincloud.common.exception.CCException;
import com.sunny.chaincloud.common.util.ObjectUtil;
import com.sunny.chaincloud.common.util.StrUtil;
import com.sunny.chaincloud.domain.carriage.constant.CarriageConstant;
import com.sunny.chaincloud.domain.carriage.domain.CarriageDTO;
import com.sunny.chaincloud.domain.carriage.domain.WaybillDTO;
import com.sunny.chaincloud.domain.carriage.enums.EconomicRegionEnum;
import com.sunny.ms.carriage.entity.CarriageEntity;
import com.sunny.ms.carriage.enums.CarriageExceptionEnum;
import com.sunny.ms.carriage.mapper.CarriageMapper;
import com.sunny.ms.carriage.service.CarriageService;
import com.sunny.ms.carriage.utils.CarriageUtils;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.math.RoundingMode;
import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

@Slf4j
@Service
public class CarriageServiceImpl extends ServiceImpl<CarriageMapper, CarriageEntity> implements CarriageService {

    private final CarriageMapper carriageMapper;

    public CarriageServiceImpl(CarriageMapper carriageMapper) {
        this.carriageMapper = carriageMapper;
    }

    @Resource
    private AreaFeign areaFeign;

    @Override
    public List<CarriageDTO> findAll() {
        // 构造查询条件
        LambdaQueryWrapper<CarriageEntity> queryWrapper = Wrappers.<CarriageEntity>lambdaQuery()
                //按创建时间倒序
                .orderByDesc(CarriageEntity::getCreated);
        // 查询数据库
        List<CarriageEntity> list = super.list(queryWrapper);

        //转化对象，返回集合数据
        return CollStreamUtil.toList(list, CarriageUtils::toDTO);
    }

    @Override
    public CarriageDTO saveOrUpdate(CarriageDTO carriageDto) {
        //1. 设置查询条件，查询运费模板列表
        LambdaQueryWrapper<CarriageEntity> queryWrapper = Wrappers.<CarriageEntity>lambdaQuery()
                .eq(CarriageEntity::getTemplateType, carriageDto.getTemplateType())
                .eq(CarriageEntity::getTransportType, CarriageConstant.REGULAR_FAST);
        List<CarriageEntity> list = super.list(queryWrapper);

        //2. 判断是否为经济区互寄，如果不是，需要进一步的判断是否重复，如果是，需要判断关联城市是否重复
        if (ObjectUtil.notEqual(carriageDto.getTemplateType(), CarriageConstant.ECONOMIC_ZONE)) {
            if (CollUtil.isNotEmpty(list) && ObjectUtil.isEmpty(carriageDto.getId())) {
                //模板已经存在，数据重复
                throw new CCException(CarriageExceptionEnum.NOT_ECONOMIC_ZONE_REPEAT);
            }
            //更新时判断是否已经存在该类型的模板
            long count = StreamUtil.of(list)
                    .filter(carriageEntity -> ObjectUtil.notEqual(carriageEntity.getId(), carriageDto.getId()))
                    .count();
            if (count > 0) {
                throw new CCException(CarriageExceptionEnum.NOT_ECONOMIC_ZONE_REPEAT);
            }
            //新增或更新
            return this.saveOrUpdateCarriage(carriageDto);
        }

        //3. 经济区互寄，校验关联城市是否有重复
        if (CollUtil.isEmpty(list)) {
            //直接新增或更新
            return this.saveOrUpdateCarriage(carriageDto);
        }

        //判断重复的思路：先将查询出的运费模板中的关联城市收集起来，传入的关联城市是否在此集合中
        //查询其他模板中所有的经济区列表
        List<String> associatedCityList = StreamUtil.of(list)
                //排除掉自己，检查与其他模板是否存在冲突
                .filter(carriageEntity -> ObjectUtil.notEqual(carriageEntity.getId(), carriageDto.getId()))
                //获取关联城市
                .map(CarriageEntity::getAssociatedCity)
                //将关联城市按照逗号分割
                .map(associatedCity -> StrUtil.split(associatedCity, ','))
                //将上面得到的集合展开，得到字符串
                .flatMap(StreamUtil::of)
                //收集到集合中
                .collect(Collectors.toList());

        //取交集，如果存在交集说明重复
        Collection<String> intersection = CollUtil.intersection(associatedCityList, carriageDto.getAssociatedCityList());
        if (CollUtil.isNotEmpty(intersection)) {
            throw new CCException(CarriageExceptionEnum.ECONOMIC_ZONE_CITY_REPEAT);
        }
        //不重复
        return this.saveOrUpdateCarriage(carriageDto);
    }

    private CarriageDTO saveOrUpdateCarriage(CarriageDTO carriageDto) {
        CarriageEntity carriageEntity = CarriageUtils.toEntity(carriageDto);
        boolean result = super.saveOrUpdate(carriageEntity);
        if (result) {
            return CarriageUtils.toDTO(carriageEntity);
        }
        throw new CCException(CarriageExceptionEnum.SAVE_OR_UPDATE_ERROR);
    }

    /**
     * 运费计算
     * @param waybillDTO 运费计算对象
     * @return
     */
    @Override
    public CarriageDTO compute(WaybillDTO waybillDTO) {
        // 根据参数查找运费模板（返回运费模板）
        CarriageEntity carriage = this.findCarriage(waybillDTO);

        // 根据运费模板和运输参数计算出实际计费重量，确保最小重量为1kg
        double computeWeight = this.getComputeWeight(waybillDTO,carriage);

        //计算运费，首重+续重（保留一位小数）
        double expense =carriage.getFirstWeight()+((computeWeight-1)*carriage.getContinuousWeight());
        expense = NumberUtil.round(expense,1).doubleValue();

        //封装对象返回
        CarriageDTO carriageDTO = CarriageUtils.toDTO(carriage);
        carriageDTO.setComputeWeight(computeWeight);
        carriageDTO.setExpense(expense);
        return carriageDTO;
    }

    //计算实际计费重量
    private CarriageEntity findCarriage(WaybillDTO waybillDTO) {
        // 校验是否为同城(起送地点和送达地点)
        if(ObjectUtil.equals(waybillDTO.getReceiverCityId(),waybillDTO.getSenderCityId())){
            //同城(根据模板类型查询模板)
            var carriageEntity = this.findByTemplateType(CarriageConstant.SAME_CITY);
            if(ObjectUtil.isNotEmpty(carriageEntity)){
                return carriageEntity;
            }
        }
        //校验是否为省内(获取收寄件地址省份id)
        var receiverProvinceId=this.areaFeign.get(waybillDTO.getReceiverCityId()).getParentId();
        var senderProvinceId=this.areaFeign.get(waybillDTO.getSenderCityId()).getParentId();
        if(ObjectUtil.equals(receiverProvinceId,senderProvinceId)){
            //查询同省运费模板
            var carriageEntity = this.findByTemplateType(CarriageConstant.SAME_PROVINCE);
            if(ObjectUtil.isNotEmpty(carriageEntity)){
                return carriageEntity;
            }
        }
        //校验是否为经济区互济
        var economicRegionMap = EnumUtil.getEnumMap(EconomicRegionEnum.class); // 转换枚举为map对应关系
        EconomicRegionEnum economicRegionEnum =null;
        for(var regionEnum:economicRegionMap.values()){
            //判断该经济是否全部包含收发件省id
            var result= ArrayUtil.containsAll(regionEnum.getValue(),receiverProvinceId,senderProvinceId);
            if(result){
                //此时是包含的
                economicRegionEnum = regionEnum;
                break;
            }
        }
        if(ObjectUtil.isNotEmpty(economicRegionEnum)){
            //根据类型编码查询
            var queryWrapper =Wrappers
                    .lambdaQuery(CarriageEntity.class)
                    .eq(CarriageEntity::getTemplateType,CarriageConstant.ECONOMIC_ZONE) // 快递地区类型
                    .eq(CarriageEntity::getTransportType,CarriageConstant.REGULAR_FAST) //快递类型（普运，速运）
                    .like(CarriageEntity::getAssociatedCity,economicRegionEnum.getCode());
            var carriageEntity = super.getOne(queryWrapper);
            if(ObjectUtil.isNotEmpty(carriageEntity)){
                return carriageEntity;
            }
        }
        //跨省
        return this.findByTemplateType(CarriageConstant.TRANS_PROVINCE);
    }

    //根据运费模板和运输参数计算出实际计费重量
    private double getComputeWeight(WaybillDTO waybillDTO, CarriageEntity carriage) {
        //计算体积，根据长宽高计算与传入的体积取最大值
        Integer volume;
        try {
            volume = NumberUtil.max(waybillDTO.getVolume(), waybillDTO.getMeasureLong() * waybillDTO.getMeasureWidth() * waybillDTO.getMeasureHigh());
        } catch (Exception e) {
            volume = 0;
        }

        // 计算体积重量，体积 / 轻抛系数
        var volumeWeight = NumberUtil.div(volume, carriage.getLightThrowingCoefficient(), 1);

        //取大值
        var computeWeight = NumberUtil.max(volumeWeight.doubleValue(), NumberUtil.round(waybillDTO.getWeight(), 1).doubleValue());

        //计算续重
        if(computeWeight<=1){
            return 1;
        }
        if(computeWeight<=10){
            return computeWeight;
        }
        if(computeWeight>=100){
            return NumberUtil.round(computeWeight,0).doubleValue();
        }
        // 0.5为一个计算单位
        var integer = NumberUtil.round(computeWeight, 0, RoundingMode.DOWN).intValue();
        var decimalPart = NumberUtil.sub(computeWeight, integer); // 提取小数部分转成 double

        if (decimalPart == 0) {
            return integer; // 18.0 直接返回 18
        }

        if (decimalPart <= 0.5) {
            return NumberUtil.add(integer, 0.5); // 18.1~18.5 返回 18.5
        }

        return NumberUtil.add(integer, 1); // 18.6~18.9 返回 19
    }





    /**
     * 根据模板类型查询模板
     * @param templateType 模板类型：1-同城寄，2-省内寄，4-跨省
     * @return
     */
    @Override
    public CarriageEntity findByTemplateType(Integer templateType) {
        if (ObjectUtil.equals(templateType, CarriageConstant.ECONOMIC_ZONE)) {
            throw new CCException(CarriageExceptionEnum.METHOD_CALL_ERROR);
        }
        LambdaQueryWrapper<CarriageEntity> queryWrapper = Wrappers.lambdaQuery(CarriageEntity.class).eq(CarriageEntity::getTemplateType, templateType).eq(CarriageEntity::getTransportType, CarriageConstant.REGULAR_FAST);
        return super.getOne(queryWrapper);
    }

    /**
     * 删除运费模板
     * @param id
     */
    @Override
    public void delete(Long id) {
        // 1：判空
        if (id == null) {
            throw new CCException("运费模板id为空，删除失败");
        }

        int res = carriageMapper.deleteById(id);

        // 修改：如果受影响行数 <= 0，说明没删掉
        if(res <= 0){
            throw new CCException(CarriageExceptionEnum.DELETE_ERROR);
        }
    }
}
