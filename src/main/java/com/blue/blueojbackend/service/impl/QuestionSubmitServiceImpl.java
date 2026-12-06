package com.blue.blueojbackend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.blue.blueojbackend.auth.LoginUser;
import com.blue.blueojbackend.auth.UserContext;
import com.blue.blueojbackend.common.enums.CodeLanguage;
import com.blue.blueojbackend.common.enums.ErrorCode;
import com.blue.blueojbackend.common.enums.JudgeResult;
import com.blue.blueojbackend.common.enums.QuestionStatus;
import com.blue.blueojbackend.common.enums.QuestionSubmitStatus;
import com.blue.blueojbackend.constant.CommonConstant;
import com.blue.blueojbackend.domain.dto.QuestionSubmitPageRequest;
import com.blue.blueojbackend.domain.dto.QuestionSubmitRequest;
import com.blue.blueojbackend.domain.entity.Question;
import com.blue.blueojbackend.domain.entity.QuestionSubmit;
import com.blue.blueojbackend.domain.entity.User;
import com.blue.blueojbackend.domain.event.SubmitCreatedEvent;
import com.blue.blueojbackend.domain.vo.PageResultVO;
import com.blue.blueojbackend.domain.vo.QuestionSubmitVO;
import com.blue.blueojbackend.domain.vo.UserVO;
import com.blue.blueojbackend.exception.BusinessException;
import com.blue.blueojbackend.exception.ThrowUtils;
import com.blue.blueojbackend.mapper.QuestionMapper;
import com.blue.blueojbackend.mapper.QuestionSubmitMapper;
import com.blue.blueojbackend.mapper.UserMapper;
import com.blue.blueojbackend.service.QuestionSubmitService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class QuestionSubmitServiceImpl extends ServiceImpl<QuestionSubmitMapper, QuestionSubmit>
        implements QuestionSubmitService {

    private final QuestionMapper questionMapper;
    private final UserMapper userMapper;
    private final ApplicationEventPublisher eventPublisher;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long submitQuestion(QuestionSubmitRequest request) {
        LoginUser loginUser = UserContext.getRequired();
        CodeLanguage language = requireLanguage(request.getLanguage());
        Question question = questionMapper.selectById(request.getQuestionId());

        ThrowUtils.throwIf(question == null,
                ErrorCode.NOT_FOUND_ERROR, "题目不存在");
        ThrowUtils.throwIf(!QuestionStatus.PUBLISHED.getCode().equals(question.getStatus()),
                ErrorCode.OPERATION_ERROR, "题目暂未发布");

        QuestionSubmit submit = new QuestionSubmit();
        submit.setQuestionId(question.getId());
        submit.setUserId(loginUser.userId());
        submit.setLanguage(language.getValue());
        submit.setCode(request.getCode());
        submit.setStatus(QuestionSubmitStatus.WAITING.getCode());
        submit.setResult(JudgeResult.PENDING.getValue());
        submit.setCaseVersion(question.getCaseVersion());
        submit.setRetryCount(0);
        submit.setPassCount(0);
        submit.setTotalCount(0);

        ThrowUtils.throwIf(getBaseMapper().insert(submit) != 1,
                ErrorCode.SYSTEM_ERROR, "创建提交记录失败");
        ThrowUtils.throwIf(!questionMapper.incrementQuestionSubmitCount(question.getId()),
                ErrorCode.SYSTEM_ERROR, "更新题目提交次数失败");
        Long submitId = submit.getId();
        eventPublisher.publishEvent(new SubmitCreatedEvent(submitId));
        return submitId;
    }

    @Override
    public PageResultVO<QuestionSubmitVO> pageQuestionSubmits(QuestionSubmitPageRequest request) {
        UserContext.getRequired();
        validateFilters(request);

        String language = normalizeLanguage(request.getLanguage());
        String result = normalizeResult(request.getResult());
        LambdaQueryWrapper<QuestionSubmit> wrapper = new LambdaQueryWrapper<QuestionSubmit>()
                .eq(request.getId() != null, QuestionSubmit::getId, request.getId())
                .eq(request.getQuestionId() != null,
                        QuestionSubmit::getQuestionId, request.getQuestionId())
                .eq(request.getUserId() != null,
                        QuestionSubmit::getUserId, request.getUserId())
                .eq(language != null, QuestionSubmit::getLanguage, language)
                .eq(request.getStatus() != null,
                        QuestionSubmit::getStatus, request.getStatus())
                .eq(result != null, QuestionSubmit::getResult, result);

        applySort(wrapper, request.getSortField(), request.getSortOrder());
        Page<QuestionSubmit> page = getBaseMapper().selectPage(
                new Page<>(request.getCurrent(), request.getPageSize()), wrapper);

        List<QuestionSubmitVO> records = assembleSubmitVOs(page.getRecords());
        return new PageResultVO<>(page.getCurrent(), page.getSize(), page.getTotal(), records);
    }

    private void validateFilters(QuestionSubmitPageRequest request) {
        if (request.getStatus() != null && !QuestionSubmitStatus.isValid(request.getStatus())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "提交状态不正确");
        }
        if (StringUtils.hasText(request.getLanguage())) {
            requireLanguage(request.getLanguage());
        }
        if (StringUtils.hasText(request.getResult())
                && !JudgeResult.isValid(request.getResult().trim())) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "判题结果不正确");
        }
    }

    private CodeLanguage requireLanguage(String language) {
        if (!CodeLanguage.isValid(language)) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR, "暂不支持该编程语言");
        }
        return CodeLanguage.fromValue(language);
    }

    private String normalizeLanguage(String language) {
        return StringUtils.hasText(language)
                ? requireLanguage(language.trim()).getValue()
                : null;
    }

    private String normalizeResult(String result) {
        return StringUtils.hasText(result)
                ? result.trim().toUpperCase(Locale.ROOT)
                : null;
    }

    private void applySort(
            LambdaQueryWrapper<QuestionSubmit> wrapper,
            String sortField,
            String sortOrder) {
        if (!StringUtils.hasText(sortField)) {
            wrapper.orderByDesc(QuestionSubmit::getCreateTime, QuestionSubmit::getId);
            return;
        }

        boolean ascending = CommonConstant.SORT_ORDER_ASC.equals(sortOrder);
        switch (sortField.trim()) {
            case "id" -> wrapper.orderBy(true, ascending, QuestionSubmit::getId);
            case "questionId" -> wrapper.orderBy(true, ascending, QuestionSubmit::getQuestionId);
            case "userId" -> wrapper.orderBy(true, ascending, QuestionSubmit::getUserId);
            case "language" -> wrapper.orderBy(true, ascending, QuestionSubmit::getLanguage);
            case "status" -> wrapper.orderBy(true, ascending, QuestionSubmit::getStatus);
            case "result" -> wrapper.orderBy(true, ascending, QuestionSubmit::getResult);
            case "timeUsedMs" -> wrapper.orderBy(true, ascending, QuestionSubmit::getTimeUsedMs);
            case "memoryUsedKb" -> wrapper.orderBy(true, ascending, QuestionSubmit::getMemoryUsedKb);
            case "createTime" -> wrapper.orderBy(true, ascending, QuestionSubmit::getCreateTime);
            case "updateTime" -> wrapper.orderBy(true, ascending, QuestionSubmit::getUpdateTime);
            default -> throw new BusinessException(ErrorCode.PARAMS_ERROR, "不支持的排序字段");
        }
        wrapper.orderBy(true, ascending, QuestionSubmit::getId);
    }

    private List<QuestionSubmitVO> assembleSubmitVOs(List<QuestionSubmit> submits) {
        if (submits.isEmpty()) {
            return List.of();
        }

        List<Long> questionIds = submits.stream()
                .map(QuestionSubmit::getQuestionId)
                .distinct()
                .toList();
        List<Long> userIds = submits.stream()
                .map(QuestionSubmit::getUserId)
                .distinct()
                .toList();

        Map<Long, String> questionTitles = questionMapper.selectByIds(questionIds).stream()
                .collect(Collectors.toMap(Question::getId, Question::getTitle));
        Map<Long, UserVO> users = userMapper.selectByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, UserVO::toVO, (left, right) -> left));

        return submits.stream().map(submit -> {
            QuestionSubmitVO vo = QuestionSubmitVO.fromEntity(submit);
            vo.setQuestionTitle(questionTitles.get(submit.getQuestionId()));
            vo.setUserVO(users.get(submit.getUserId()));
            return vo;
        }).toList();
    }
}
