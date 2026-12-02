package com.blue.blueojbackend.common.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

@Getter
@RequiredArgsConstructor
public enum JudgeResult {
    PENDING("PENDING", "等待判题"),
    ACCEPTED("ACCEPTED", "通过"),
    WRONG_ANSWER("WRONG_ANSWER", "答案错误"),
    COMPILE_ERROR("COMPILE_ERROR", "编译错误"),
    RUNTIME_ERROR("RUNTIME_ERROR", "运行错误"),
    TIME_LIMIT_EXCEEDED("TIME_LIMIT_EXCEEDED", "超过时间限制"),
    MEMORY_LIMIT_EXCEEDED("MEMORY_LIMIT_EXCEEDED", "超过内存限制"),
    OUTPUT_LIMIT_EXCEEDED("OUTPUT_LIMIT_EXCEEDED", "超过输出限制"),
    SYSTEM_ERROR("SYSTEM_ERROR", "系统错误");

    private final String value;
    private final String description;

    public static JudgeResult fromValue(String value) {
        return Arrays.stream(values())
                .filter(result -> result.value.equalsIgnoreCase(value))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("未知的判题结果：" + value));
    }

    public static boolean isValid(String value) {
        return value != null && Arrays.stream(values()).anyMatch(result -> result.value.equalsIgnoreCase(value));
    }
}
