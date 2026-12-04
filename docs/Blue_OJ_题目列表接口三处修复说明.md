# 题目列表接口的三处修复：标签下推、total 回填、批量装配

> 本文说明 `blue-oj-backend` 项目中「用户端分页浏览题目」接口（`pageQueryPublishedQuestions`）存在的三个问题，以及对应的修复方案。
> 文档自包含，阅读者无需访问原仓库。

---

## 0. 范围

只讲三件事：

1. **标签下推** —— 标签过滤从"分页之后的内存过滤"改为"进 SQL 的 WHERE 条件"
2. **total 回填** —— 分页响应里从未赋值的总条数
3. **批量装配** —— 从"逐条查关联表"改为"一次查全 + 内存对齐"

这三者不是三个独立优化，而是同一个接口上的同一条链（见第 5 节）。

---

## 1. 背景

### 1.1 技术栈

| 项 | 版本 |
|---|---|
| Java | 17 |
| Spring Boot | 4.2.0 |
| MyBatis-Plus | 3.5.18（`mybatis-plus-spring-boot4-starter`） |
| 数据库 | MySQL |
| 认证 | RS256 JWT + Redis 黑名单 |

分层：`controller / service(impl) / mapper / domain(dto·entity·vo)`。
所有接口返回统一包装 `BaseResponse<T>`，分页数据用 `PageResultVO<T>`。

### 1.2 涉及的接口

```java
@RestController
@RequestMapping("/question")
public class QuestionController {

    // 用户端：分页浏览已发布题目（本文讨论的接口）
    @PostMapping("/list/page/published")
    @RequiredUserLogin
    public BaseResponse<PageResultVO<QuestionInfoVO>> queryPublishedQuestions(
            @RequestBody @Valid QuestionPageRequest questionPageRequest) { ... }

    // 用户端：题目详情
    @GetMapping("/get/published/info/{questionId}")
    @RequiredUserLogin
    public BaseResponse<QuestionInfoVO> getPublishedQuestionInfo(
            @PathVariable @Positive Long questionId) { ... }
}
```

请求体 `QuestionPageRequest extends PageRequest`：

```java
public class QuestionPageRequest extends PageRequest {
    private Long id;
    private String title;
    private Integer difficulty;
    private Integer status;
    private String source;
    private List<String> tags;      // 标签名称列表
    private Long userId;
}

public class PageRequest {
    private long current = 1;
    private long pageSize = 10;     // @Min(1) @Max(100)
    private String sortField;
    private String sortOrder = "ascend";
}
```

响应体：

```java
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PageResultVO<T> {
    private long currentPage;
    private long pageSize;
    private long totalData;    // ← 问题二就出在这个字段
    private List<T> data;
}
```

### 1.3 涉及的实体与表

> 以下结构由实体类推断，仓库中没有 DDL 文件。

```
question
  id, createTime, updateTime, isDelete,
  title, content, difficulty, status, source,
  timeLimitMs, memoryLimitMb, stackLimitMb, outputLimitKb,
  caseVersion, submitNum, acceptedNum, thumbNum, favourNum,
  userId

question_case
  id, questionId, caseVersion, caseOrder,
  inputData, expectedOutput, isSample, createTime

question_tag
  id, name, status(0=禁用,1=启用), createdBy, createTime, updateTime

question_tag_relation          -- 题目与标签的多对多中间表
  id, questionId, tagId, createTime

question_solution              -- 题目参考答案
  id, questionId, content, updatedBy, createTime, updateTime
```

关系：

| 关系 | 形态 |
|---|---|
| question ↔ question_tag | N : N，经 `question_tag_relation` |
| question → question_case | 1 : N，且按 `caseVersion` 分版本 |
| question → question_solution | 1 : 1 |
| question → user | N : 1 |

### 1.4 改造前的完整代码

