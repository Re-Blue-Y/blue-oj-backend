package com.blue.blueojbackend.controller;

import com.blue.blueojbackend.aop.annotation.RequiredAdmin;
import com.blue.blueojbackend.aop.annotation.RequiredUserLogin;
import com.blue.blueojbackend.common.BaseResponse;
import com.blue.blueojbackend.common.ResultUtils;
import com.blue.blueojbackend.domain.dto.*;
import com.blue.blueojbackend.domain.vo.*;
import com.blue.blueojbackend.service.QuestionService;
import com.blue.blueojbackend.service.QuestionSubmitService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/question")
@RequiredArgsConstructor
@Slf4j
public class QuestionController {
    private final QuestionService questionService;
    private final QuestionSubmitService questionSubmitService;

    /**
     * 更新题目信息
     *
     * @param request
     * @return
     */
    @PostMapping("/add")
    @RequiredAdmin
    public BaseResponse<Long> addQuestion(@RequestBody @Valid QuestionRequest request) {
        log.info("管理员正在添加题目,题目内容为:{}", request);
        return ResultUtils.success(questionService.addQuestion(request));
    }

    /**
     * 更新题目信息
     *
     * @param questionId
     * @param request
     * @return
     */
    @PostMapping("/update/{questionId}")
    @RequiredAdmin
    public BaseResponse<Boolean> updateQuestion(
            @PathVariable @Positive Long questionId,
            @RequestBody @Valid QuestionUpdateRequest request
    ) {
        log.info("管理原正在更新对应的题目:{},更新内容为:{}", questionId, request);
        return ResultUtils.success(questionService.updateQuestion(questionId, request));
    }

    /**
     * 删除题目
     *
     * @param questionId
     * @return
     */
    @DeleteMapping("/delete/{questionId}")
    @RequiredAdmin
    public BaseResponse<Boolean> deleteQuestion(@PathVariable @Positive Long questionId) {
        log.warn("管理员正在删除对应的题目:{}", questionId);
        return ResultUtils.success(questionService.deleteQuestion(questionId));
    }

    /**
     * 查看题目详情
     *
     * @param questionId
     * @return
     */
    @GetMapping("/manage/get/{questionId}")
    @RequiredAdmin
    public BaseResponse<QuestionAdminVO> getManageQuestion(@PathVariable @Positive Long questionId) {
        log.info("管理员正在查看题目详情，题目为:{}", questionId);
        return ResultUtils.success(questionService.getManageQuestion(questionId));
    }

    /**
     * 更新题目信息
     *
     * @param questionId
     * @param request
     * @return
     */
    @PostMapping("/status/{questionId}")
    @RequiredAdmin
    public BaseResponse<Boolean> updateQuestionStatus(
            @PathVariable @Positive Long questionId,
            @RequestBody @Valid QuestionStatusUpdateRequest request
    ) {
        log.info("管理员正在更新题目状态:{},对应的题目为:{}", request, questionId);
        return ResultUtils.success(questionService.updateQuestionStatus(questionId, request));
    }

    /**
     * 分页查询管理员自身创建的题目
     *
     * @param request
     * @return
     */
    @PostMapping("/list/page/me")
    @RequiredAdmin
    public BaseResponse<PageResultVO<QuestionAdminVO>> getMyCreateQuestion(
            @RequestBody @Valid QuestionPageRequest request
    ) {
        log.info("管理员正在查看自己创建的题目:{}", request);
        return ResultUtils.success(questionService.getMyCreateQuestion(request));
    }

    /**
     * 分页查询所有题目信息
     *
     * @param request
     * @return
     */
    @PostMapping("/list/page/admin/all")
    @RequiredAdmin
    public BaseResponse<PageResultVO<QuestionAdminVO>> listPageAllQuestions(
            @RequestBody @Valid QuestionPageRequest request
    ) {
        log.info("管理员正在查看所有题目信息:{}", request);
        return ResultUtils.success(questionService.listPageAllQuestions(request));
    }

    /**
     * 分页查询公开的有效的题目
     */
    @PostMapping("/list/page/published")
    @RequiredUserLogin
    public BaseResponse<PageResultVO<QuestionInfoVO>> queryPublishedQuestions(@RequestBody @Valid QuestionPageRequest questionPageRequest) {
        log.info("用户正在分页查看公开题目信息:{}", questionPageRequest);
        PageResultVO<QuestionInfoVO> pageResultVO = questionService.pageQueryPublishedQuestions(questionPageRequest);
        return ResultUtils.success(pageResultVO);
    }

    /**
     * 查看题目详情信息
     */
    @GetMapping("/get/published/info/{questionId}")
    @RequiredUserLogin
    public BaseResponse<QuestionInfoVO> getPublishedQuestionInfo(@PathVariable @Positive Long questionId) {
        QuestionInfoVO publishedQuestionInfo = questionService.getPublishedQuestionInfo(questionId);
        return ResultUtils.success(publishedQuestionInfo);
    }

    /**
     * 用户提交一道题目的代码
     */
    @PostMapping("/question_submit/do")
    @RequiredUserLogin
    public BaseResponse<Long> submitQuestion(@RequestBody @Valid QuestionSubmitRequest questionSubmitRequest) {
        Long submitId = questionSubmitService.submitQuestion(questionSubmitRequest);
        return ResultUtils.success(submitId);
    }

    /**
     * 分页查询所有用户提交的情况
     */
    @PostMapping("/question_submit/list/page")
    @RequiredUserLogin
    public BaseResponse<PageResultVO<QuestionSubmitVO>> getQuestionSubmitCondition(
            @RequestBody @Valid QuestionSubmitPageRequest questionSubmitPageRequest) {
        return ResultUtils.success(questionSubmitService.pageQuestionSubmits(questionSubmitPageRequest));
    }

}
