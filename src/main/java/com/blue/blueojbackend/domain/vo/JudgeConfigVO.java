package com.blue.blueojbackend.domain.vo;

import com.blue.blueojbackend.domain.entity.Question;
import lombok.Data;

@Data
public class JudgeConfigVO {
    private Integer timeLimit;
    private Integer memoryLimit;
    private Integer stackLimit;
    private Integer outputLimit;

    public static JudgeConfigVO fromEntity(Question question) {
        JudgeConfigVO vo = new JudgeConfigVO();
        vo.setTimeLimit(question.getTimeLimitMs());
        vo.setMemoryLimit(question.getMemoryLimitMb());
        vo.setStackLimit(question.getStackLimitMb());
        vo.setOutputLimit(question.getOutputLimitKb());
        return vo;
    }
}