```java
@Override
public PageResultVO<QuestionInfoVO> pageQueryPublishedQuestions(QuestionPageRequest questionPageRequest) {
    LambdaQueryWrapper<Question> wrapper = new LambdaQueryWrapper<>();
    //获取分页查询条件
    this.getPageQueryWrapper(questionPageRequest, wrapper);
    this.validPageParam(questionPageRequest.getCurrent(), questionPageRequest.getPageSize());
    long current = questionPageRequest.getCurrent();
    long pageSize = questionPageRequest.getPageSize();
    Page<Question> page = new Page<>();
    page.setCurrent(current);
    page.setSize(pageSize);
    //获取题目标签名称
    List<@Size(max = 32, message = "标签名称长度不能超过 32") String> tagNames =
            this.normalizeTagNames(questionPageRequest.getTags());
    //分页查询获取到题目详情信息
    Page<Question> pageResult = this.getBaseMapper().selectPage(page, wrapper);
    //进行业务处理
    List<QuestionInfoVO> questionInfoVOS =
            pageResult.getRecords()
                    .stream()
                    .filter(question -> this.requiredUserSelectedTagNames(tagNames, question.getId()))
                    .map(question -> this.assembleQuestionInfoVO(question, tagNames))
                    .collect(Collectors.toList());
    PageResultVO<QuestionInfoVO> pageResultVO = new PageResultVO<>();
    pageResultVO.setCurrentPage(current);
    pageResultVO.setPageSize(pageSize);
    pageResultVO.setData(questionInfoVOS);
    //返回业务结果
    return pageResultVO;
}
```

它依赖的三个辅助方法：

```java
// ① 组装 WHERE 条件——注意标签没有在这里出现
private void getPageQueryWrapper(QuestionPageRequest questionPageRequest, LambdaQueryWrapper<Question> wrapper) {
    wrapper.eq(questionPageRequest.getDifficulty() != null, Question::getDifficulty, questionPageRequest.getDifficulty())
            .eq(QuestionStatus.isValid(questionPageRequest.getStatus()), Question::getStatus, questionPageRequest.getStatus())
            .like(StringUtils.hasText(questionPageRequest.getTitle()),
                    Question::getTitle, questionPageRequest.getTitle().trim());
    this.applySort(wrapper, questionPageRequest);
}

// ② 判断某题是否包含所有请求标签 —— 每题查一次库
private boolean requiredUserSelectedTagNames(List<String> tagNames, Long questionId) {
    List<String> allTagNamesOfOneQuestion = questionTagService.getAllTagNamesOfOneQuestion(questionId);
    return allTagNamesOfOneQuestion.containsAll(tagNames);
}

// ③ 装配单条 VO —— 每题再查一次库
private QuestionInfoVO assembleQuestionInfoVO(Question question, List<String> tagNames) {
    QuestionInfoVO questionInfoVO = new QuestionInfoVO();
    BeanUtils.copyProperties(question, questionInfoVO);

    JudgeConfigVO judgeConfigVO = new JudgeConfigVO();
    judgeConfigVO.setMemoryLimit(question.getMemoryLimitMb());
    judgeConfigVO.setOutputLimit(question.getOutputLimitKb());
    judgeConfigVO.setStackLimit(question.getStackLimitMb());
    judgeConfigVO.setTimeLimit(question.getTimeLimitMs());
    questionInfoVO.setJudgeConfigVO(judgeConfigVO);

    QuestionCase questionCase = this.getSampleQuestionCaseOfOneQuestion(question.getId());
    JudgeCaseVO judgeCaseVO = JudgeCaseVO.fromEntity(questionCase);
    judgeCaseVO.setCaseOrder(questionCase.getCaseOrder());
    judgeCaseVO.setInput(questionCase.getInputData());
    judgeCaseVO.setOutput(questionCase.getExpectedOutput());
    judgeCaseVO.setSample(questionCase.getIsSample() == 0 ? Boolean.FALSE : Boolean.TRUE);
    questionInfoVO.setJudgeCaseVO(judgeCaseVO);

    questionInfoVO.setTagNames(tagNames);       // ← 塞的是请求参数
    return questionInfoVO;
}

// ④ 查单题样例用例
private QuestionCase getSampleQuestionCaseOfOneQuestion(Long questionId) {
    QuestionCase sampleQuestionCase = questionCaseService.getOne(
            new LambdaQueryWrapper<QuestionCase>()
                    .eq(QuestionCase::getQuestionId, questionId)
                    .eq(QuestionCase::getIsSample, Integer.valueOf(1)));
    ThrowUtils.throwIf(sampleQuestionCase == null, ErrorCode.SYSTEM_ERROR);
    return sampleQuestionCase;
}
```

