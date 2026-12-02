package com.blue.blueojbackend.common.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Arrays;

@Getter
@RequiredArgsConstructor
public enum CodeLanguage {
    JAVA("java", "Java"),
    CPP("cpp", "C++"),
    GO("go", "Go");

    private final String value;
    private final String description;

    public static CodeLanguage fromValue(String value) {
        return Arrays.stream(values())
                .filter(language -> language.value.equalsIgnoreCase(value))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("不支持的编程语言：" + value));
    }

    public static boolean isValid(String value) {
        return value != null && Arrays.stream(values()).anyMatch(language -> language.value.equalsIgnoreCase(value));
    }
}
