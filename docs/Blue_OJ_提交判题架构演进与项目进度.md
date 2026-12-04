# Blue OJ 提交判题架构演进与项目进度

> 文档版本：1.0  
> 记录日期：2026-12-03  
> 文档定位：提交判题模块的架构基线、演进路线、开发顺序与进度记录  
> 当前原则：借鉴模板项目的核心分层，但对异步机制、进程隔离、可靠性和部署方式进行升级

## 1. 文档目的

本文档用于统一 Blue OJ 后续提交判题模块的设计方向，避免在开发过程中出现以下问题：

- 一开始就同时实现消息队列、Docker 沙箱、判题策略和服务拆分，导致复杂度失控；
- 把用户代码直接放在 Spring Boot 业务进程中执行，形成安全风险；
- 业务服务、判题编排和代码执行职责混在一起，后续无法独立扩容；
- RabbitMQ、RocketMQ、线程池等异步方案反复切换，接口和业务代码跟着变化；
- 提交记录、判题状态和题目统计之间缺少一致性与幂等设计；
- 只关注“代码能够运行”，忽略超时、内存、网络、文件、进程数量等隔离要求。

本文档既记录最终目标，也记录从简单版本逐步演进到完整版本的过程。每个阶段都应当可以独立验证，不要求一次完成全部能力。

---

## 2. 模板项目的借鉴与升级

### 2.1 保留的核心思想

模板项目的核心调用链值得保留：

```text
QuestionSubmit
    → JudgeService
    → CodeSandbox
    → JudgeManager / JudgeStrategy
```

主要借鉴点包括：

- 提交接口先创建提交记录，再启动判题；
- 使用 `CodeSandbox` 接口隔离判题逻辑与代码执行逻辑；
- 使用不同沙箱实现支持模拟、远程或第三方执行环境；
- 沙箱负责执行代码，判题策略负责判断 AC、WA、TLE 等业务结果；
- 通过统一请求和响应对象传递代码、输入和执行结果；
- 将判题过程组织为明确的状态流转，而不是一个不可拆分的大方法。

### 2.2 不直接照搬的部分

模板项目的初始版本通常使用当前 JVM 的异步线程：

```java
CompletableFuture.runAsync(() -> judgeService.doJudge(submitId));
```

该方案适合教学或验证流程，但存在以下不足：

- 应用重启后任务可能丢失；
- 业务线程池与判题线程共享进程资源；
- 缺少消息持久化、消费确认、重试和死信处理；
- 判题任务不能自然地跨机器调度；
- 业务服务扩容和判题服务扩容无法独立进行。

Blue OJ 将升级为：

```text
QuestionSubmit
    → RocketMQ
    → Judge Worker
    → Remote CodeSandbox
    → Docker 隔离容器
```

### 2.3 最终升级点

| 关注点 | 模板初始实现 | Blue OJ 目标实现 |
|---|---|---|
| 异步方式 | `CompletableFuture` | RocketMQ |
| 判题运行位置 | 可能仍在业务 JVM | 独立 Judge Worker |
| 沙箱调用 | Example / Remote Sandbox | Remote Docker Sandbox |
| 用户代码执行 | 模拟或本机进程 | 临时受限 Docker 容器 |
| 消息可靠性 | 进程内任务 | 持久化、重试、死信、幂等 |
| 扩容方式 | 业务与判题共同扩容 | Backend、Worker、Sandbox 独立扩容 |
| 部署方式 | 本地或单体部署 | Docker Compose 起步，后续可迁移到容器编排平台 |

---

## 3. 最终目标架构

```mermaid
flowchart LR
    U["用户 / 前端"] --> B["Blue OJ Backend"]

    B --> DB[("MySQL")]
    B --> R[("Redis")]
    B --> P["RocketMQ Producer"]

    P --> MQ["RocketMQ"]
    MQ --> C["Judge Worker Consumer"]

    C --> DB
    C --> J["JudgeService"]
    J --> M["JudgeManager / Strategy"]
    J --> SC["Remote CodeSandbox Client"]

    SC --> SS["Sandbox Service"]
    SS --> DC["临时 Docker 执行容器"]
```

### 3.1 Blue OJ Backend

负责业务接口和业务数据：

- 用户登录和权限；
- 题目管理和公开查询；
- 创建代码提交记录；
- 查询提交记录和判题状态；
- 发送判题消息；
- 展示判题结果。

Backend 不负责：

