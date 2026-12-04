package com.blue.blueojbackend.config;

import org.apache.rocketmq.client.apis.ClientConfiguration;
import org.apache.rocketmq.client.apis.ClientServiceProvider;
import org.apache.rocketmq.client.apis.StaticSessionCredentialsProvider;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.util.StringUtils;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(RocketMqProperties.class)
public class RocketMqConfig {

    @Bean
    ClientServiceProvider rocketMqClientServiceProvider() {
        return ClientServiceProvider.loadService();
    }

    @Bean
    ClientConfiguration rocketMqClientConfiguration(RocketMqProperties properties) {
        String accessKey = properties.getAccessKey();
        String secretKey = properties.getSecretKey();
        boolean hasAccessKey = StringUtils.hasText(accessKey);
        boolean hasSecretKey = StringUtils.hasText(secretKey);
        if (hasAccessKey != hasSecretKey) {
            throw new IllegalArgumentException(
                    "ROCKETMQ_ACCESS_KEY and ROCKETMQ_SECRET_KEY must be configured together"
            );
        }

        var builder = ClientConfiguration.newBuilder()
                .setEndpoints(properties.getEndpoints().trim())
                .enableSsl(properties.isTlsEnabled());
        if (hasAccessKey) {
            builder.setCredentialProvider(new StaticSessionCredentialsProvider(accessKey, secretKey));
        }
        return builder.build();
    }
}
