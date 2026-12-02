package com.blue.blueojbackend.common.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

@Getter
@RequiredArgsConstructor
public enum QuestionSubmitStatus {
    WAITING(0, "等待判题"),
    JUDGING(1, "判题中"),
    COMPLETED(2, "判题完成"),
    FAILED(3, "判题失败");

    private final Integer code;
    private final String description;

    public static QuestionSubmitStatus fromCode(Integer code) {
        return Arrays.stream(values())
                .filter(status -> status.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("未知的提交状态：" + code));
    }

    public static boolean isValid(Integer code) {
        return code != null && Arrays.stream(values()).anyMatch(status -> status.code.equals(code));
    }
}
