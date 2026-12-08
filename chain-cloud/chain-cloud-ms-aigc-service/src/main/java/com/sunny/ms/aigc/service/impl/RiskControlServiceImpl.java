package com.sunny.ms.aigc.service.impl;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.json.JSON;
import cn.hutool.json.JSONUtil;
import com.sunny.chaincloud.api.auth.AuthFeign;
import com.sunny.chaincloud.common.util.StrUtil;
import com.sunny.chaincloud.domain.aigc.domain.RiskLoginResponse;
import com.sunny.chaincloud.domain.aigc.domain.RiskRefreshTokenResponse;
import com.sunny.chaincloud.domain.aigc.enums.RiskLevel;
import com.sunny.chaincloud.domain.auth.domain.LoginRecordDTO;
import com.sunny.ms.aigc.feign.AgentServerClient;
import com.sunny.ms.aigc.feign.dto.ChatRequestDTO;
import com.sunny.ms.aigc.service.RiskControlService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class RiskControlServiceImpl implements RiskControlService {

    //鉴权远程调用对象
    private final AuthFeign authFeign;

    //调用agent服务cli
    private final AgentServerClient agentServerClient;

    //调用的agent对应id（每个agent干不同的事情）
    @Value("${agent.risk.login}")
    private Long riskLoginAgentId;

    @Value("${agent.risk.refreshToken}")
    private Long riskRefreshTokenAgentId;


    //实现登录风控逻辑
    @Override
    public RiskLoginResponse assessLoginRisk(String account, Integer userType, String loginIp, String deviceInfo) {
        log.info("【风控服务】开始进行风控评估，账号：{}",account);

        //根据账号查询最近的登录情况
        var loginRecords=authFeign.queryRecordList(account, userType);

        //调用外部AI服务，将最近的登录信息传递过去，由AI大模型进行识别风险等级
        var aiResult =callAiriskService(account,loginIp,deviceInfo,loginRecords);
        log.info("【风控服务】风险评估完成，账号：{}, 风险等级：{}, 需要验证码：{}, 原因：{}",
                account, aiResult.getRiskLevel().getCode(), aiResult.getNeedCaptcha(), aiResult.getReason());
        return aiResult;
    }

    /**
     * 调用外部AI服务进行风险评估
     * @param account
     * @param loginIp
     * @param deviceInfo
     * @param loginRecords
     * @return
     */
    private RiskLoginResponse callAiriskService(String account, String loginIp, String deviceInfo, List<LoginRecordDTO> loginRecords) {
        //判断登录记录表是否为空
        if(CollUtil.isEmpty(loginRecords)){
            return new RiskLoginResponse(RiskLevel.MEDIUM,true,"首次登录");
        }
        log.debug("【AI风控服务开始调用，账号:{},登录记录数:{}】",account,loginRecords.size());
        //构建风控服务请求
        var question = StrUtil.format("""
                评估账号：{},
                当前登录信息：loginIp:{}, deviceInfo:{},
                最近登录信息：{}
                """, account, loginIp, deviceInfo, JSONUtil.toJsonStr(loginRecords));
        var chatRequestDTO=ChatRequestDTO.builder()
                .question(question)
                .sessionId(AgentServerClient.DEFAULT_SESSION_ID)
                .userToken(AgentServerClient.DEFAULT_USER_TOKEN)
                .agentId(this.riskLoginAgentId)
                .build();

        var result=this.agentServerClient.chat(chatRequestDTO);
        return JSONUtil.toBean(result, RiskLoginResponse.class);
    }

    @Override
    public RiskRefreshTokenResponse assessRefreshTokenRisk(String body) {
        log.info("【AI风控服务(RefreshToken)】开始调用AI服务,body:{}",body);
        //拼接参数
        var question = StrUtil.format("分析 refresh_token 风险：{}", body);
        //构建请求参数
        var chatRequestDTO = ChatRequestDTO.builder()
                .question(question)
                .sessionId(AgentServerClient.DEFAULT_SESSION_ID)
                .userToken(AgentServerClient.DEFAULT_USER_TOKEN)
                .agentId(this.riskRefreshTokenAgentId)
                .build();
        var result=this.agentServerClient.chat(chatRequestDTO);
        return JSONUtil.toBean(result, RiskRefreshTokenResponse.class);
    }
}
