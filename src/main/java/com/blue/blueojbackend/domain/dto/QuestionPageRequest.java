package com.blue.blueojbackend.domain.dto;

import com.blue.blueojbackend.common.PageRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class QuestionPageRequest extends PageRequest {
    @Positive(message = "题目 ID 必须大于 0")
    private Long id;

    @Size(max = 80, message = "题目标题长度不能超过 80")
    private String title;

    @Min(value = 0, message = "题目难度不正确")
    @Max(value = 2, message = "题目难度不正确")
    private Integer difficulty;

    @Min(value = 0, message = "题目状态不正确")
    @Max(value = 2, message = "题目状态不正确")
    private Integer status;

    @Size(max = 128, message = "题目来源长度不能超过 128")
    private String source;

    @Size(max = 10, message = "查询标签不能超过 10 个")
    private List<@Size(max = 32, message = "标签名称长度不能超过 32") String> tags;

    @Positive(message = "创建者 ID 必须大于 0")
    private Long userId;
}
