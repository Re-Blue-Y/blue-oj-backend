# Blue OJ RocketMQ 异步判题集成

## 文件与职责

| 文件 | 职责 |
| --- | --- |
| `pom.xml`、`application.yml` | 使用官方 RocketMQ Java SDK 5.2.2，配置 Proxy 地址、TLS、Topic、Tag、消费组和启用开关 |
| `application-dev.yml`、`application-prod.yml` | 清理迁移前的 RabbitMQ 连接配置 |
| `config/RocketMQConfig.java` | 注册 SDK 工厂、连接配置和 Producer，Spring 关闭时释放 Producer |
| `service/impl/QuestionSubmitServiceImpl.java` | 在提交记录与题目计数都写入后，发布应用内事件 |
| `domain/event/SubmitCreatedEvent.java` | 携带已创建的提交 ID |
| `transactionlistener/JudgeEventListener.java` | 在提交事务成功后调用发布器 |
| `mq/JudgeMessagePublisher.java` | 按次构建消息，调用 Producer，记录发出或失败的结果 |
| `config/JudgeConsumerConfig.java` | 注册 PushConsumer，过滤 Tag，解析提交 ID 并调用判题入口，Spring 关闭时释放客户端 |
| `service/judge/JudgeService.java` | 定义判题入口，具体实现由后续判题模块提供 |
| `compose.rocketmq.yml`、`deploy/rocketmq/broker.conf` | 本地启动 NameServer、Broker 和随 Broker 启动的 Proxy |
| `JudgeMessagingTransactionTest`、`JudgeConsumerConfigTest`、`JudgeRocketMqLiveTest`、`sql/judge-messaging-test.sql` | 测试提交事务、消费结果和本地真实消息收发 |
| `BlueOjBackendApplicationTests.java` | 移除旧 MQ 配置断言，并让 JWT 签名篡改测试必定改变实际字节 |

