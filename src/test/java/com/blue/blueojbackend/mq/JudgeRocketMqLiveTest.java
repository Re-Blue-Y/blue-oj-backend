package com.blue.blueojbackend.mq;

import com.blue.blueojbackend.domain.event.SubmitCreatedEvent;
import com.blue.blueojbackend.service.judge.JudgeService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

@EnabledIfEnvironmentVariable(named = "BLUE_OJ_ROCKETMQ_LIVE_TEST", matches = "true")
@SpringBootTest(properties = {
        "rocketmq.enabled=true",
        "rocketmq.consumer-enabled=true",
        "rocketmq.topic=blue-oj-judge-smoke",
        "rocketmq.consumer-group=blue-oj-judge-smoke-consumer",
        "spring.datasource.url=jdbc:h2:mem:judge_mq_live;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"
})
@ActiveProfiles("test")
@Import(JudgeRocketMqLiveTest.LiveJudgeConfiguration.class)
class JudgeRocketMqLiveTest {

    @Autowired
    private ApplicationEventPublisher eventPublisher;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private BlockingQueue<Long> receivedIds;

    @Test
    void sendsCommittedEventThroughProxyAndConsumer() throws InterruptedException {
        jdbcTemplate.execute("create table judge_mq_probe (id bigint primary key)");
        long submitId = ThreadLocalRandom.current().nextLong(1, Long.MAX_VALUE);

        transactionTemplate.executeWithoutResult(status -> {
            jdbcTemplate.update("insert into judge_mq_probe (id) values (?)", submitId);
            eventPublisher.publishEvent(new SubmitCreatedEvent(submitId));
        });

        assertThat(receivedIds.poll(20, TimeUnit.SECONDS)).isEqualTo(submitId);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class LiveJudgeConfiguration {

        @Bean
        BlockingQueue<Long> receivedIds() {
            return new LinkedBlockingQueue<>();
        }

        @Bean
        JudgeService liveJudgeService(BlockingQueue<Long> receivedIds, JdbcTemplate jdbcTemplate) {
            return submitId -> {
                Long committedId = jdbcTemplate.queryForObject("select id from judge_mq_probe where id = ?",
                        Long.class, submitId);
                receivedIds.add(committedId);
            };
        }
    }
}
