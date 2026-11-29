package com.blue.blueojbackend.domain.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

@Data
public class UserRequest {
    @Size(min = 1, max = 64, message = "用户名长度必须在 1 到 64 之间")
    private String userName;

    @Size(min = 4, max = 32, message = "账号长度必须在 4 到 32 之间")
    private String userAccount;

    @Size(min = 8, max = 64, message = "密码长度必须在 8 到 64 之间")
    @ToString.Exclude
    private String userPassword;

    @Size(max = 1024, message = "头像地址长度不能超过 1024")
    private String userAvatar;

    @Size(max = 512, message = "个人简介长度不能超过 512")
    private String userProfile;

    @Min(value = 0, message = "用户角色不正确")
    @Max(value = 2, message = "用户角色不正确")
    private Integer userRole;
}
