package com.blue.blueojbackend.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

@Data
public class QuestionSubmitRequest {
    @NotNull(message = "题目 ID 不能为空")
    @Positive(message = "题目 ID 必须大于 0")
    private Long questionId;

    @NotBlank(message = "编程语言不能为空")
    @Pattern(regexp = "java|cpp|go", message = "暂不支持该编程语言")
    private String language;

    @NotBlank(message = "提交代码不能为空")
    @Size(max = 100000, message = "提交代码长度不能超过 100000")
    @ToString.Exclude
    private String code;
}