- 编译 Java、C++ 或 Go；
- 启动用户程序；
- 管理执行容器；
- 读取用户程序的标准输出；
- 判断进程是否超时或内存超限。

### 3.2 Judge Worker

负责判题任务编排：

- 消费 RocketMQ 判题消息；
- 使用条件更新抢占判题任务；
- 查询提交代码、题目配置和指定版本测试用例；
- 调用远程代码沙箱；
- 比较实际输出与预期输出；
- 汇总时间、内存、通过用例数；
- 更新提交状态和题目通过次数；
- 处理重复消息、重试和判题任务恢复。

Judge Worker 不直接运行用户代码。

### 3.3 Sandbox Service

负责不可信代码的隔离执行：

- 校验执行请求；
- 创建临时工作目录；
- 选择对应语言运行镜像；
- 创建受限 Docker 容器；
- 编译用户代码；
- 逐个执行测试输入；
- 收集标准输出、错误输出、退出码、时间和内存；
- 强制终止超时程序；
- 清理容器和临时文件。

Sandbox Service 不理解用户、题目、提交记录和数据库表。

### 3.4 Docker 的两个角色

Docker 在系统中有两个不同用途：

1. **应用部署**：运行 Backend、Judge Worker、Sandbox、MySQL、Redis 和 RocketMQ。
2. **代码隔离**：Sandbox 为每次判题创建临时受限容器，执行完成后销毁。

两者不能混为一谈：Docker 部署解决环境一致性，Docker 沙箱解决不可信代码隔离。

---

## 4. 核心领域流程

### 4.1 提交与判题完整时序

```mermaid
sequenceDiagram
    actor U as 用户
    participant B as Backend
    participant DB as MySQL
    participant MQ as RocketMQ
    participant W as Judge Worker
    participant S as Sandbox Service
    participant D as Docker Container

    U->>B: 提交 questionId、language、code
    B->>DB: 创建 WAITING 提交记录
    B->>DB: 题目 submitNum 原子加一
    B->>DB: 提交事务
    B->>MQ: 发送只包含必要信息的判题消息
    B-->>U: 返回 submitId

    MQ->>W: 投递判题消息
    W->>DB: 条件更新 WAITING → JUDGING

    alt 未取得判题权
        W-->>MQ: 幂等结束
    else 取得判题权
        W->>DB: 查询提交、配置和指定版本用例
        W->>S: 发送执行请求
        S->>D: 创建受限执行容器
        D->>D: 编译并运行用户代码
        D-->>S: 返回执行信息
        S->>D: 销毁临时容器
        S-->>W: 返回沙箱响应
        W->>W: 比较输出并汇总结果
        W->>DB: JUDGING → COMPLETED / FAILED
        W-->>MQ: 消费成功
    end

    U->>B: 查询 submitId
    B->>DB: 查询判题状态
    DB-->>B: 返回判题结果
    B-->>U: 返回状态、结果、时间和内存
```

### 4.2 提交状态机

```mermaid
stateDiagram-v2
    [*] --> WAITING: 创建提交记录
    WAITING --> JUDGING: Worker 抢占成功
    JUDGING --> COMPLETED: 判题流程正常完成
    JUDGING --> FAILED: 判题基础设施异常且不可立即恢复
    FAILED --> WAITING: 满足重试条件并重新入队
    COMPLETED --> [*]
```

状态与结果必须分开理解：

| status | result 示例 | 含义 |
|---|---|---|
| `WAITING` | `null` | 等待判题 |
| `JUDGING` | `null` | 已被 Worker 抢占并正在判题 |
| `COMPLETED` | `ACCEPTED` | 判题正常完成，答案正确 |
| `COMPLETED` | `WRONG_ANSWER` | 判题正常完成，答案错误 |
| `COMPLETED` | `TIME_LIMIT_EXCEEDED` | 判题正常完成，代码超时 |
| `COMPLETED` | `COMPILE_ERROR` | 判题正常完成，编译失败 |
| `FAILED` | `SYSTEM_ERROR` | 沙箱、数据或判题基础设施异常 |

用户答案错误不属于系统失败。

### 4.3 测试用例版本

提交记录必须保存提交时的 `caseVersion`：

```text
用户提交时题目用例版本为 3
管理员随后把题目用例更新为 4
Worker 仍然使用版本 3 对该历史提交进行判题
```

判题用例查询条件：