---

## 2. 问题一：标签过滤发生在分页之后（标签下推）

### 2.1 问题在哪

`getPageQueryWrapper`（①）拼进 `wrapper` 的条件只有 `difficulty / status / title`，**标签不在其中**。

标签是通过 ② `requiredUserSelectedTagNames` 在 `selectPage` **之后**用 `stream().filter()` 做的，属于纯内存过滤。

也就是说执行顺序是：

```
按非标签条件分页取一页  →  再在这一页里剔掉标签不匹配的
```

### 2.2 具体后果

假设库里有 **100 道已发布题目**，其中 **15 道**带「数组」标签，`pageSize = 10`：

| 请求页 | SQL 取回的 10 条 | 内存过滤后 | 前端看到 |
|---|---|---|---|
| 第 1 页 | 最新 10 条，其中 2 条带「数组」 | 2 条 | 2 条 |
| 第 2 页 | 再 10 条，其中 1 条带「数组」 | 1 条 | 1 条 |
| 第 3 页 | 10 条，0 条命中 | **0 条** | 空页 |
| … | … | … | 剩余 12 道带「数组」的题**永远翻不到** |

同时 `total` 来自 `select count(*) from question where difficulty=? and title like ?`，**不含标签条件**，所以是 100。

前端算总页数 `ceil(100 / 10) = 10`，但真正有内容的只有前两页的一小部分，第 3 页起全空。

数据量越大越隐蔽：小数据能蒙对，上量后表现为"这个标签下就两三道题"。

### 2.3 修复方案

把标签拆成两步，改成 SQL 条件：

1. 先用一条查询拿到"同时带全部请求标签"的题目 id 集合；
2. 把这个集合通过 `IN` 拼进主查询的 `WHERE`。

第 1 步复用项目里已有的 SQL（`QuestionTagRelationMapper.xml`）：

```xml
<select id="selectQuestionIdsByTagNames" resultType="java.lang.Long">
    SELECT relation.questionId
    FROM question_tag_relation relation
    INNER JOIN question_tag tag ON tag.id = relation.tagId
    WHERE tag.status = 1
    AND tag.name IN
    <foreach collection="tagNames" item="tagName" open="(" separator="," close=")">
        #{tagName}
    </foreach>
    GROUP BY relation.questionId
    HAVING COUNT(DISTINCT tag.id) = #{tagCount}
</select>
```

**`HAVING` 是关键**：`IN` 本身是 OR 语义，`HAVING COUNT(DISTINCT tag.id) = tagCount` 把它掰回 AND 语义——题目必须同时命中全部请求标签，与原内存版 `containsAll` 一致。

| 题目标签 | 请求 `[数组, 双指针]` 命中数 | `COUNT = 2` ? | 结果 |
|---|---|---|---|
| `[数组, 双指针, 哈希]` | 2 | ✓ | 保留 |
| `[数组, 哈希]` | 1 | ✗ | 排除 |

### 2.4 修复后的代码

