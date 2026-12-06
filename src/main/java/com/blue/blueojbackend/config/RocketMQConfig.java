package com.blue.blueojbackend.config;

import org.apache.rocketmq.client.apis.ClientException;
import org.apache.rocketmq.client.apis.ClientConfiguration;
import org.apache.rocketmq.client.apis.ClientServiceProvider;
import org.apache.rocketmq.client.apis.producer.Producer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(prefix = "rocketmq", name = "enabled", havingValue = "true")
public class RocketMQConfig {

    @Bean
    public ClientServiceProvider rocketMQServiceProvider() {
        return ClientServiceProvider.loadService();
    }
    @Bean
    public ClientConfiguration rocketMQClientConfiguration(
            @Value("${rocketmq.endpoints}") String endpoints,
            @Value("${rocketmq.tls-enabled}") boolean tlsEnabled) {
        return ClientConfiguration
                .newBuilder()
                .setEndpoints(endpoints)
                .enableSsl(tlsEnabled)
                .setRequestTimeout(Duration.ofSeconds(3))
                .build();
    }
    @Bean(destroyMethod = "close")
    public Producer rocketMQProducer(
            ClientServiceProvider clientServiceProvider,
            ClientConfiguration clientConfiguration,
            @Value("${rocketmq.topic}") String topic) throws ClientException {
        return clientServiceProvider
                .newProducerBuilder()
                .setTopics(topic)
                .setClientConfiguration(clientConfiguration)
                .build();
    }
}
