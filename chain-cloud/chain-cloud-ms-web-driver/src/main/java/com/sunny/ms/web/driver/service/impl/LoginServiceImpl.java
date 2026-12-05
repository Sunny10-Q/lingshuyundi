package com.sunny.ms.web.driver.service.impl;

import cn.hutool.core.util.ObjectUtil;
import com.itheima.auth.sdk.dto.LoginDTO;
import com.sunny.chaincloud.api.auth.AuthFeign;
import com.sunny.chaincloud.common.exception.CCWebException;
import com.sunny.chaincloud.common.util.HttpUtil;
import com.sunny.ms.web.driver.service.LoginService;
import com.sunny.ms.web.driver.vo.request.AccountLoginVO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;

@Service
@RequiredArgsConstructor
public class LoginServiceImpl implements LoginService {

    @Resource
    private AuthFeign authFeign;

    @Override
    public String accountLogin(AccountLoginVO accountLoginVO) {
        //获取客户端 IP 和设备信息
        var clientIp = HttpUtil.getClientIp();
        var deviceInfo = HttpUtil.getDeviceInfo();

        //调用auth服务进行登录
        LoginDTO loginDTO = authFeign.login(accountLoginVO.getAccount(), accountLoginVO.getPassword(),3,clientIp,deviceInfo );

        if(ObjectUtil.isEmpty(loginDTO)){
            throw new CCWebException("登录失败");
        }
        return loginDTO.getToken().getToken();
    }
}
