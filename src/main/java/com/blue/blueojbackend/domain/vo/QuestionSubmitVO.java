package com.blue.blueojbackend.domain.vo;

import com.blue.blueojbackend.domain.entity.QuestionSubmit;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class QuestionSubmitVO {
    private Long id;
    private Long questionId;
    private String questionTitle;
    private Long userId;
    private UserVO userVO;
    private String language;
    private Integer status;
    private String result;
    private Integer timeUsedMs;
    private Integer memoryUsedKb;
    private Integer passCount;
    private Integer totalCount;
    private LocalDateTime startedTime;
    private LocalDateTime finishedTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public static QuestionSubmitVO fromEntity(QuestionSubmit submit) {
        QuestionSubmitVO vo = new QuestionSubmitVO();
        vo.setId(submit.getId());
        vo.setQuestionId(submit.getQuestionId());
        vo.setUserId(submit.getUserId());
        vo.setLanguage(submit.getLanguage());
        vo.setStatus(submit.getStatus());
        vo.setResult(submit.getResult());
        vo.setTimeUsedMs(submit.getTimeUsedMs());
        vo.setMemoryUsedKb(submit.getMemoryUsedKb());
        vo.setPassCount(submit.getPassCount());
        vo.setTotalCount(submit.getTotalCount());
        vo.setStartedTime(submit.getStartedTime());
        vo.setFinishedTime(submit.getFinishedTime());
        vo.setCreateTime(submit.getCreateTime());
        vo.setUpdateTime(submit.getUpdateTime());
        return vo;
    }
}
