package com.blue.blueojbackend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.blue.blueojbackend.domain.entity.QuestionTagRelation;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface QuestionTagRelationMapper extends BaseMapper<QuestionTagRelation> {
    List<Long> selectQuestionIdsByTagNames(
            @Param("tagNames") List<String> tagNames,
            @Param("tagCount") int tagCount
    );
}
