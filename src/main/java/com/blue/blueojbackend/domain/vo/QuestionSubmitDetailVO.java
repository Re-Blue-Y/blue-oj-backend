package com.blue.blueojbackend.domain.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@Data
@EqualsAndHashCode(callSuper = true)
public class QuestionSubmitDetailVO extends QuestionSubmitVO {
    @ToString.Exclude
    private String code;

    private JudgeInfoVO judgeInfo;
}
