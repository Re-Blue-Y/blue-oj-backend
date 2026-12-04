package com.blue.blueojbackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.blue.blueojbackend.domain.entity.QuestionSubmit;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

@Mapper
public interface QuestionSubmitMapper extends BaseMapper<QuestionSubmit> {
    boolean incrementQuestionRetryCount(@Param("questionSubmitId") Long questionSubmitId, @Param("userId") Long userId);
}