```sql
SELECT *
FROM question_case
WHERE question_id = #{questionId}
  AND version = #{caseVersion}
ORDER BY sort_order;
```

这样能够保证历史提交可追溯，避免题目修改导致旧提交被新用例重新解释。

---

## 5. 关键接口契约

### 5.1 外部提交接口

保持 OpenAPI 的稳定契约：

```text
POST /question/question_submit/do
```

请求：

```json
{
  "questionId": 1,
  "language": "java",
  "code": "public class Main { ... }"
}
```

响应只返回提交 ID：

```json
{
  "code": 0,
  "data": 10001,
  "message": "ok"
}
```

无论内部是同步模拟判题还是 RocketMQ 异步判题，该外部契约都不需要改变。

### 5.2 RocketMQ 消息契约

消息中不传输完整代码和测试用例，只传递任务定位信息：

```java
public record JudgeMessage(
        Long submitId,
        String eventId,
        Integer eventVersion,
        LocalDateTime occurredAt,
        String traceId
) {
}
```

建议的消息规划：

```text
Topic: blue-oj-judge
Tag: submit
Message Key: submitId
```

设计原因：

- 减少消息体积；
- 避免源代码散落在消息系统中；
- Worker 始终以数据库中的提交记录为事实来源；
- `eventId` 用于追踪和辅助幂等；
- `eventVersion` 为未来消息结构升级预留空间。

### 5.3 沙箱执行契约

```java
public interface CodeSandbox {

    ExecuteCodeResponse executeCode(ExecuteCodeRequest request);
}
```

请求模型建议包含：

```java
public record ExecuteCodeRequest(
        String requestId,
        String language,
        String code,
        List<String> inputs,
        Integer timeLimitMs,
        Integer memoryLimitKb,
        Integer outputLimitKb
) {
}
```

沙箱响应表达执行事实，不直接表达题目业务结论：

```java
public record ExecuteCodeResponse(
        boolean compileSuccess,
        String compileMessage,
        List<ExecutionResult> executions,
        String sandboxMessage
) {
}
```

```java
public record ExecutionResult(
        String stdout,
        String stderr,
        Integer exitCode,
        Integer timeUsedMs,
        Integer memoryUsedKb,
        boolean timedOut,
        boolean memoryExceeded,
        boolean outputExceeded
) {
}
```

沙箱只返回“实际发生了什么”，AC、WA 等结果由 Judge Worker 判断。

---

## 6. 幂等、一致性与恢复设计

### 6.1 提交事务

同一个数据库事务中完成：

1. 创建 `WAITING` 提交记录；
2. `question.submit_num` 原子加一；
3. 提交事务。

判题和远程调用不能放入这个事务，避免长事务占用数据库连接。

### 6.2 消息发送时机

不能在数据库事务尚未提交时让 Worker 开始消费。演进过程如下：

1. 初期：事务提交后发送 RocketMQ 消息；
2. 完善：发送失败时记录并补偿；
3. 稳定版本：使用本地消息表或可靠事件机制，保证提交记录与判题事件最终一致。

### 6.3 消费幂等

Worker 通过条件更新取得判题权：

```sql
UPDATE question_submit
SET status = JUDGING,
    started_time = NOW()
WHERE id = #{submitId}
  AND status = WAITING;
```

只有 `affectedRows = 1` 的消费者可以继续判题。重复消息或重复消费者会因状态不匹配而停止。

### 6.4 完成结果幂等

结果更新同样需要状态条件：

```sql
UPDATE question_submit
SET status = COMPLETED,
    result = #{result},
    finished_time = NOW()
WHERE id = #{submitId}
  AND status = JUDGING;
```

只有成功完成该状态转换的处理者，才允许在 AC 时增加 `question.accepted_num`。

### 6.5 卡死任务恢复

可能出现 Worker 把任务改成 `JUDGING` 后进程崩溃。恢复任务需要定时检查：

```text
status = JUDGING
startedTime 早于允许的最大判题时间
retryCount 小于最大重试次数
```

满足条件时可以：

- 增加 `retryCount`；
- 将状态恢复为 `WAITING`；
- 重新发送判题消息。

超过最大重试次数后标记为 `FAILED + SYSTEM_ERROR`，并保留内部错误原因用于排查。

---

## 7. Docker 沙箱安全基线

用户代码属于不可信输入，不能依赖普通进程约束。临时执行容器至少需要：

