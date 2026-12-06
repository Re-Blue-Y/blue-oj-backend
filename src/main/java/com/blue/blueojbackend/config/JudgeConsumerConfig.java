package com.blue.blueojbackend.config;

import com.blue.blueojbackend.service.judge.JudgeService;
import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.apis.ClientConfiguration;
import org.apache.rocketmq.client.apis.ClientException;
import org.apache.rocketmq.client.apis.ClientServiceProvider;
import org.apache.rocketmq.client.apis.consumer.ConsumeResult;
import org.apache.rocketmq.client.apis.consumer.FilterExpression;
import org.apache.rocketmq.client.apis.consumer.FilterExpressionType;
import org.apache.rocketmq.client.apis.consumer.PushConsumer;
import org.apache.rocketmq.client.apis.message.MessageView;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.charset.StandardCharsets;
import java.util.Map;

@Slf4j
@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "rocketmq", name = {"enabled", "consumer-enabled"}, havingValue = "true")
public class JudgeConsumerConfig {

    @Bean(destroyMethod = "close")
    public PushConsumer judgePushConsumer(
            ClientServiceProvider clientServiceProvider,
            ClientConfiguration clientConfiguration,
            JudgeService judgeService,
            @Value("${rocketmq.consumer-group}") String consumerGroup,
            @Value("${rocketmq.topic}") String topic,
            @Value("${rocketmq.tag}") String tag) throws ClientException {
        return clientServiceProvider.newPushConsumerBuilder()
                .setClientConfiguration(clientConfiguration)
                .setConsumerGroup(consumerGroup)
                .setSubscriptionExpressions(Map.of(topic, new FilterExpression(tag, FilterExpressionType.TAG)))
                .setMessageListener(message -> consume(message, judgeService))
                .build();
    }

    ConsumeResult consume(MessageView message, JudgeService judgeService) {
        Long submitId = null;
        try {
            String body = StandardCharsets.UTF_8.decode(message.getBody().asReadOnlyBuffer()).toString();
            submitId = Long.valueOf(body);
            if (submitId <= 0) {
                throw new IllegalArgumentException("提交 ID 必须大于零");
            }
            judgeService.judge(submitId);
            return ConsumeResult.SUCCESS;
        } catch (Exception e) {
            log.error("判题消息消费失败，submitId={}，messageId={}", submitId, message.getMessageId(), e);
            return ConsumeResult.FAILURE;
        }
    }
}
