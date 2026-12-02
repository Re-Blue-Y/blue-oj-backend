package com.blue.blueojbackend.domain.vo;

import lombok.Data;
import lombok.ToString;

import java.io.Serializable;
import java.util.List;

@Data
public class QuestionInfoVO {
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
     * 题目配置: 时间限制，空间限制等
     */
    private JudgeConfigVO judgeConfigVO;
    /**
     * 题目用例
     */
    private JudgeCaseVO judgeCaseVO;
    /**
     * 题目标签
     */
    private List<String> tagNames;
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