```java
@Override
public PageResultVO<QuestionInfoVO> pageQueryPublishedQuestions(QuestionPageRequest questionPageRequest) {
    long current = questionPageRequest.getCurrent();
    long pageSize = questionPageRequest.getPageSize();
    this.validPageParam(current, pageSize);

    // 1. 状态由服务端强制锁定，不接受客户端传参覆盖
    LambdaQueryWrapper<Question> wrapper = new LambdaQueryWrapper<Question>()
            .eq(Question::getStatus, QuestionStatus.PUBLISHED.getCode())
            .eq(questionPageRequest.getDifficulty() != null,
                    Question::getDifficulty, questionPageRequest.getDifficulty())
            .like(StringUtils.hasText(questionPageRequest.getTitle()),
                    Question::getTitle, trim(questionPageRequest.getTitle()));

    // 2. 标签过滤下推到 SQL
    List<String> tagNames = this.normalizeTagNames(questionPageRequest.getTags());
    if (CollectionUtils.isEmpty(tagNames) && !CollectionUtils.isEmpty(questionPageRequest.getTags())) {
        // 传了标签但一个都不存在/已停用 → 返回空页，不能把条件丢掉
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

    List<QuestionInfoVO> questionInfoVOS = this.assembleQuestionInfoVOs(pageResult.getRecords());

    PageResultVO<QuestionInfoVO> pageResultVO = new PageResultVO<>();
    pageResultVO.setCurrentPage(current);
    pageResultVO.setPageSize(pageSize);
    pageResultVO.setTotalData(pageResult.getTotal());
    pageResultVO.setData(questionInfoVOS);
    return pageResultVO;
}
```

### 2.5 两个必须处理的边界

| 边界 | 处理 | 原因 |
|---|---|---|
| 标签命中 0 道题 | 在 `in(...)` 前判断 `matchedQuestionIds.isEmpty()` 并直接返回空页 | `IN ()` 空集合是 SQL 语法错误 |
| 传了标签但 `normalize` 后为空 | 判断 `tagNames.isEmpty() && !request.getTags().isEmpty()` 返回空页 | 否则过滤条件被静默丢弃，退化成"查全部" |

第二条是安全性质的：`normalizeTagNames` 会丢弃库里不存在的标签，若只判断 `tagNames.isEmpty()` 就跳过过滤，那么"按一个不存在的标签查"会返回**全部已发布题目**。

### 2.6 语义变化（需明确告知）

原内存版走 `getAllTagNamesOfOneQuestion`，该 SQL **不过滤** `tag.status`：

```sql
select name from question_tag
where id in (select tagId from question_tag_relation where #{questionId} = qtr.questionId)
```

下推版 SQL **过滤了** `tag.status = 1`。

因此：**停用标签在旧逻辑里算命中，在新逻辑里不算**。新行为更合理（停用标签不应参与检索），如需严格保持旧行为，删除 XML 里那行 `AND tag.status = 1` 即可。

---

## 3. 问题二：total 从未回填

### 3.1 问题在哪

原代码构造 `PageResultVO` 时：

```java
PageResultVO<QuestionInfoVO> pageResultVO = new PageResultVO<>();
pageResultVO.setCurrentPage(current);
pageResultVO.setPageSize(pageSize);
pageResultVO.setData(questionInfoVOS);
// ← 没有 setTotalData
```

`PageResultVO.totalData` 是 `long` 基本类型，未赋值即 **0**，不报错、不告警。

### 3.2 后果

前端分页组件通常按 `Math.ceil(totalData / pageSize)` 算总页数：

```js
Math.ceil(0 / 10)   // = 0
```

结果是：列表里有数据，但"下一页"按钮禁用、页码只有 1、或显示"共 0 条"。用户无法翻页。

### 3.3 total 从哪来

MyBatis-Plus 注册了 `PaginationInnerInterceptor`：

