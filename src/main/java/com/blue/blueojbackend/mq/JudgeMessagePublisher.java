package com.blue.blueojbackend.mq;

import lombok.extern.slf4j.Slf4j;
import org.apache.rocketmq.client.apis.ClientException;
import org.apache.rocketmq.client.apis.ClientServiceProvider;
import org.apache.rocketmq.client.apis.message.Message;
import org.apache.rocketmq.client.apis.producer.Producer;
import org.apache.rocketmq.client.apis.producer.SendReceipt;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

@Slf4j
@Component
@ConditionalOnProperty(prefix = "rocketmq", name = "enabled", havingValue = "true")
public class JudgeMessagePublisher {

    private final ClientServiceProvider clientServiceProvider;
    private final Producer judgeProducer;
    private final String topic;
    private final String tag;

    public JudgeMessagePublisher(
            ClientServiceProvider clientServiceProvider,
            Producer judgeProducer,
            @Value("${rocketmq.topic}") String topic,
            @Value("${rocketmq.tag}") String tag) {
        this.clientServiceProvider = clientServiceProvider;
        this.judgeProducer = judgeProducer;
        this.topic = topic;
        this.tag = tag;
    }

    public void publish(Long submitId) {
        try {
            String body = submitId.toString();
            Message message = clientServiceProvider.newMessageBuilder()
                    .setTopic(topic)
                    .setTag(tag)
                    .setBody(body.getBytes(StandardCharsets.UTF_8))
                    .setKeys("submit-" + body)
                    .build();
            SendReceipt receipt = judgeProducer.send(message);
            log.info("判题消息已发送，submitId={}，messageId={}", submitId, receipt.getMessageId());
        } catch (ClientException | RuntimeException e) {
            log.error("提交已入库，判题消息发送失败，submitId={}，topic={}", submitId, topic, e);
        }
    }
}
