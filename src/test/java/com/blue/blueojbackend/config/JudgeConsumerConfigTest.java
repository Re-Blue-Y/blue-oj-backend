package com.blue.blueojbackend.config;

import com.blue.blueojbackend.service.judge.JudgeService;
import org.apache.rocketmq.client.apis.consumer.ConsumeResult;
import org.apache.rocketmq.client.apis.message.MessageView;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class JudgeConsumerConfigTest {

    private final JudgeConsumerConfig config = new JudgeConsumerConfig();
    private final JudgeService judgeService = mock(JudgeService.class);

    @Test
    void passesDecodedIdToJudgeAndConfirmsSuccess() {
        assertThat(config.consume(message("9007199254740993"), judgeService)).isEqualTo(ConsumeResult.SUCCESS);
        verify(judgeService).judge(9007199254740993L);
    }

    @Test
    void returnsFailureWhenJudgeThrows() {
        doThrow(new IllegalStateException("judge unavailable")).when(judgeService).judge(42L);

        assertThat(config.consume(message("42"), judgeService)).isEqualTo(ConsumeResult.FAILURE);
        verify(judgeService).judge(42L);
    }

    @Test
    void rejectsInvalidIdWithoutCallingJudge() {
        assertThat(config.consume(message("invalid"), judgeService)).isEqualTo(ConsumeResult.FAILURE);
        assertThat(config.consume(message("0"), judgeService)).isEqualTo(ConsumeResult.FAILURE);
        verifyNoInteractions(judgeService);
    }

    private MessageView message(String body) {
        MessageView message = mock(MessageView.class);
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ByteBuffer buffer = ByteBuffer.allocateDirect(bytes.length);
        buffer.put(bytes).flip();
        when(message.getBody()).thenReturn(buffer.asReadOnlyBuffer());
        return message;
    }
}