- 禁用网络；
- 限制 CPU；
- 限制内存和交换空间；
- 限制进程数量；
- 使用非 root 用户；
- 删除不必要的 Linux Capabilities；
- 使用只读根文件系统；
- 只挂载必要的临时工作目录；
- 限制标准输出和错误输出大小；
- 设置编译超时和运行超时；
- 无论成功或失败都清理容器和临时文件；
- 不向执行容器注入数据库、Redis、RocketMQ 等业务密钥。

逻辑生命周期：

```mermaid
stateDiagram-v2
    [*] --> Validate
    Validate --> PrepareWorkspace
    PrepareWorkspace --> CreateContainer
    CreateContainer --> Compile
    Compile --> CompileError: 编译失败
    Compile --> RunCases: 编译成功
    RunCases --> CollectResult: 正常完成
    RunCases --> Terminate: 超时、超内存或输出超限
    CompileError --> Cleanup
    CollectResult --> Cleanup
    Terminate --> Cleanup
    Cleanup --> [*]
```

第一期只支持 Java，完整验证后再增加 C++ 和 Go。语言扩展通过运行镜像和编译命令适配实现，不在 Judge Worker 中堆积大量语言判断。

生产环境中需要进一步评估 Rootless Docker、Seccomp、AppArmor、gVisor 等隔离能力。直接把宿主机 Docker Socket 暴露给普通业务容器具有较高权限风险，不应作为最终生产方案。

---

## 8. 演进路线

### 阶段 0：当前基础模块

目标：完成用户、题目和鉴权基础能力，为提交判题提供可靠数据基础。

当前状态：基本完成，仍需在提交模块开发前冻结接口契约。

### 阶段 1：提交记录最小闭环

实现内容：

- `POST /question/question_submit/do`；
- 校验登录用户、题目状态、语言和代码长度；
- 创建 `WAITING` 提交记录；
- 固化 `caseVersion`；
- 原子增加题目提交次数；
- 返回 `submitId`；
- 实现提交记录分页和详情权限控制。

验收标准：

- 未发布题目不能提交；
- 非法语言不能提交；
- 提交记录和题目提交数保持事务一致；
- 本人和管理员可以查看代码，其他用户不能查看源代码；
- 不泄露隐藏测试用例和预期输出。

### 阶段 2：同步模拟判题

实现内容：

- `JudgeService`；
- `WAITING → JUDGING → COMPLETED / FAILED` 状态机；
- 模拟 AC、WA、TLE、CE 和系统失败；
- 查询提交时的测试用例版本；
- AC 时原子增加题目通过次数；
- 使用条件更新验证幂等。

验收标准：

- 同一个提交只能被一个执行线程抢占；
- 用户答案错误记录为 `COMPLETED`，系统异常记录为 `FAILED`；
- 重复执行不会重复增加通过次数。

### 阶段 3：CodeSandbox 抽象

实现内容：

- `CodeSandbox` 接口；
- `ExecuteCodeRequest`、`ExecuteCodeResponse` 和 `ExecutionResult`；
- `MockCodeSandbox`；
- `JudgeManager` 和语言/题型判题策略；
- 输出比较规则。

验收标准：

- `JudgeService` 不依赖具体沙箱实现；
- 替换 Mock 和 Remote 实现时不修改核心判题流程；
- 沙箱返回执行事实，判题策略负责业务结论。

### 阶段 4：独立 Docker Sandbox

实现内容：

- 独立 Sandbox Service；
- Java 编译和运行；
- 临时容器生命周期管理；
- CPU、内存、网络、进程、时间和输出限制；
- HTTP 内部鉴权；
- `RemoteCodeSandbox` 客户端。

验收标准：

- 用户代码不在 Backend 和 Judge Worker 进程中执行；
- 死循环、内存膨胀和大量输出都能被终止；
- 用户代码不能访问业务网络；
- 每次执行后不存在残留容器和临时目录。

### 阶段 5：RocketMQ 异步判题

实现内容：

- 移除 RabbitMQ 依赖和配置；
- 接入 RocketMQ Starter；
- 判题 Topic、Tag 和消息模型；
- Producer 和 Consumer；
- 消费重试、死信和日志追踪；
- 提交事务完成后发布消息。

验收标准：

- 提交接口无需等待判题完成即可返回；
- 重复消息不会导致重复判题或重复统计；
- 临时消费失败能够重试；
- 不可恢复错误能够进入死信或人工处理流程。

### 阶段 6：拆分独立 Judge Worker

