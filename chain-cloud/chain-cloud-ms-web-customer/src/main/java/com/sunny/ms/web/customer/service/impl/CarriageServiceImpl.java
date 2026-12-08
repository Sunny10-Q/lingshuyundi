package com.sunny.ms.web.customer.service.impl;

import com.sunny.chaincloud.api.aigc.AIGCFeign;
import com.sunny.chaincloud.common.util.BeanUtil;
import com.sunny.ms.web.customer.service.CarriageService;
import com.sunny.ms.web.customer.vo.carriage.CarriageComputeResponseVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class CarriageServiceImpl implements CarriageService {

    private final AIGCFeign aigcFeign;
    /**
     * 计算运费服务
     * @param question 运输信息描述（例如：从北京到上海，5kg）
     * @return
     */
    @Override
    public CarriageComputeResponseVO compute(String question) {
        log.info("【运费计算服务】开始计算运费：{}", question);

        var response = aigcFeign.computeCarriage(question);

        var resultVO = BeanUtil.toBean(response, CarriageComputeResponseVO.class);

        log.info("【运费计算服务】计算完成，计费重量：{}kg, 总运费：{}元",
                resultVO.getComputeWeight(), resultVO.getExpense());

        return resultVO;
    }
}
