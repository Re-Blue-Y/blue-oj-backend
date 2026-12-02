package com.blue.blueojbackend.domain.vo;

import lombok.Data;

@Data
public class JudgeInfoVO {
    private String result;
    private String message;
    private Integer timeUsedMs;
    private Integer memoryUsedKb;
    private Integer passCount;
    private Integer totalCount;
}
