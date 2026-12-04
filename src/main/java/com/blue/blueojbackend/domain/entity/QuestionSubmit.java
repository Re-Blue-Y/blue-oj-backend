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

    /**
     * 判题状态
     */
    private Integer status;
    /**
     * 判题结果
     */
    private String result;
    /**
     * 判题信息
     */
    @ToString.Exclude
    private String judgeInfo;
    /**
     * 判题时间
     */
    private Integer timeUsedMs;
    /**
     * 执行过程运用内存大小
     */
    private Integer memoryUsedKb;
    /**
     * 通过样例数量
     */
    private Integer passCount;
    /**
     * 题目通过人数
     */
    private Integer totalCount;
    /**
     * 本题使用的样例版本
     */
    private Integer caseVersion;
    /**
     * 本题重试次数
     */
    private Integer retryCount;
    /**
     * 执行判题的开始时间
     */
    private LocalDateTime startedTime;
    /**
     * 执行判题的结束时间
     */
    private LocalDateTime finishedTime;
}
