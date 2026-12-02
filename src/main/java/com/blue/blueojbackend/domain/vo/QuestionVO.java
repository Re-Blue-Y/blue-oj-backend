package com.blue.blueojbackend.domain.vo;

import com.blue.blueojbackend.domain.entity.Question;
import lombok.Data;
import lombok.ToString;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class QuestionVO {
    private Long id;
    private String title;

    @ToString.Exclude
    private String content;
    private Integer difficulty;
    private Integer status;
    private String source;
    private JudgeConfigVO judgeConfig;
    private List<String> tags;
    private List<JudgeCaseVO> sampleCases;
    private Long submitNum;
    private Long acceptedNum;
    private Integer thumbNum;
    private Integer favourNum;
    private Long userId;
    private UserVO userVO;
    private Boolean hasThumb;
    private Boolean hasFavour;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public static QuestionVO fromEntity(Question question) {
        QuestionVO vo = new QuestionVO();
        vo.setId(question.getId());
        vo.setTitle(question.getTitle());
        vo.setContent(question.getContent());
        vo.setDifficulty(question.getDifficulty());
        vo.setStatus(question.getStatus());
        vo.setSource(question.getSource());
        vo.setJudgeConfig(JudgeConfigVO.fromEntity(question));
        vo.setSubmitNum(question.getSubmitNum());
        vo.setAcceptedNum(question.getAcceptedNum());
        vo.setThumbNum(question.getThumbNum());
        vo.setFavourNum(question.getFavourNum());
        vo.setUserId(question.getUserId());
        vo.setCreateTime(question.getCreateTime());
        vo.setUpdateTime(question.getUpdateTime());
        return vo;
    }
}