Producer 和 PushConsumer 都持有连接与后台线程，由 Spring 创建并复用，在应用关闭时调用 `close()`。项目的 Spring Boot 版本为 4.2.0，编译目标为 Java 17。RocketMQ SDK 通过普通 Spring Bean 接入，无需 RocketMQ Spring Starter。[Apache Java SDK](https://github.com/apache/rocketmq-clients/tree/java-5.2.2/java)

## 提交与消费流程

```mermaid
sequenceDiagram
    actor U as 用户
    participant S as QuestionSubmitServiceImpl
    participant D as 数据库
    participant E as JudgeEventListener
    participant P as JudgeMessagePublisher
    participant M as RocketMQ Proxy / Broker
    participant C as PushConsumer
    participant J as JudgeService

    U->>S: 提交代码
    S->>D: 保存 WAITING / PENDING，提交次数加一
    S->>E: 发布 SubmitCreatedEvent，登记事务回调
    alt 数据库事务提交成功
        D-->>S: 提交完成
        E->>P: publish(submitId)
        P->>M: Producer.send(message)
        S-->>U: 返回 submitId
        opt Broker 接收成功且已启用消费者
            M->>C: 投递匹配 Tag 的消息
            C->>J: judge(submitId)
            alt 判题入口正常返回
                J-->>C: 处理完成
                C-->>M: SUCCESS
            else 解析失败或业务抛出异常
                C-->>M: FAILURE，按消费组策略重试
            end
        end
    else 数据库事务回滚
        D-->>S: 写入回滚
        S-->>U: 返回原有提交错误
    end
```

提交时仍初始化 `WAITING / PENDING`，并保存原有用例版本。`AFTER_COMMIT` 保证消费者读到提交 ID 时，提交记录已对其他数据库连接可见。判题入口本期只提供接口，消息模块不改变提交状态。同步 `Producer.send` 等待这次发送的结果，因此提交接口耗时会受发送影响，消费和判题在另一条执行链路上运行。[Spring 事务事件](https://docs.spring.io/spring-framework/reference/data-access/transaction/event.html)

Topic 将消息路由到 `blue-oj-judge`，Tag `SUBMIT` 用于订阅过滤，Key `submit-{submitId}` 用于查询和排查消息。Body 是提交 ID 的 UTF-8 十进制文本，应用根据 ID 读取源码与用例版本。Key 本身不提供去重。[RocketMQ 普通消息](https://rocketmq.apache.org/docs/featureBehavior/01normalmessage/)

## 本地部署与验证

在项目根目录运行以下命令。看到 `clusterList` 中出现 `blue-oj-broker` 后，再创建 Topic 和消费组。Compose 使用 RocketMQ 5.3.2，在 Broker 进程内启用 Proxy，只向本机发布 gRPC 端口 `127.0.0.1:8081`。[Apache Docker 部署](https://rocketmq.apache.org/docs/quickStart/02quickstartWithDocker/)

```powershell
docker compose -f compose.rocketmq.yml up -d
docker compose -f compose.rocketmq.yml exec broker sh mqadmin clusterList -n nameserver:9876
docker compose -f compose.rocketmq.yml exec broker sh mqadmin updateTopic -n nameserver:9876 -c DefaultCluster -t blue-oj-judge -a +message.type=NORMAL
docker compose -f compose.rocketmq.yml exec broker sh mqadmin updateSubGroup -n nameserver:9876 -c DefaultCluster -g blue-oj-judge-consumer
```

`ROCKETMQ_ENABLED=true` 启用生产者和事务监听器。`ROCKETMQ_CONSUMER_ENABLED=true` 同时要求提供 `JudgeService` Bean，缺少实现会让应用启动失败。两个开关默认关闭。在真实判题实现就绪前，可以只启用生产者，或使用下方独立 Topic 和消费组的测试。连接地址、TLS、Topic、Tag、消费组可分别用 `ROCKETMQ_ENDPOINTS`、`ROCKETMQ_TLS_ENABLED`、`ROCKETMQ_TOPIC`、`ROCKETMQ_TAG`、`ROCKETMQ_CONSUMER_GROUP` 覆盖，也可通过 Spring profile 的 YAML 覆盖。这里的回环地址对应宿主机运行的应用。

```powershell
mvn -B -ntp clean verify
docker compose -f compose.rocketmq.yml exec broker sh mqadmin updateTopic -n nameserver:9876 -c DefaultCluster -t blue-oj-judge-smoke -a +message.type=NORMAL
docker compose -f compose.rocketmq.yml exec broker sh mqadmin updateSubGroup -n nameserver:9876 -c DefaultCluster -g blue-oj-judge-smoke-consumer
$env:BLUE_OJ_ROCKETMQ_LIVE_TEST = 'true'
mvn -B -ntp -Dtest=JudgeRocketMqLiveTest test
Remove-Item Env:BLUE_OJ_ROCKETMQ_LIVE_TEST
```

常规测试使用 H2 和模拟 Producer，覆盖提交前不发送、提交后发送、事务回滚不发送、发送异常时保留 `WAITING / PENDING`，以及消费成功、非法消息和业务异常。真实消息测试经本地 Proxy 发送，并在消费线程中从数据库读取已提交数据。它的 `JudgeService` 只在测试中注册，校验收到的提交 ID，不写入判题结果。

在 Java 17 下，Maven 编译打包和 16 项常规测试通过。使用上述 Compose 启动 RocketMQ 5.3.2 并初始化 Topic 和消费组后，真实 Proxy 收发测试也通过。

## 后续演进

- 数据库已经提交时，应用退出或发送失败会使提交记录留在 `WAITING / PENDING`。后续可在同一数据库事务写入 Outbox，由发布器补发并记录发送状态。
- `FAILURE` 会触发 RocketMQ 重试。生产判题服务需要按照提交 ID 实现幂等处理，并为超过重试次数的消息建立排查和恢复流程。[RocketMQ 消费重试](https://rocketmq.apache.org/docs/featureBehavior/10consumerretrypolicy/)
