package com.blue.blueojbackend.domain.dto;

import com.blue.blueojbackend.common.PageRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class QuestionSubmitPageRequest extends PageRequest {
    @Positive(message = "提交 ID 必须大于 0")
    private Long id;

    @Positive(message = "题目 ID 必须大于 0")
    private Long questionId;

    @Positive(message = "用户 ID 必须大于 0")
    private Long userId;

    @Pattern(regexp = "java|cpp|go", message = "暂不支持该编程语言")
    private String language;

    @Min(value = 0, message = "提交状态不正确")
    @Max(value = 3, message = "提交状态不正确")
    private Integer status;

    @Size(max = 32, message = "判题结果长度不能超过 32")
    private String result;
}
