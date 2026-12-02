package com.blue.blueojbackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.blue.blueojbackend.domain.entity.QuestionThumb;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface QuestionThumbMapper extends BaseMapper<QuestionThumb> {
    boolean increaseQuestionThumbNum(@Param("questionId") Long questionId);
    boolean decreaseQuestionThumbNum(@Param("questionId") Long questionId);
}