```java
@Bean
public MybatisPlusInterceptor mybatisPlusInterceptor() {
    MybatisPlusInterceptor interceptor = new MybatisPlusInterceptor();
    PaginationInnerInterceptor pagination = new PaginationInnerInterceptor(DbType.MYSQL);
    pagination.setOverflow(false);      // 页码越界返回空页，而非回到第 1 页
    pagination.setMaxLimit(100L);       // pageSize 硬上限
    interceptor.addInnerInterceptor(pagination);
    return interceptor;
}
```

`selectPage` 被拆成两条 SQL：

```sql
-- ① 总数（自动去掉 order by、简化成 count(*)）
select count(*) from question where status = 1 and ...
-- ② 当前页
select * from question where status = 1 and ... order by createTime desc limit 10
```

count 结果回填到传入的 `Page` 对象，因此 `pageResult.getTotal()` 就是现成总数。

### 3.4 修复

```java
pageResultVO.setTotalData(pageResult.getTotal());
```

也可以用全参构造器，让编译器强制填上（同类的 `toPageResult` 就是这么写的，所以管理端 total 一直是对的）：

```java
private <T> PageResultVO<T> toPageResult(IPage<Question> page, List<T> records) {
    return new PageResultVO<>(page.getCurrent(), page.getSize(), page.getTotal(), records);
}
```

**注意**：`Page.getTotal()` 在 `page.setSearchCount(false)` 时为 0，不可读；本项目未关闭，可安全使用。

---

## 4. 问题三：逐条装配（N+1）→ 批量装配

### 4.1 原来的形态

```java
pageResult.getRecords().stream()
        .filter(question -> this.requiredUserSelectedTagNames(tagNames, question.getId()))  // 每题 1 次查询
        .map(question -> this.assembleQuestionInfoVO(question, tagNames))                   // 每题 1 次查询
```

看起来是干净的流式代码，但 lambda 内部调用了 Service，等价于：

```
q1 → 查标签 → 查样例 → 拼 VO1
q2 → 查标签 → 查样例 → 拼 VO2
...
```

**装配动作和数据获取动作绑定在同一个迭代里**，拼一个对象就回数据库取一次。

SQL 次数：

```
count            1 次
分页             1 次
标签（每题）      N 次
样例（每题）      N 次
────────────────────────
合计             2N + 2 次
```

`pageSize` 上限 100 → 最坏 202 次。且 N 由客户端参数控制。

### 4.2 两个被 N+1 掩盖的 bug

**bug A：列表页的 `tagNames` 是请求参数，不是题目的真实标签**

```java
.map(question -> this.assembleQuestionInfoVO(question, tagNames))
//                                              ↑ 用户传来的筛选条件
...
questionInfoVO.setTagNames(tagNames);   // 直接塞进 VO
```

| 用户操作 | 列表页显示 | 真实标签 |
|---|---|---|
| 不筛选 | `[]` | `[数组, 双指针]` |
| 筛「数组」 | 每题都是 `["数组"]` | `[数组, 双指针, 哈希]` |

而 `requiredUserSelectedTagNames` 已经查过一次真实标签用于 `containsAll` —— 查回来的数据没有用于展示，属于重复浪费。

**bug B：样例用例不按 `caseVersion` 过滤，且会抛异常**

`getSampleQuestionCaseOfOneQuestion` 的查询条件只有 `questionId + isSample = 1`，没有版本。

但 `updateQuestion` 更新用例时会新增版本而不删除旧版本：

```java
int nextVersion = existing.getCaseVersion() + 1;
saveCases(questionId, nextVersion, request.getJudgeCase());
```

因此只要题目更新过一次用例，库里就会有 v1、v2 两套样例，`getOne(wrapper)` 匹配到 2 条 → MyBatis-Plus 默认 `throwEx = true` → 抛 `TooManyResultsException` → 接口 500。

即使不抛，也可能返回**旧版本样例**，与当前判题用例不一致。

另外 `questionCase.getIsSample() == 0` 会对 `Integer` 拆箱，字段为 NULL 时 NPE。

### 4.3 批量装配的做法

