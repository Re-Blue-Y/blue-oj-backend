package com.blue.blueojbackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.blue.blueojbackend.domain.entity.QuestionFavour;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface QuestionFavourMapper extends BaseMapper<QuestionFavour> {
    boolean increaseQuestinFavourNum(@Param("questionId") Long questionId);
    boolean decreaseQuestionFavourNum(@Param("questionId") Long questionId);
}
