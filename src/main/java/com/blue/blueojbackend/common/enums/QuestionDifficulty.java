package com.blue.blueojbackend.common.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

@Getter
@RequiredArgsConstructor
public enum QuestionDifficulty {
    EASY(0, "简单"),
    MEDIUM(1, "中等"),
    HARD(2, "困难");

    private final Integer code;
    private final String description;

    public static QuestionDifficulty fromCode(Integer code) {
        return Arrays.stream(values())
                .filter(difficulty -> difficulty.code.equals(code))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("未知的题目难度：" + code));
    }

    public static boolean isValid(Integer code) {
        return code != null && Arrays.stream(values()).anyMatch(difficulty -> difficulty.code.equals(code));
    }
}
