package com.blue.blueojbackend.domain.vo;

import com.blue.blueojbackend.domain.entity.QuestionCase;
import lombok.Data;
import lombok.ToString;

@Data
public class JudgeCaseVO {
    private Long id;
    private Integer caseOrder;

    @ToString.Exclude
    private String input;

    @ToString.Exclude
    private String output;
    private Boolean sample;

    public static JudgeCaseVO fromEntity(QuestionCase questionCase) {
        JudgeCaseVO vo = new JudgeCaseVO();
        vo.setId(questionCase.getId());
        vo.setCaseOrder(questionCase.getCaseOrder());
        vo.setInput(questionCase.getInputData());
        vo.setOutput(questionCase.getExpectedOutput());
        vo.setSample(Integer.valueOf(1).equals(questionCase.getIsSample()));
        return vo;
    }
}
