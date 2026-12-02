package com.blue.blueojbackend.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.blue.blueojbackend.auth.UserContext;
import com.blue.blueojbackend.common.enums.ErrorCode;
import com.blue.blueojbackend.common.enums.QuestionDifficulty;
import com.blue.blueojbackend.common.enums.QuestionStatus;
import com.blue.blueojbackend.common.enums.QuestionTagStatus;
import com.blue.blueojbackend.constant.CommonConstant;
import com.blue.blueojbackend.constant.PageParamConstant;
import com.blue.blueojbackend.domain.dto.JudgeCaseRequest;
import com.blue.blueojbackend.domain.dto.JudgeConfigRequest;
import com.blue.blueojbackend.domain.dto.QuestionPageRequest;
import com.blue.blueojbackend.domain.dto.QuestionRequest;
import com.blue.blueojbackend.domain.dto.QuestionStatusUpdateRequest;
import com.blue.blueojbackend.domain.dto.QuestionUpdateRequest;
import com.blue.blueojbackend.domain.entity.Question;
import com.blue.blueojbackend.domain.entity.QuestionCase;
import com.blue.blueojbackend.domain.entity.QuestionSolution;
import com.blue.blueojbackend.domain.entity.QuestionTag;
import com.blue.blueojbackend.domain.entity.QuestionTagRelation;
import com.blue.blueojbackend.domain.entity.User;
import com.blue.blueojbackend.domain.vo.*;
import com.blue.blueojbackend.exception.BusinessException;
import com.blue.blueojbackend.exception.ThrowUtils;
import com.blue.blueojbackend.mapper.QuestionMapper;
import com.blue.blueojbackend.mapper.QuestionTagRelationMapper;
import com.blue.blueojbackend.mapper.UserMapper;
import com.blue.blueojbackend.service.QuestionCaseService;
import com.blue.blueojbackend.service.QuestionService;
import com.blue.blueojbackend.service.QuestionSolutionService;
import com.blue.blueojbackend.service.QuestionTagRelationService;
import com.blue.blueojbackend.service.QuestionTagService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class QuestionServiceImpl extends ServiceImpl<QuestionMapper, Question> implements QuestionService {
    private final QuestionTagService questionTagService;
    private final QuestionTagRelationService questionTagRelationService;
    private final QuestionSolutionService questionSolutionService;
    private final QuestionCaseService questionCaseService;
    private final QuestionTagRelationMapper questionTagRelationMapper;
    private final UserMapper userMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long addQuestion(QuestionRequest request) {
        Long userId = UserContext.getRequired().userId();
        requireDifficulty(request.getDifficulty());

        Question question = buildNewQuestion(request, userId);
        ThrowUtils.throwIf(getBaseMapper().insert(question) != 1,
                ErrorCode.OPERATION_ERROR, "创建题目失败");

        saveSolution(question.getId(), request.getAnswer(), userId);
        saveCases(question.getId(), 1, request.getJudgeCase());
        replaceTags(question.getId(), request.getTags(), userId);
        return question.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean deleteQuestion(Long questionId) {
        requireQuestion(questionId);
        ThrowUtils.throwIf(getBaseMapper().deleteById(questionId) != 1,
                ErrorCode.OPERATION_ERROR, "删除题目失败");
        return Boolean.TRUE;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Boolean updateQuestion(Long questionId, QuestionUpdateRequest request) {
        Question existing = requireQuestion(questionId);
        Question patch = new Question();
        patch.setId(questionId);
        boolean questionChanged = applyQuestionUpdate(patch, request);
        boolean changed = questionChanged;
        Long operatorId = UserContext.getRequired().userId();

        if (request.getAnswer() != null) {
            ThrowUtils.throwIf(!StringUtils.hasText(request.getAnswer()),
                    ErrorCode.PARAMS_ERROR, "参考答案不能为空");
            upsertSolution(questionId, request.getAnswer(), operatorId);
            changed = true;
        }
        if (request.getTags() != null) {
            replaceTags(questionId, request.getTags(), operatorId);
            changed = true;
        }
        if (request.getJudgeCase() != null) {
            ThrowUtils.throwIf(request.getJudgeCase().isEmpty(),
                    ErrorCode.PARAMS_ERROR, "判题用例不能为空");
            int nextVersion = existing.getCaseVersion() + 1;
            saveCases(questionId, nextVersion, request.getJudgeCase());
            patch.setCaseVersion(nextVersion);
            questionChanged = true;
            changed = true;
        }

        ThrowUtils.throwIf(!changed, ErrorCode.PARAMS_ERROR, "没有需要更新的题目信息");
        ThrowUtils.throwIf(questionChanged && getBaseMapper().updateById(patch) != 1,
                ErrorCode.OPERATION_ERROR, "更新题目失败");
        return Boolean.TRUE;
    }

    @Override
    public QuestionAdminVO getManageQuestion(Long questionId) {
        Question question = requireQuestion(questionId);
        return assembleAdminQuestions(List.of(question)).get(0);
    }

    @Override
    public Boolean updateQuestionStatus(Long questionId, QuestionStatusUpdateRequest request) {
        requireStatus(request.getStatus());
        Question question = requireQuestion(questionId);
        if (request.getStatus().equals(question.getStatus())) {
            return Boolean.TRUE;
        }
        if (QuestionStatus.PUBLISHED.getCode().equals(request.getStatus())) {
            requirePublishReady(question);
        }
        Question patch = new Question();
        patch.setId(questionId);
        patch.setStatus(request.getStatus());
        ThrowUtils.throwIf(getBaseMapper().updateById(patch) != 1,
                ErrorCode.OPERATION_ERROR, "修改题目状态失败");
        return Boolean.TRUE;
    }

    private void requirePublishReady(Question question) {
        long solutionCount = questionSolutionService.count(new LambdaQueryWrapper<QuestionSolution>()
                .eq(QuestionSolution::getQuestionId, question.getId()));
        long caseCount = questionCaseService.count(new LambdaQueryWrapper<QuestionCase>()
                .eq(QuestionCase::getQuestionId, question.getId())
                .eq(QuestionCase::getCaseVersion, question.getCaseVersion()));
        ThrowUtils.throwIf(solutionCount == 0 || caseCount == 0,
                ErrorCode.OPERATION_ERROR, "题目缺少参考答案或判题用例，不能发布");
    }

    @Override
    public PageResultVO<QuestionAdminVO> getMyCreateQuestion(QuestionPageRequest request) {
        Long userId = UserContext.getRequired().userId();
        IPage<Question> page = queryQuestionPage(request, userId);
        return toPageResult(page, assembleAdminQuestions(page.getRecords()));
    }

    @Override
    public PageResultVO<QuestionAdminVO> listPageAllQuestions(QuestionPageRequest request) {
        IPage<Question> page = queryQuestionPage(request, null);
        return toPageResult(page, assembleAdminQuestions(page.getRecords()));
    }

    /**
     * 用户端分页浏览题目。
     *
     */
    @Override
    public PageResultVO<QuestionInfoVO> pageQueryPublishedQuestions(QuestionPageRequest questionPageRequest) {
        long current = questionPageRequest.getCurrent();
        long pageSize = questionPageRequest.getPageSize();
        this.validPageParam(current, pageSize);

        // 用户端只能看到已发布题目：状态条件写死在服务端，不读取请求里的 status
        LambdaQueryWrapper<Question> wrapper = new LambdaQueryWrapper<Question>()
                .eq(Question::getStatus, QuestionStatus.PUBLISHED.getCode())
                .eq(questionPageRequest.getDifficulty() != null,
                        Question::getDifficulty, questionPageRequest.getDifficulty())
                .like(StringUtils.hasText(questionPageRequest.getTitle()),
                        Question::getTitle, trim(questionPageRequest.getTitle()));

        // 标签过滤必须下推到 SQL：在内存里过滤会让当前页条数和 total 都失真
        List<String> tagNames = this.normalizeTagNames(questionPageRequest.getTags());
        if (CollectionUtils.isEmpty(tagNames) && !CollectionUtils.isEmpty(questionPageRequest.getTags())) {
            // 传了标签但一个都不存在/已停用：直接返回空页，
            // 不能把条件丢掉，否则会退化成「用一个不存在的标签查出全部已发布题目」
            return new PageResultVO<>(current, pageSize, 0L, List.of());
        }
        if (!tagNames.isEmpty()) {
            List<Long> matchedQuestionIds = questionTagRelationMapper
                    .selectQuestionIdsByTagNames(tagNames, tagNames.size());
            if (matchedQuestionIds.isEmpty()) {
                return new PageResultVO<>(current, pageSize, 0L, List.of());
            }
            wrapper.in(Question::getId, matchedQuestionIds);
        }

        this.applySort(wrapper, questionPageRequest);

        Page<Question> page = new Page<>();
        page.setCurrent(current);
        page.setSize(pageSize);
        Page<Question> pageResult = this.getBaseMapper().selectPage(page, wrapper);

        // 批量装配标签和样例用例，避免按题目逐条查库
        List<QuestionInfoVO> questionInfoVOS = this.assembleQuestionInfoVOs(pageResult.getRecords());

        PageResultVO<QuestionInfoVO> pageResultVO = new PageResultVO<>();
        pageResultVO.setCurrentPage(current);
        pageResultVO.setPageSize(pageSize);
        pageResultVO.setTotalData(pageResult.getTotal());
        pageResultVO.setData(questionInfoVOS);
        //返回业务结果
        return pageResultVO;
    }

    /**
     * 用户端题目详情。
     *
     */
    @Override
    public QuestionInfoVO getPublishedQuestionInfo(Long questionId) {
        Question question = this.getBaseMapper().selectById(questionId);
        ThrowUtils.throwIf(
                question == null || !QuestionStatus.PUBLISHED.getCode().equals(question.getStatus()),
                ErrorCode.NOT_FOUND_ERROR,
                "题目不存在或未发布"
        );
        //标签来自数据库本身，直接去重即可，不需要逐条校验标签是否存在
        List<String> allTagNamesOfOneQuestion = questionTagService.getAllTagNamesOfOneQuestion(questionId).stream()
                .filter(StringUtils::hasText)
                .distinct()
                .toList();
        QuestionCase sampleCase = this.loadSampleCases(List.of(question)).get(questionId);
        return this.buildQuestionInfoVO(question, allTagNamesOfOneQuestion, sampleCase);
    }

    private void validPageParam(long currentPage, long pageSize) {
        if (currentPage >= PageParamConstant.MIN_CURRENT_PAGE && currentPage <= PageParamConstant.MAX_CURRENT_PAGE && pageSize <= PageParamConstant.MAX_PAGE_SIZE)
            return;
        else throw new BusinessException(ErrorCode.PARAMS_ERROR);
    }

    private List<QuestionInfoVO> assembleQuestionInfoVOs(List<Question> questions) {
        if (questions.isEmpty()) {
            return List.of();
        }
        Map<Long, List<String>> tagNames = this.loadTagNames(questions);
        Map<Long, QuestionCase> sampleCases = this.loadSampleCases(questions);
        return questions.stream()
                .map(question -> this.buildQuestionInfoVO(
                        question,
                        tagNames.getOrDefault(question.getId(), List.of()),
                        sampleCases.get(question.getId())))
                .toList();
    }

    /**
     * 本方法封装了题目配置，题目信息本身，题目用例.
     * 后续如果有新的参数加入，需要维护本方法
     */
    private QuestionInfoVO buildQuestionInfoVO(Question question, List<String> tagNames, QuestionCase sampleCase) {
        QuestionInfoVO questionInfoVO = new QuestionInfoVO();
        BeanUtils.copyProperties(question, questionInfoVO);
        //获取题目配置
        questionInfoVO.setJudgeConfigVO(JudgeConfigVO.fromEntity(question));
        //获取题目样例用例：可能一个都没配，这里给 null，不再抛系统异常
        questionInfoVO.setJudgeCaseVO(sampleCase == null ? null : JudgeCaseVO.fromEntity(sampleCase));
        //设置题目标签名称
        questionInfoVO.setTagNames(tagNames);
        return questionInfoVO;
    }

    /**
     * 一次查出所有题目的样例用例，并且只保留「当前 caseVersion」那一份，
     * 避免题目更新过用例后把旧版本样例展示给用户。
     */
    private Map<Long, QuestionCase> loadSampleCases(List<Question> questions) {
        Map<Long, Integer> caseVersions = new HashMap<>();
        for (Question question : questions) {
            caseVersions.put(question.getId(), question.getCaseVersion());
        }
        return questionCaseService.list(new LambdaQueryWrapper<QuestionCase>()
                        .in(QuestionCase::getQuestionId, caseVersions.keySet())
                        .eq(QuestionCase::getIsSample, 1)
                        .orderByAsc(QuestionCase::getQuestionId, QuestionCase::getCaseOrder))
                .stream()
                .filter(questionCase -> Objects.equals(
                        questionCase.getCaseVersion(), caseVersions.get(questionCase.getQuestionId())))
                .collect(Collectors.toMap(
                        QuestionCase::getQuestionId,
                        Function.identity(),
                        (first, second) -> first));
    }

    private IPage<Question> queryQuestionPage(
            QuestionPageRequest request,
            Long forcedUserId
    ) {
        LambdaQueryWrapper<Question> wrapper = new LambdaQueryWrapper<Question>()
                .eq(request.getId() != null, Question::getId, request.getId())
                .like(StringUtils.hasText(request.getTitle()), Question::getTitle, trim(request.getTitle()))
                .eq(request.getDifficulty() != null, Question::getDifficulty, request.getDifficulty())
                .eq(request.getStatus() != null, Question::getStatus, request.getStatus())
                .like(StringUtils.hasText(request.getSource()), Question::getSource, trim(request.getSource()))
                .eq(forcedUserId != null, Question::getUserId, forcedUserId)
                .eq(forcedUserId == null && request.getUserId() != null,
                        Question::getUserId, request.getUserId());

        List<String> tagNames = normalizeTagNames(request.getTags());
        if (!tagNames.isEmpty()) {
            List<Long> questionIds = questionTagRelationMapper
                    .selectQuestionIdsByTagNames(tagNames, tagNames.size());
            if (questionIds.isEmpty()) {
                return new Page<>(request.getCurrent(), request.getPageSize(), 0);
            }
            wrapper.in(Question::getId, questionIds);
        }

        applySort(wrapper, request);
        return getBaseMapper().selectPage(
                new Page<>(request.getCurrent(), request.getPageSize()),
                wrapper
        );
    }

    private void applySort(LambdaQueryWrapper<Question> wrapper, QuestionPageRequest request) {
        String sortField = trim(request.getSortField());
        if (sortField == null) {
            wrapper.orderByDesc(Question::getCreateTime, Question::getId);
            return;
        }
        boolean ascending = CommonConstant.SORT_ORDER_ASC.equals(request.getSortOrder());
        switch (sortField) {
            case "id" -> wrapper.orderBy(true, ascending, Question::getId);
            case "title" -> wrapper.orderBy(true, ascending, Question::getTitle);
            case "difficulty" -> wrapper.orderBy(true, ascending, Question::getDifficulty);
            case "status" -> wrapper.orderBy(true, ascending, Question::getStatus);
            case "submitNum" -> wrapper.orderBy(true, ascending, Question::getSubmitNum);
            case "acceptedNum" -> wrapper.orderBy(true, ascending, Question::getAcceptedNum);
            case "thumbNum" -> wrapper.orderBy(true, ascending, Question::getThumbNum);
            case "favourNum" -> wrapper.orderBy(true, ascending, Question::getFavourNum);
            case "createTime" -> wrapper.orderBy(true, ascending, Question::getCreateTime);
            case "updateTime" -> wrapper.orderBy(true, ascending, Question::getUpdateTime);
            default -> throw new BusinessException(ErrorCode.PARAMS_ERROR, "不支持的排序字段");
        }
        wrapper.orderBy(true, ascending, Question::getId);
    }

    private List<QuestionAdminVO> assembleAdminQuestions(List<Question> questions) {
        if (questions.isEmpty()) {
            return List.of();
        }
        Map<Long, List<String>> tags = loadTagNames(questions);
        Map<Long, List<JudgeCaseVO>> allCases = loadCurrentCases(questions, false);
        Map<Long, QuestionSolution> solutions = loadSolutions(questions);
        Map<Long, UserVO> users = loadUsers(questions);

        return questions.stream().map(question -> {
            QuestionVO base = QuestionVO.fromEntity(question);
            base.setTags(tags.getOrDefault(question.getId(), List.of()));
            base.setSampleCases(allCases.getOrDefault(question.getId(), List.of()).stream()
                    .filter(JudgeCaseVO::getSample)
                    .toList());
            base.setUserVO(users.get(question.getUserId()));

            QuestionAdminVO vo = new QuestionAdminVO();
            BeanUtils.copyProperties(base, vo);
            QuestionSolution solution = solutions.get(question.getId());
            vo.setAnswer(solution == null ? null : solution.getContent());
            vo.setCaseVersion(question.getCaseVersion());
            vo.setJudgeCase(allCases.getOrDefault(question.getId(), List.of()));
            return vo;
        }).toList();
    }

    private Map<Long, List<String>> loadTagNames(List<Question> questions) {
        List<Long> questionIds = questionIds(questions);
        List<QuestionTagRelation> relations = questionTagRelationService.list(
                new LambdaQueryWrapper<QuestionTagRelation>()
                        .in(QuestionTagRelation::getQuestionId, questionIds)
        );
        if (relations.isEmpty()) {
            return Map.of();
        }
        Set<Long> tagIds = relations.stream().map(QuestionTagRelation::getTagId).collect(Collectors.toSet());
        Map<Long, String> names = questionTagService.listByIds(tagIds).stream()
                .collect(Collectors.toMap(QuestionTag::getId, QuestionTag::getName));
        return relations.stream()
                .filter(relation -> names.containsKey(relation.getTagId()))
                .collect(Collectors.groupingBy(
                        QuestionTagRelation::getQuestionId,
                        Collectors.mapping(relation -> names.get(relation.getTagId()), Collectors.toList())
                ));
    }

    private Map<Long, List<JudgeCaseVO>> loadCurrentCases(
            List<Question> questions,
            boolean samplesOnly
    ) {
        Map<Long, Integer> versions = questions.stream()
                .collect(Collectors.toMap(Question::getId, Question::getCaseVersion));
        LambdaQueryWrapper<QuestionCase> wrapper = new LambdaQueryWrapper<QuestionCase>()
                .in(QuestionCase::getQuestionId, versions.keySet())
                .eq(samplesOnly, QuestionCase::getIsSample, 1)
                .orderByAsc(QuestionCase::getQuestionId, QuestionCase::getCaseOrder);
        return questionCaseService.list(wrapper).stream()
                .filter(questionCase -> questionCase.getCaseVersion()
                        .equals(versions.get(questionCase.getQuestionId())))
                .collect(Collectors.groupingBy(
                        QuestionCase::getQuestionId,
                        Collectors.mapping(JudgeCaseVO::fromEntity, Collectors.toList())
                ));
    }

    private Map<Long, QuestionSolution> loadSolutions(List<Question> questions) {
        return questionSolutionService.list(new LambdaQueryWrapper<QuestionSolution>()
                        .in(QuestionSolution::getQuestionId, questionIds(questions)))
                .stream()
                .collect(Collectors.toMap(QuestionSolution::getQuestionId, Function.identity()));
    }

    private Map<Long, UserVO> loadUsers(List<Question> questions) {
        Set<Long> userIds = questions.stream().map(Question::getUserId).collect(Collectors.toSet());
        return userMapper.selectByIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, UserVO::toVO));
    }

    private Question buildNewQuestion(QuestionRequest request, Long userId) {
        JudgeConfigRequest config = request.getJudgeConfig();
        Question question = new Question();
        question.setTitle(request.getTitle().trim());
        question.setContent(request.getContent());
        question.setDifficulty(request.getDifficulty());
        question.setStatus(QuestionStatus.DRAFT.getCode());
        question.setSource(trim(request.getSource()));
        question.setTimeLimitMs(config.getTimeLimit());
        question.setMemoryLimitMb(config.getMemoryLimit());
        question.setStackLimitMb(config.getStackLimit());
        question.setOutputLimitKb(config.getOutputLimit());
        question.setCaseVersion(1);
        question.setSubmitNum(0L);
        question.setAcceptedNum(0L);
        question.setThumbNum(0);
        question.setFavourNum(0);
        question.setUserId(userId);
        return question;
    }

    private boolean applyQuestionUpdate(Question question, QuestionUpdateRequest request) {
        boolean changed = false;
        if (request.getTitle() != null) {
            ThrowUtils.throwIf(!StringUtils.hasText(request.getTitle()), ErrorCode.PARAMS_ERROR, "题目标题不能为空");
            question.setTitle(request.getTitle().trim());
            changed = true;
        }
        if (request.getContent() != null) {
            ThrowUtils.throwIf(!StringUtils.hasText(request.getContent()), ErrorCode.PARAMS_ERROR, "题目内容不能为空");
            question.setContent(request.getContent());
            changed = true;
        }
        if (request.getDifficulty() != null) {
            requireDifficulty(request.getDifficulty());
            question.setDifficulty(request.getDifficulty());
            changed = true;
        }
        if (request.getStatus() != null) {
            requireStatus(request.getStatus());
            question.setStatus(request.getStatus());
            changed = true;
        }
        if (request.getSource() != null) {
            question.setSource(trim(request.getSource()));
            changed = true;
        }
        if (request.getJudgeConfig() != null) {
            JudgeConfigRequest config = request.getJudgeConfig();
            question.setTimeLimitMs(config.getTimeLimit());
            question.setMemoryLimitMb(config.getMemoryLimit());
            question.setStackLimitMb(config.getStackLimit());
            question.setOutputLimitKb(config.getOutputLimit());
            changed = true;
        }
        return changed;
    }

    private void saveCases(Long questionId, int version, List<JudgeCaseRequest> requests) {
        List<QuestionCase> cases = new ArrayList<>(requests.size());
        for (int i = 0; i < requests.size(); i++) {
            JudgeCaseRequest request = requests.get(i);
            QuestionCase questionCase = new QuestionCase();
            questionCase.setQuestionId(questionId);
            questionCase.setCaseVersion(version);
            questionCase.setCaseOrder(i + 1);
            questionCase.setInputData(request.getInput());
            questionCase.setExpectedOutput(request.getOutput());
            questionCase.setIsSample(Boolean.TRUE.equals(request.getSample()) ? 1 : 0);
            cases.add(questionCase);
        }
        ThrowUtils.throwIf(!questionCaseService.saveBatch(cases),
                ErrorCode.OPERATION_ERROR, "保存判题用例失败");
    }

    private void saveSolution(Long questionId, String answer, Long userId) {
        QuestionSolution solution = new QuestionSolution();
        solution.setQuestionId(questionId);
        solution.setContent(answer);
        solution.setUpdatedBy(userId);
        ThrowUtils.throwIf(!questionSolutionService.save(solution),
                ErrorCode.OPERATION_ERROR, "保存题目答案失败");
    }

    private void upsertSolution(Long questionId, String answer, Long userId) {
        QuestionSolution solution = questionSolutionService.getOne(
                new LambdaQueryWrapper<QuestionSolution>().eq(QuestionSolution::getQuestionId, questionId)
        );
        if (solution == null) {
            saveSolution(questionId, answer, userId);
            return;
        }
        solution.setContent(answer);
        solution.setUpdatedBy(userId);
        ThrowUtils.throwIf(!questionSolutionService.updateById(solution),
                ErrorCode.OPERATION_ERROR, "更新题目答案失败");
    }

    private void replaceTags(Long questionId, List<String> requestTags, Long userId) {
        List<String> names = normalizeTagNames(requestTags);
        List<Long> tagIds = names.stream().map(name -> findOrCreateTag(name, userId)).toList();
        questionTagRelationService.updateQuestionTags(questionId, tagIds);
    }

    private Long findOrCreateTag(String name, Long userId) {
        QuestionTag existing = questionTagService.getOne(
                new LambdaQueryWrapper<QuestionTag>().eq(QuestionTag::getName, name)
        );
        if (existing != null) {
            ThrowUtils.throwIf(!QuestionTagStatus.ENABLED.getCode().equals(existing.getStatus()),
                    ErrorCode.PARAMS_ERROR, "标签已停用：" + name);
            return existing.getId();
        }
        QuestionTag tag = new QuestionTag();
        tag.setName(name);
        tag.setStatus(QuestionTagStatus.ENABLED.getCode());
        tag.setCreatedBy(userId);
        try {
            ThrowUtils.throwIf(!questionTagService.save(tag), ErrorCode.OPERATION_ERROR, "创建标签失败");
            return tag.getId();
        } catch (DuplicateKeyException exception) {
            QuestionTag concurrent = questionTagService.getOne(
                    new LambdaQueryWrapper<QuestionTag>().eq(QuestionTag::getName, name)
            );
            if (concurrent == null) {
                throw exception;
            }
            return concurrent.getId();
        }
    }


    private Question requireQuestion(Long questionId) {
        Question question = getBaseMapper().selectById(questionId);
        if (question == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "题目不存在");
        }
        return question;
    }

    private void requireDifficulty(Integer difficulty) {
        ThrowUtils.throwIf(!QuestionDifficulty.isValid(difficulty),
                ErrorCode.PARAMS_ERROR, "题目难度不正确");
    }

    private void requireStatus(Integer status) {
        ThrowUtils.throwIf(!QuestionStatus.isValid(status),
                ErrorCode.PARAMS_ERROR, "题目状态不正确");
    }

    private List<Long> questionIds(List<Question> questions) {
        return questions.stream().map(Question::getId).toList();
    }

    private String trim(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private <T> PageResultVO<T> toPageResult(IPage<Question> page, List<T> records) {
        return new PageResultVO<>(page.getCurrent(), page.getSize(), page.getTotal(), records);
    }

    //判断标签是否存在
    private boolean tagNameIsValid(String tagName) {
        if (!StringUtils.hasText(tagName)) return false;
        QuestionTag questionTag = questionTagService.getOne(new LambdaQueryWrapper<QuestionTag>().eq(QuestionTag::getName, tagName.trim()));
        if (questionTag == null) {
            return false;
        }
        return true;
    }

    //获取有效标签集合
    private List<String> normalizeTagNames(List<String> tagNames) {
        //首先判断传入的tagNames是否本身不为空
        if (CollectionUtils.isEmpty(tagNames)) {
            return Collections.emptyList();
        }
        LinkedHashSet<String> validTagNames = new LinkedHashSet<>();
        for (String tagName : tagNames) {
            //只把有效的标签加入到集合当中
            if (StringUtils.hasText(tagName)) {
                //有效，去除无效空格，然后加入到结合当中
                validTagNames.add(tagName);
            }
        }
        //去除数据库当中不存在的标题名
        return validTagNames.stream().filter(this::tagNameIsValid).collect(Collectors.toList());
    }
}
