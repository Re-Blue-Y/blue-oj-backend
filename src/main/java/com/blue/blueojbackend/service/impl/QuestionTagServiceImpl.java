package com.blue.blueojbackend.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.blue.blueojbackend.domain.entity.QuestionTag;
import com.blue.blueojbackend.mapper.QuestionTagMapper;
import com.blue.blueojbackend.service.QuestionTagService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;

import java.util.Collections;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class QuestionTagServiceImpl extends ServiceImpl<QuestionTagMapper, QuestionTag> implements QuestionTagService {
    public List<String> getAllTagNamesOfOneQuestion(Long questionId) {
        List<String> allTagNamesOfOneQuestion = this.getBaseMapper().getAllTagNamesOfOneQuestion(questionId);
        if (CollectionUtils.isEmpty(allTagNamesOfOneQuestion)) {
            return Collections.emptyList();
        } else {
            return allTagNamesOfOneQuestion;
        }
    }
}
