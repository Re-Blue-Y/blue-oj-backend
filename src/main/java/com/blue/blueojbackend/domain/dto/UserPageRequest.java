package com.blue.blueojbackend.domain.dto;

import com.blue.blueojbackend.common.PageRequest;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class UserPageRequest extends PageRequest {
    @Positive(message = "用户 ID 必须大于 0")
    private Long id;

    @Size(max = 64, message = "用户名长度不能超过 64")
    private String userName;

    @Size(max = 32, message = "账号长度不能超过 32")
    private String userAccount;

    @Size(max = 512, message = "个人简介长度不能超过 512")
    private String userProfile;

    @Pattern(regexp = "admin|user|ban", message = "用户角色不正确")
    private String userRole;
}
