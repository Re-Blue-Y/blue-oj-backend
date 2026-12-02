package com.blue.blueojbackend.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.blue.blueojbackend.domain.entity.QuestionTag;

import java.util.List;

public interface QuestionTagService extends IService<QuestionTag> {
    List<String> getAllTagNamesOfOneQuestion(Long questionId);
}