分三层：

```
assembleQuestionInfoVOs()   编排：先装载，再拼装
    ├── loadTagNames()      装载：查库，返回 Map
    ├── loadSampleCases()   装载：查库，返回 Map
    └── buildQuestionInfoVO() 装配：纯内存，零 SQL
```

**装载器**（标签，返回 `Map<questionId, List<tagName>>`）：

```java
private Map<Long, List<String>> loadTagNames(List<Question> questions) {
    List<QuestionTagRelation> relations = questionTagRelationService.list(
            new LambdaQueryWrapper<QuestionTagRelation>()
                    .in(QuestionTagRelation::getQuestionId, questionIds(questions)));

    if (relations.isEmpty()) {
        return Map.of();
    }
    Set<Long> tagIds = relations.stream()
            .map(QuestionTagRelation::getTagId).collect(Collectors.toSet());
    Map<Long, String> names = questionTagService.listByIds(tagIds).stream()
            .collect(Collectors.toMap(QuestionTag::getId, QuestionTag::getName));

    return relations.stream()
            .filter(relation -> names.containsKey(relation.getTagId()))   // 内存版 INNER JOIN
            .collect(Collectors.groupingBy(
                    QuestionTagRelation::getQuestionId,
                    Collectors.mapping(relation -> names.get(relation.getTagId()), Collectors.toList())));
}
```

**装载器**（样例，返回 `Map<questionId, QuestionCase>`）：

```java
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
```

**编排 + 装配**：

```java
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

private QuestionInfoVO buildQuestionInfoVO(Question question, List<String> tagNames, QuestionCase sampleCase) {
    QuestionInfoVO questionInfoVO = new QuestionInfoVO();
    BeanUtils.copyProperties(question, questionInfoVO);
    questionInfoVO.setJudgeConfigVO(JudgeConfigVO.fromEntity(question));
    questionInfoVO.setJudgeCaseVO(sampleCase == null ? null : JudgeCaseVO.fromEntity(sampleCase));
    questionInfoVO.setTagNames(tagNames);      // ← 现在是题目的真实标签
    return questionInfoVO;
}
```

SQL 次数变为固定值：

```
标签 id + 标签名    2 次
样例                1 次
count               1 次
分页                1 次
────────────────────────
合计                5 次（与 pageSize 无关）
```

### 4.4 数据结构与数据库关系的对应

`Collectors.groupingBy(外键, ...)` 得到的 `Map`，本质是 SQL `GROUP BY` 在内存中的表示：

```sql
select r.questionId, group_concat(t.name)
from question_tag_relation r
join question_tag t on t.id = r.tagId
where r.questionId in (1, 2, 3)
group by r.questionId
```

```
SQL 结果集                       Java Map
questionId=1 | 数组,双指针   ←→  1 → ["数组", "双指针"]
questionId=2 | 哈希          ←→  2 → ["哈希"]
questionId=3 | (无)          ←→  3 不在 Map 中 → getOrDefault 兜底
```

四种关系形态对应四种 Map 形状：

| 关系 | 主表一行对应 | 内存结构 | 项目中的方法 |
|---|---|---|---|
| 1 : 1 | 0 或 1 条 | `Map<Long, 实体>` | `loadSolutions` |
| 1 : N | 0..N 条 | `Map<Long, List<实体>>` | `loadCurrentCases` |
| N : 1 | 0 或 1 条 | `Map<Long, 实体>` | `loadUsers` |
| N : N（中间表） | 0..N 条，需两跳 | `Map<Long, List<字符串>>` | `loadTagNames` |

Map 的 key 必须是**装配时能拿到的值**，即主表主键。若反向装配（按标签列题目），则需要另一个 Map：`Map<tagId, List<Question>>`。

复杂度演进：