实现内容：

- 将 RocketMQ Consumer、JudgeService 和 JudgeManager 移至独立应用；
- 提取共享契约模块；
- Backend 只保留提交业务与 Producer；
- Worker 支持独立副本数量和并发配置。

验收标准：

- 停止 Worker 不影响题目查询和用户接口；
- 增加 Worker 实例可以提升判题吞吐量；
- Backend 与 Worker 可以独立发布和回滚。

### 阶段 7：可靠性、监控与工程化

实现内容：

- 本地消息表或可靠事件；
- 卡死任务扫描和恢复；
- 判题耗时、成功率、队列堆积、沙箱失败率监控；
- traceId 跨服务传递；
- Docker Compose 一键启动开发环境；
- 健康检查、日志和资源配额；
- 压力测试和故障演练。

验收标准：

- 能够发现并恢复长时间停留在 `WAITING` 或 `JUDGING` 的任务；
- 能够定位一次提交经过 Producer、MQ、Worker 和 Sandbox 的完整链路；
- 单个沙箱或 Worker 故障不会拖垮 Backend。

---

## 9. 推荐代码组织

### 9.1 当前单体阶段

在真正拆服务前，先通过包边界保持职责清晰：

```text
com.blue.blueojbackend
├── controller
│   └── QuestionSubmitController
├── application
│   └── QuestionSubmitApplicationService
├── service
│   ├── QuestionSubmitService
│   └── JudgeService
├── judge
│   ├── manager
│   ├── strategy
│   └── model
├── sandbox
│   ├── CodeSandbox
│   ├── MockCodeSandbox
│   └── RemoteCodeSandbox
├── mq
│   ├── producer
│   ├── consumer
│   └── message
└── domain
    ├── dto
    ├── entity
    └── vo
```

### 9.2 拆分后的目标结构

```text
blue-oj-backend
├── 用户、题目和提交接口
└── RocketMQ Producer

blue-oj-judge-worker
├── RocketMQ Consumer
├── JudgeService
├── JudgeManager
└── JudgeStrategy

blue-oj-sandbox
├── 沙箱 HTTP 接口
├── Docker 容器管理
├── 编译器适配
└── 执行结果采集

blue-oj-contract
├── JudgeMessage
├── ExecuteCodeRequest
├── ExecuteCodeResponse
└── ExecutionResult
```

初期允许 Backend 与 Worker 共享 MySQL，以降低开发复杂度。等服务边界稳定后，再评估是否通过内部接口或事件进一步隔离数据访问。

---

## 10. Docker 部署规划

开发和初期部署的 Docker Compose 计划包含：

```text
blue-oj-backend
blue-oj-judge-worker
blue-oj-sandbox
mysql
redis
rocketmq-nameserver
rocketmq-broker
```

服务关系：

```mermaid
flowchart TB
    B["Backend"] --> DB[("MySQL")]
    B --> R[("Redis")]
    B --> MQ["RocketMQ Broker"]
    MQ --> W["Judge Worker"]
    W --> DB
    W --> S["Sandbox Service"]
    S --> E["临时执行容器"]
```

Docker Compose 主要用于本地开发、联调和初期部署。判题执行容器的生命周期由 Sandbox Service 单独管理，不作为长期常驻 Compose 服务。

---

## 11. 测试规划

### 11.1 单元测试

- 提交参数与题目状态校验；
- 状态转换规则；
- 输出比较规则；
- AC、WA、TLE、MLE、CE、RE 分类；
- 重复消费幂等；
- 题目提交数和通过数更新。

### 11.2 集成测试

- MySQL 提交事务；
- RocketMQ 生产与消费；
- Worker 与 Sandbox HTTP 调用；
- Docker 容器资源限制；
- Worker 崩溃后的任务恢复。

### 11.3 安全测试

- 无限循环；
- 大量内存申请；
- Fork Bomb；
- 大量标准输出；
- 文件系统探测；
- 网络访问；
- 超长代码与恶意编译参数；
- 容器残留和临时目录泄漏。

---

## 12. 当前项目进度

记录时间：2026-12-03。

### 12.1 已完成

