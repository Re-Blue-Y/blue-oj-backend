package com.blue.blueojbackend.domain.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import com.blue.blueojbackend.common.enums.QuestionStatus;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.ToString;

@TableName("question")
@Data
@EqualsAndHashCode(callSuper = true)
public class Question extends BaseEntity {
    /**
     * 题目名称
     */
    private String title;

    /**
     * 题目描述
     */
    @ToString.Exclude
    private String content;
    /**
     * 题目难度
     */
    private Integer difficulty;
    /**
     * 题目状态 0代表草稿 1代表已上线 2代表已下线
     */
    private Integer status;
    /**
     * 题目来源
     */
    private String source;
    /**
     * 题目时间限制
     */
    private Integer timeLimitMs;
    /**
     * 题目空间限制
     */
    private Integer memoryLimitMb;
    /**
     * 题目栈限制
     */
    private Integer stackLimitMb;
    /**
     * 题目输出限制
     */
    private Integer outputLimitKb;
    /**
     * 题目用例版本
     */
    private Integer caseVersion;
    /**
     * 题目提交数量
     */
    private Long submitNum;
    /**
     * 题目通过数量
     */
    private Long acceptedNum;
    /**
     * 题目点赞数量
     */
    private Integer thumbNum;
    /**
     * 题目收藏数量
     */
    private Integer favourNum;
    /**
     * 题目创建者id
     */
    private Long userId;
}
