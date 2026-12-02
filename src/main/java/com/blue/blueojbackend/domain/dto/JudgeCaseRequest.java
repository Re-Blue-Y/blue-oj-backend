package com.blue.blueojbackend.domain.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class JudgeCaseRequest {
    @NotNull(message = "测试输入不能为 null")
    @Size(max = 100000, message = "测试输入长度不能超过 100000")
    private String input;

    @NotNull(message = "预期输出不能为 null")
    @Size(max = 100000, message = "预期输出长度不能超过 100000")
    private String output;

    private Boolean sample = false;
}
