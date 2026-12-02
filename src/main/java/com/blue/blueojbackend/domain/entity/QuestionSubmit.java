package com.blue.blueojbackend.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

import java.time.LocalDateTime;

@TableName("question_submit")
@Data
@EqualsAndHashCode(callSuper = true)
public class QuestionSubmit extends BaseEntity {
    private Long questionId;
    private Long userId;
    private String language;

    @ToString.Exclude
    private String code;

    private Integer status;
    private String result;

    @ToString.Exclude
    private String judgeInfo;

    private Integer timeUsedMs;
    private Integer memoryUsedKb;
    private Integer passCount;
    private Integer totalCount;
    private Integer caseVersion;
    private Integer retryCount;
    private LocalDateTime startedTime;
    private LocalDateTime finishedTime;
}
