package com.blue.blueojbackend.config;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app.rocketmq")
public class RocketMqProperties {

    @NotBlank
    private String endpoints;

    private boolean tlsEnabled;

    private String accessKey;

    private String secretKey;
}
