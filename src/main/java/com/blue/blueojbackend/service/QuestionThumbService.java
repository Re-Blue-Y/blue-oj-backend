package com.blue.blueojbackend.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.blue.blueojbackend.domain.entity.QuestionThumb;
import jakarta.validation.constraints.Positive;

public interface QuestionThumbService extends IService<QuestionThumb> {
    Boolean thumbForQuestion(Long questionId);
}
