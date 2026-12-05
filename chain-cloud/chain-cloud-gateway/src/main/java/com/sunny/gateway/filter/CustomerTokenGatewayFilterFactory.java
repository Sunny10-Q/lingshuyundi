package com.sunny.gateway.filter;

import cn.hutool.core.util.ObjectUtil;
import com.itheima.auth.sdk.dto.AuthUserInfoDTO;
import com.sunny.chaincloud.common.constant.Constants;
import com.sunny.chaincloud.common.util.JwtUtils;
import com.sunny.gateway.config.MyConfig;
import com.sunny.gateway.properties.JwtProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cloud.gateway.filter.GatewayFilter;
import org.springframework.cloud.gateway.filter.factory.AbstractGatewayFilterFactory;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.Map;

/**
 * 用户端（小程序/C端）token 拦截处理
 * <p>
 * 关键：用户端不走权限管家，token 由 customer 服务用独立的 cc.jwt 私钥签发（见文档
 * 《用户端登录的实现》与 MemberServiceImpl.login/TokenServiceImpl.createAccessToken），
 * 因此网关注入的 JwtProperties(cc.jwt.publicKey) 才是配套的验签公钥，
 * 不能用 TokenCheckService（那是权限管家内部员工的体系）。
 * <p>
 * apply() 必须返回真正的 TokenGatewayFilter 实例；若返回 null，Gateway 会包装成
 * delegate=null 的 OrderedGatewayFilter，请求进来即抛 NPE，导致 /customer/** 全部 500。
 */
@Slf4j
@Component
public class CustomerTokenGatewayFilterFactory extends AbstractGatewayFilterFactory<Object> implements AuthFilter {

    /** 白名单路径配置 */
    @Resource
    private MyConfig myConfig;

    /** 用户端独立 JWT 公钥（cc.jwt.publicKey，与 customer 服务私钥配对） */
    @Resource
    private JwtProperties jwtProperties;

    @Override
    public GatewayFilter apply(Object config) {
        return new TokenGatewayFilter(myConfig, this);
    }

    /**
     * 用 cc.jwt.publicKey 验签用户端 token，把 claims 里的 userId 映射成 AuthUserInfoDTO。
     */
    @Override
    public AuthUserInfoDTO check(String token) {
        Map<String, Object> claims = JwtUtils.checkToken(token, jwtProperties.getPublicKey());
        if (ObjectUtil.isEmpty(claims)) {
            return null;
        }
        AuthUserInfoDTO dto = new AuthUserInfoDTO();
        Object userId = claims.get(Constants.GATEWAY.USER_ID);
        if (ObjectUtil.isNotEmpty(userId)) {
            dto.setUserId(Long.valueOf(userId.toString()));
        }
        return dto;
    }

    /**
     * 用户端不做角色区分：解析出有效 userId 即放行。
     */
    @Override
    public Boolean auth(String token, AuthUserInfoDTO authUserInfoDTO, String path) {
        return authUserInfoDTO != null && authUserInfoDTO.getUserId() != null;
    }

    /**
     * 小程序 request.js 携带的是小写 access_token 请求头，必须与之一致，
     * 否则 TokenGatewayFilter 读不到 token 会直接 401。
     */
    @Override
    public String tokenHeaderName() {
        return Constants.GATEWAY.ACCESS_TOKEN;
    }
}
