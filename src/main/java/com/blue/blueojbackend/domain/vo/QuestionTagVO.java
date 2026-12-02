package com.blue.blueojbackend.domain.vo;

import com.blue.blueojbackend.domain.entity.QuestionTag;
import lombok.Data;

@Data
public class QuestionTagVO {
    private Long id;
    private String name;

    public static QuestionTagVO fromEntity(QuestionTag tag) {
        QuestionTagVO vo = new QuestionTagVO();
        vo.setId(tag.getId());
        vo.setName(tag.getName());
        return vo;
    }
}
