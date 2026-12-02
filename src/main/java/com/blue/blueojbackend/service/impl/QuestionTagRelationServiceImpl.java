package com.blue.blueojbackend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.blue.blueojbackend.common.enums.ErrorCode;
import com.blue.blueojbackend.domain.entity.QuestionTagRelation;
import com.blue.blueojbackend.exception.ThrowUtils;
import com.blue.blueojbackend.mapper.QuestionTagRelationMapper;
import com.blue.blueojbackend.service.QuestionTagRelationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class QuestionTagRelationServiceImpl extends ServiceImpl<QuestionTagRelationMapper, QuestionTagRelation>
        implements QuestionTagRelationService {
    /**
     * 批量插入题目标签和题目内容
     *
     * @param questionId
     * @param tagIds
     * @return
     */
    @Override
    public int insertBatchQuestionsAndTags(Long questionId, List<Long> tagIds) {
        if (tagIds == null || tagIds.isEmpty()) {
            return 0;
        }
        List<QuestionTagRelation> relations = tagIds.stream()
                .distinct()
                .map(tagId -> {
                    QuestionTagRelation relation = new QuestionTagRelation();
                    relation.setQuestionId(questionId);
                    relation.setTagId(tagId);
                    return relation;
                })
                .toList();
        return saveBatch(relations) ? relations.size() : 0;
    }

    //更新对应题目的标签
    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean updateQuestionTags(Long questionId, List<Long> tagIds) {
        //先把该题目的标签全部删除，然后执行插入操作即可
        this.remove(new LambdaQueryWrapper<QuestionTagRelation>()
                .eq(QuestionTagRelation::getQuestionId, questionId));
        if (tagIds != null && !tagIds.isEmpty()) {
            int inserted = this.insertBatchQuestionsAndTags(questionId, tagIds);
            ThrowUtils.throwIf(inserted != tagIds.stream().distinct().count(), ErrorCode.SYSTEM_ERROR);
        }
        return Boolean.TRUE;
    }
}
