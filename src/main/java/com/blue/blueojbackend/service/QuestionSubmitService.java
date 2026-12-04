package com.blue.blueojbackend.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.blue.blueojbackend.domain.dto.QuestionSubmitPageRequest;
import com.blue.blueojbackend.domain.dto.QuestionSubmitRequest;
import com.blue.blueojbackend.domain.entity.QuestionSubmit;
import com.blue.blueojbackend.domain.vo.PageResultVO;
import com.blue.blueojbackend.domain.vo.QuestionSubmitVO;

public interface QuestionSubmitService extends IService<QuestionSubmit> {
    Long submitQuestion(QuestionSubmitRequest request);

    PageResultVO<QuestionSubmitVO> pageQuestionSubmits(QuestionSubmitPageRequest request);
}
