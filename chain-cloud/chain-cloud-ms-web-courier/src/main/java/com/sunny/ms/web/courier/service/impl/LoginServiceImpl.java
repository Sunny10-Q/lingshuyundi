package com.sunny.ms.web.courier.service.impl;

import cn.hutool.core.util.ObjectUtil;
import com.itheima.auth.sdk.dto.LoginDTO;
import com.sunny.chaincloud.api.auth.AuthFeign;
import com.sunny.chaincloud.common.exception.CCWebException;
import com.sunny.chaincloud.common.util.HttpUtil;
import com.sunny.chaincloud.common.vo.R;
import com.sunny.ms.web.courier.service.LoginService;
import com.sunny.ms.web.courier.vo.login.AccountLoginVO;
import com.sunny.ms.web.courier.vo.login.LoginVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.annotation.Resource;

@Service
@Slf4j
@RequiredArgsConstructor
public class LoginServiceImpl implements LoginService {

    @Resource
    private AuthFeign authFeign;

    /**
     * 根据用户名和密码进行登录
     *
     * @param accountLoginVO 登录信息
     * @return token
     */
    @Override
    public R<LoginVO> accountLogin(AccountLoginVO accountLoginVO) {
        //获取客户端 IP 和设备信息
        var clientIp = HttpUtil.getClientIp();
        var deviceInfo = HttpUtil.getDeviceInfo();

        //调用auth服务进行登录
        var loginDTO = authFeign.login(accountLoginVO.getAccount(), accountLoginVO.getPassword(),2,clientIp,deviceInfo );

        if(ObjectUtil.isEmpty(loginDTO)){
            throw new CCWebException("登录失败");
        }
        return R.success(LoginVO.builder().token(loginDTO.getToken().getToken()).build());
    }
}
