package com.blue.blueojbackend.domain.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class QuestionStatusUpdateRequest {
    @NotNull(message = "题目状态不能为空")
    @Min(value = 0, message = "题目状态不正确")
    @Max(value = 2, message = "题目状态不正确")
    private Integer status;
}
