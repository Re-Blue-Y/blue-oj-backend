package com.blue.blueojbackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.blue.blueojbackend.domain.entity.QuestionTag;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.springframework.http.converter.StringHttpMessageConverter;

import java.util.List;

@Mapper
public interface QuestionTagMapper extends BaseMapper<QuestionTag> {
    /**
     * 获取对应题目的所有的标签名称
     *
     * @param questionId
     * @return
     */
    List<String> getAllTagNamesOfOneQuestion(@Param("questionId") Long questionId);
}