| 版本 | SQL 次数 | 内存查找 | 说明 |
|---|---|---|---|
| 逐条查（原实现） | 2N + 2 | — | 装配与 IO 耦合 |
| 查询移出循环 | 2 + 2 | O(N × M) | 不在循环查库，但内层仍要扫描 |
| 转 Map | 5 | O(N + M) | 终态 |

### 4.5 边界处理

| # | 边界 | 处理 |
|---|---|---|
| 1 | `questions` 为空 | 提前 `return List.of()`，否则 `in ()` 语法错误 |
| 2 | 某题无标签 | `getOrDefault(id, List.of())` |
| 3 | 某题无样例 | `sampleCases.get(id)` 返回 null → `judgeCaseVO = null` |
| 4 | 一题多样例（多版本） | 先按 `caseVersion` 过滤，再 `(first, second) -> first` 保留 `caseOrder` 最小者 |
| 5 | `caseVersion` 为 null | 用 `HashMap` 手动 put；`Collectors.toMap` 不接受 null value，会 NPE |
| 6 | 关系表孤儿（tagId 在 tag 表不存在） | `filter(names::containsKey)` 丢弃，避免 null 进入 `tagNames` |
| 7 | 样例缺失 | 不再抛 `SYSTEM_ERROR`（原实现会让接口 500） |

---

## 5. 三者为什么必须一起改

| 只改哪个 | 结果 |
|---|---|
| 只下推标签 | 条件对、分页准，但 total 仍是 0 → 前端翻不动页 |
| 只回填 total | 总数对，但页内数据被切碎 → 总数与内容对不上 |
| 只批量装配 | 打库变少，但查询结果本身错误 → 快而错 |
| 三个一起 | 内容对、页码对、性能对 |

根因是同一个：**过滤发生在分页之后**。标签下推修的是根因，total 是它的直接后果，批量装配是同一段代码的 N+1。

---

## 6. 验证

### 6.1 构建与测试

```
mvn -o -DskipTests compile   →  BUILD SUCCESS
mvn -o test                  →  Tests run: 10, Failures: 1
```

失败的是 `jwtShouldBeSignedValidatedAndRejectedAfterTampering`，与本文改动无关（该断言修改 JWT 末位 base64 字符可能解码出相同字节，签名仍通过，属于既有脆弱断言）。

### 6.2 手工验证

`application-dev.yml` 已开启 mapper 日志：

```yaml
logging:
  level:
    com.blue.blueojbackend.mapper: debug
```

1. 调 `POST /api/question/list/page/published`，body `{"current":1,"pageSize":10}`
2. 数控制台 `==>  Preparing:` 的次数
   - 改造前：约 20 次
   - 改造后：4~5 次
3. 传不存在的标签 `{"tags":["不存在的标签"]}`
   - 改造前：返回全部题目
   - 改造后：空数组 + `totalData = 0`

---

## 7. 遗留事项（本次未处理）

1. **唯一索引缺失**：`question_thumb` / `question_favour` 依赖 `(questionId, userId)` 唯一索引才能实现点赞/收藏的 toggle，仓库无 DDL，需确认：

   ```sql
   alter table question_thumb  add unique key uk_question_user (questionId, userId);
   alter table question_favour add unique key uk_question_user (questionId, userId);
   ```

2. **`QuestionInfoVO` 缺少 `id` 字段**：列表和详情返回对象中没有题目主键，前端无法跳转详情。

3. **`QuestionRequest.status` 不生效**：DTO 上 `@NotNull` 必填，但 `buildNewQuestion` 强制写 `DRAFT`，契约与实现不一致。

4. **错误码重复**：`USER_ACCOUNT_EXISTS(40000)` 与 `PARAMS_ERROR(40000)` 同码；`NOT_FOUND_USER(40400)` 与 `NOT_FOUND_ERROR(40400)` 同码。

5. **分页上限不一致**：`PageRequest.pageSize` 注解限 100，`PageParamConstant.MAX_PAGE_SIZE` 为 1000。
