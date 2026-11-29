package com.blue.blueojbackend.domain.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class UserProfileRequest {
    private String userAvatar;
    @Size(min = 1, max = 100, message = "个人简介长度在1到100之间")
    private String userProfile;
    @Size(min = 1, max = 20, message = "用户名长度在1到20之间")
    private String userName;
}
