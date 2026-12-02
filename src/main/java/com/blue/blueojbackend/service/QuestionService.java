package com.blue.blueojbackend.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.blue.blueojbackend.domain.dto.QuestionPageRequest;
import com.blue.blueojbackend.domain.dto.QuestionRequest;
import com.blue.blueojbackend.domain.dto.QuestionStatusUpdateRequest;
import com.blue.blueojbackend.domain.dto.QuestionUpdateRequest;
import com.blue.blueojbackend.domain.entity.Question;
import com.blue.blueojbackend.domain.vo.PageResultVO;
import com.blue.blueojbackend.domain.vo.QuestionAdminVO;
import com.blue.blueojbackend.domain.vo.QuestionInfoVO;
import com.blue.blueojbackend.domain.vo.QuestionVO;
import jakarta.validation.constraints.Positive;

public interface QuestionService extends IService<Question> {
    Long addQuestion(QuestionRequest question);

    Boolean deleteQuestion(Long questionId);

    Boolean updateQuestion(Long questionId, QuestionUpdateRequest questionUpdateRequest);

    QuestionAdminVO getManageQuestion(Long questionId);

    Boolean updateQuestionStatus(Long questionId, QuestionStatusUpdateRequest request);

    PageResultVO<QuestionAdminVO> getMyCreateQuestion(QuestionPageRequest pageRequest);

    PageResultVO<QuestionAdminVO> listPageAllQuestions(QuestionPageRequest pageRequest);

    PageResultVO<QuestionInfoVO> pageQueryPublishedQuestions(QuestionPageRequest questionPageRequest);

    QuestionInfoVO getPublishedQuestionInfo(@Positive Long questionId);
}
