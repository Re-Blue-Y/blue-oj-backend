package com.blue.blueojbackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.blue.blueojbackend.domain.entity.Question;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface QuestionMapper extends BaseMapper<Question> {
    boolean incrementQuestionSubmitCount(@Param("questionId") Long questionId);
}