- 用户注册、登录、注销、个人信息和管理员用户管理基础能力；
- JWT 登录态解析和黑名单相关基础能力；
- `@RequiredUserLogin`、`@RequiredAdmin` AOP 鉴权；
- 题目、题目用例、标签、提交、题解、点赞、收藏等基础表和实体设计；
- 题目相关 DTO、VO 和枚举；
- 管理员新增、更新、删除、详情、发布/下线和分页查询题目；
- 已发布题目分页和公开详情查询；
- 题目点赞与收藏接口；
- Redis 基础依赖和环境配置；
- `question_submit` 实体、Mapper、DTO、VO、状态枚举和判题结果枚举；
- 项目当前可以通过 `mvn -DskipTests compile` 编译。

### 12.2 已具备但尚未进入业务实现

- `QuestionSubmitService` 和 `QuestionSubmitServiceImpl` 已存在，但暂无提交业务方法；
- `QuestionSubmitMapper` 已存在；
- `QuestionSubmitRequest` 和 `QuestionSubmitPageRequest` 已存在；
- `QuestionSubmitVO`、`QuestionSubmitDetailVO` 和 `JudgeInfoVO` 已存在；
- OpenAPI 已定义提交代码和提交记录分页接口；
- `question_submit` 已具备状态、结果、用例版本、重试次数、时间和内存等字段。

### 12.3 尚未完成

- `QuestionSubmitController`；
- 创建提交记录业务；
- 提交记录分页与详情权限；
- `JudgeService` 和判题状态机；
- `JudgeManager` 与 `JudgeStrategy`；
- `CodeSandbox` 接口及实现；
- 独立 Sandbox Service；
- Docker 用户代码执行；
- RocketMQ Producer、Consumer、Topic 和消息模型；
- 独立 Judge Worker；
- 提交判题模块自动化测试；
- Dockerfile 和 Docker Compose 部署编排；
- 判题任务重试、死信、恢复和监控。

### 12.4 待替换的基础设施

当前项目仍然存在 RabbitMQ 依赖和配置，但尚未编写实际交换机、队列、生产者和消费者。

已经确认的架构决策：

```text
RabbitMQ → RocketMQ
```

替换工作应在实现异步判题前完成，不需要为了保持兼容而同时维护两套 MQ。

### 12.5 需要收口的接口问题

当前 `QuestionController` 实际路径与 `docs/blue-oj-openapi.json` 中部分旧题目接口路径存在差异。提交模块开发前需要确定以哪套契约为准，然后同步代码或 OpenAPI 文档，避免前端联调期间重复调整。

---

## 13. 下一步开发计划

下一项实际任务不是直接写 Docker 沙箱，而是完成阶段 1：提交记录最小闭环。

推荐顺序：

1. 冻结提交接口与状态枚举；
2. 完成 `QuestionSubmitController`；
3. 完成创建 `WAITING` 提交记录；
4. 保存提交时的 `caseVersion`；
5. 原子增加 `question.submit_num`；
6. 完成提交记录分页和代码可见性控制；
7. 为上述流程补充单元测试和数据库集成测试；
8. 再进入同步模拟判题阶段。

在阶段 1 和阶段 2 完成前，RocketMQ、远程沙箱和 Docker 不应进入核心业务路径。这样可以先证明数据模型、状态机和权限规则正确，再逐步替换任务调用方式和执行环境。

---

## 14. 已确认的架构决策

1. 借鉴模板项目，但不机械复制模板代码。
2. 对外提交接口返回 `submitId`，不直接等待并返回最终判题结果。
3. 使用 RocketMQ，不继续使用 RabbitMQ。
4. 用户代码不得在 Backend 进程中执行。
5. Judge Worker 负责判题编排，Sandbox 负责代码执行。
6. Sandbox 通过 Docker 隔离不可信代码。
7. 沙箱返回执行事实，Judge Worker 判断 AC、WA、TLE 等结果。
8. 使用 `caseVersion` 保证历史提交可追溯。
9. 使用状态条件更新实现消费和结果更新幂等。
10. 初期可以共享数据库，服务边界稳定后再进一步隔离。
11. 第一阶段只支持 Java，完整跑通后再增加 C++ 和 Go。
12. Docker Compose 用于开发和初期部署，临时判题容器由 Sandbox 动态管理。

---

## 15. 进度更新规则

每完成一个阶段，应在本文档中更新：

- 完成日期；
- 已完成接口和类；
- 数据库结构变化；
- 已通过的测试；
- 当前已知问题；
- 下一阶段入口条件。

任何架构调整，例如消息模型、状态机、服务边界或沙箱安全策略变化，也应同步更新“已确认的架构决策”，确保本文档始终代表项目当前真实状态。
