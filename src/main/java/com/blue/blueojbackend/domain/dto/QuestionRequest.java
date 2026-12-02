package com.blue.blueojbackend.domain.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

@Data
public class QuestionRequest {
    @NotBlank(message = "题目标题不能为空")
    @Size(max = 80, message = "题目标题长度不能超过 80")
    private String title;

    @NotBlank(message = "题目内容不能为空")
    @Size(max = 20000, message = "题目内容长度不能超过 20000")
    private String content;

    @NotNull(message = "题目难度不能为空")
    @Min(value = 0, message = "题目难度不正确")
    @Max(value = 2, message = "题目难度不正确")
    private Integer difficulty = 0;

    @NotNull(message = "题目状态不能为空")
    @Min(value = 0, message = "题目状态不正确")
    @Max(value = 2, message = "题目状态不正确")
    private Integer status = 0;

    @Size(max = 128, message = "题目来源长度不能超过 128")
    private String source;

    @Size(max = 10, message = "题目标签不能超过 10 个")
    private List<@NotBlank(message = "标签名称不能为空")
    @Size(max = 32, message = "标签名称长度不能超过 32") String> tags;

    @NotBlank(message = "参考答案不能为空")
    @Size(max = 100000, message = "参考答案长度不能超过 100000")
    private String answer;

    @Valid
    @NotNull(message = "判题配置不能为空")
    private JudgeConfigRequest judgeConfig;

    @Valid
    @NotEmpty(message = "判题用例不能为空")
    @Size(max = 100, message = "判题用例不能超过 100 个")
    private List<JudgeCaseRequest> judgeCase;
}
