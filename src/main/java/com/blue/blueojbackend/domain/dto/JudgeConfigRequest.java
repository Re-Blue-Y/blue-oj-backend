package com.blue.blueojbackend.domain.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class JudgeConfigRequest {
    @NotNull(message = "时间限制不能为空")
    @Min(value = 1, message = "时间限制必须大于 0")
    @Max(value = 60000, message = "时间限制不能超过 60000 毫秒")
    private Integer timeLimit = 1000;

    @NotNull(message = "内存限制不能为空")
    @Min(value = 1, message = "内存限制必须大于 0")
    @Max(value = 4096, message = "内存限制不能超过 4096 MB")
    private Integer memoryLimit = 256;

    @Min(value = 1, message = "栈限制必须大于 0")
    @Max(value = 1024, message = "栈限制不能超过 1024 MB")
    private Integer stackLimit;

    @NotNull(message = "输出限制不能为空")
    @Min(value = 1, message = "输出限制必须大于 0")
    @Max(value = 102400, message = "输出限制不能超过 102400 KB")
    private Integer outputLimit = 1024;
}
