package com.blue.blueojbackend.domain.vo;

import com.blue.blueojbackend.domain.entity.Question;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
public class QuestionListVO {
    private Long id;
    private String title;
    private Integer difficulty;
    private Integer status;
    private String source;
    private List<String> tags;
    private Long submitNum;
    private Long acceptedNum;
    private Integer thumbNum;
    private Integer favourNum;
    private Long userId;
    private LocalDateTime createTime;

    public static QuestionListVO fromEntity(Question question) {
        QuestionListVO vo = new QuestionListVO();
        vo.setId(question.getId());
        vo.setTitle(question.getTitle());
        vo.setDifficulty(question.getDifficulty());
        vo.setStatus(question.getStatus());
        vo.setSource(question.getSource());
        vo.setSubmitNum(question.getSubmitNum());
        vo.setAcceptedNum(question.getAcceptedNum());
        vo.setThumbNum(question.getThumbNum());
        vo.setFavourNum(question.getFavourNum());
        vo.setUserId(question.getUserId());
        vo.setCreateTime(question.getCreateTime());
        return vo;
    }
}
