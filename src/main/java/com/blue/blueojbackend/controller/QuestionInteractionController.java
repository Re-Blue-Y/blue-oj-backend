package com.blue.blueojbackend.controller;

import com.blue.blueojbackend.aop.annotation.RequiredUserLogin;
import com.blue.blueojbackend.common.BaseResponse;
import com.blue.blueojbackend.common.ResultUtils;
import com.blue.blueojbackend.domain.entity.QuestionFavour;
import com.blue.blueojbackend.service.QuestionFavourService;
import com.blue.blueojbackend.service.QuestionThumbService;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RequestMapping("/question/interaction")
@RestController
@RequiredArgsConstructor
@Slf4j
public class QuestionInteractionController {

    private final QuestionThumbService questionThumbService;
    private final QuestionFavourService questionFavourService;

    /**
     * 用户点赞接口
     */
    @RequiredUserLogin
    @PostMapping("thumb/{questionId}")
    public BaseResponse<Boolean> thumbForQuestion(@PathVariable @Positive Long questionId){
        Boolean thumbSucceed=questionThumbService.thumbForQuestion(questionId);
        return ResultUtils.success(thumbSucceed);
    }
    /**
     * 用户收藏接口
     */
    @RequiredUserLogin
    @PostMapping("/favour/{questionId}")
    public BaseResponse<Boolean> favourForQuestion(@PathVariable @Positive Long questionId){
        Boolean favourSucceed=questionFavourService.favourForQuestion(questionId);
        return ResultUtils.success(favourSucceed);
    }
}
