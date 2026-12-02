package com.blue.blueojbackend.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.blue.blueojbackend.domain.entity.QuestionTagRelation;

import java.util.List;

public interface QuestionTagRelationService extends IService<QuestionTagRelation> {
    int insertBatchQuestionsAndTags(Long questionId, List<Long> tagIds);

    Boolean updateQuestionTags(Long questionId, List<Long> tagIds);
}
