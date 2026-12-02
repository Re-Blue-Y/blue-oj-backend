package com.blue.blueojbackend.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.blue.blueojbackend.domain.entity.QuestionFavour;
import jakarta.validation.constraints.Positive;

public interface QuestionFavourService extends IService<QuestionFavour> {
    Boolean favourForQuestion(Long questionId);
}
