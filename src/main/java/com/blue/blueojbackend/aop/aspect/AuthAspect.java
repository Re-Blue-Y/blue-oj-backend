package com.blue.blueojbackend.aop.aspect;

import com.blue.blueojbackend.aop.annotation.RequiredUserLogin;
import com.blue.blueojbackend.auth.LoginUser;
import com.blue.blueojbackend.auth.UserContext;
import com.blue.blueojbackend.common.ErrorCode;
import com.blue.blueojbackend.common.UserRole;
import com.blue.blueojbackend.exception.BusinessException;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Before;
import org.aspectj.lang.annotation.Pointcut;
import org.springframework.stereotype.Component;

import java.sql.BatchUpdateException;

@Aspect
@Component
public class AuthAspect {
    /**
     * 定义切点1：
     * 用户登录切点
     */
    @Pointcut("""
            @annotation(com.blue.blueojbackend.aop.annotation.RequiredUserLogin)
            || @within(com.blue.blueojbackend.aop.annotation.RequiredUserLogin)
            """)
    public void RequiredUserLoginPointCut() {
    }

    /**
     * 定义切点2
     * 用户身份为管理员切点
     */
    @Pointcut("""
            @annotation(com.blue.blueojbackend.aop.annotation.RequiredAdmin)
            || @within(com.blue.blueojbackend.aop.annotation.RequiredAdmin)
            """)
    public void RequiredAdminPointCut() {
    }

    /**
     * 判断用户是否登录
     */
    @Before("RequiredUserLoginPointCut()")
    public void checkLogin() {
        UserContext.getRequired();
    }

    /**
     * 判断用户是否为管理员
     */
    @Before("RequiredAdminPointCut()")
    public void checkAdmin() {
        //获取当前登录用户
        LoginUser required = UserContext.getRequired();
        //获取当前登录用户的身份
        String userRole = required.userRole();
        //然后判断当前登录用户是否为管理员
        if (!userRole.equals(UserRole.ADMIN.getUserRole())) {
            throw new BusinessException(ErrorCode.FORBIDDEN_ERROR, ErrorCode.FORBIDDEN_ERROR.getMessage());
        }
    }

}
