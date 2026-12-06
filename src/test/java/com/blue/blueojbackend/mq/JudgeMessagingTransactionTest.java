package com.blue.blueojbackend.mq;

import com.blue.blueojbackend.auth.LoginUser;
import com.blue.blueojbackend.auth.UserContext;
import com.blue.blueojbackend.common.enums.JudgeResult;
import com.blue.blueojbackend.common.enums.QuestionStatus;
import com.blue.blueojbackend.common.enums.QuestionSubmitStatus;
import com.blue.blueojbackend.domain.dto.QuestionSubmitRequest;
import com.blue.blueojbackend.service.QuestionSubmitService;
import org.apache.rocketmq.client.apis.message.Message;
import org.apache.rocketmq.client.apis.producer.Producer;
import org.apache.rocketmq.client.apis.producer.SendReceipt;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {
        "rocketmq.enabled=true",
        "rocketmq.consumer-enabled=false",
        "spring.datasource.url=jdbc:h2:mem:judge_messaging;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.sql.init.schema-locations=classpath:sql/judge-messaging-test.sql"
})
@ActiveProfiles("test")
class JudgeMessagingTransactionTest {

    @MockitoBean
    private Producer producer;

    @Autowired
    private QuestionSubmitService submitService;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void prepareQuestion() {
        jdbcTemplate.update("delete from question_submit");
        jdbcTemplate.update("delete from question");
        jdbcTemplate.update("insert into question (id, status, caseVersion) values (?, ?, ?)",
                1L, QuestionStatus.PUBLISHED.getCode(), 3);
        UserContext.set(new LoginUser(2L, "user", "test-token", 0L, Instant.now().plusSeconds(60)));
    }

    @AfterEach
    void clearUser() {
        UserContext.remove();
    }

    @Test
    void sendsSubmissionOnlyAfterCommit() throws Exception {
        when(producer.send(any(Message.class))).thenReturn(mock(SendReceipt.class));

        Long submitId = transactionTemplate.execute(status -> {
            Long id = submitService.submitQuestion(request());
            verifyNoInteractions(producer);
            return id;
        });

        ArgumentCaptor<Message> captor = ArgumentCaptor.forClass(Message.class);
        verify(producer).send(captor.capture());
        Message message = captor.getValue();
        assertThat(message.getTopic()).isEqualTo("blue-oj-judge");
        assertThat(message.getTag()).contains("SUBMIT");
        assertThat(message.getKeys()).containsExactly("submit-" + submitId);
        assertThat(StandardCharsets.UTF_8.decode(message.getBody()).toString()).isEqualTo(submitId.toString());
        assertWaitingSubmission(submitId);
    }

    @Test
    void doesNotSendOnRollback() {
        transactionTemplate.executeWithoutResult(status -> {
            submitService.submitQuestion(request());
            status.setRollbackOnly();
        });

        verifyNoInteractions(producer);
        assertThat(jdbcTemplate.queryForObject("select count(*) from question_submit", Integer.class)).isZero();
        assertThat(jdbcTemplate.queryForObject("select submitNum from question where id = 1", Long.class)).isZero();
    }

    @Test
    void leavesCommittedSubmissionWaitingWhenSendFails() throws Exception {
        when(producer.send(any(Message.class))).thenThrow(new IllegalStateException("producer unavailable"));

        Long submitId = submitService.submitQuestion(request());

        verify(producer).send(any(Message.class));
        assertWaitingSubmission(submitId);
    }

    private void assertWaitingSubmission(Long submitId) {
        String sql = "select count(*) from question_submit where id = ? and status = ? and result = ? and caseVersion = 3";
        assertThat(jdbcTemplate.queryForObject(sql, Integer.class,
                submitId, QuestionSubmitStatus.WAITING.getCode(), JudgeResult.PENDING.getValue())).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("select submitNum from question where id = 1", Long.class)).isEqualTo(1L);
    }

    private QuestionSubmitRequest request() {
        QuestionSubmitRequest request = new QuestionSubmitRequest();
        request.setQuestionId(1L);
        request.setLanguage("java");
        request.setCode("class Main {}");
        return request;
    }
}
