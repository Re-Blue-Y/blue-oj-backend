package com.blue.blueojbackend.domain.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.util.List;

@Data
@EqualsAndHashCode(callSuper = true)
public class QuestionAdminVO extends QuestionVO {
    @ToString.Exclude
    private String answer;
    private Integer caseVersion;
    private List<JudgeCaseVO> judgeCase;
}
