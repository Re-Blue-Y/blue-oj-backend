package com.blue.blueojbackend.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.blue.blueojbackend.common.enums.ErrorCode;
import com.blue.blueojbackend.domain.entity.Question;
import com.blue.blueojbackend.domain.entity.QuestionSolution;
import com.blue.blueojbackend.exception.ThrowUtils;
import com.blue.blueojbackend.mapper.QuestionSolutionMapper;
import com.blue.blueojbackend.service.QuestionSolutionService;
import com.blue.blueojbackend.service.QuestionSubmitService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
public class QuestionSolutionServiceImpl extends ServiceImpl<QuestionSolutionMapper, QuestionSolution> implements QuestionSolutionService {

    @Transactional(rollbackFor = Exception.class)
    boolean updateQuestionSolution(QuestionSolution questionSolution) {
        Long questionId = questionSolution.getQuestionId();
        boolean removed = this.removeById(questionId);
        ThrowUtils.throwIf(!removed, ErrorCode.SYSTEM_ERROR);
        boolean saved = this.save(questionSolution);
        ThrowUtils.throwIf(!saved, ErrorCode.SYSTEM_ERROR);
        return true;
    }
}
