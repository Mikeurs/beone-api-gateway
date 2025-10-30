package com.beigene.beone.gateway.webclient;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;
import lombok.Getter;

@Getter
public enum ResourceTypeEnum {
    MENU(1),
    BUTTON(2),
    PAGE(3),
    ACTION(4);

    private final int value;

    ResourceTypeEnum(int value) {
        this.value = value;
    }

    // 将数字映射到 ResourceTypeEnum
    @JsonCreator
    public static ResourceTypeEnum fromValue(int value) {
        for (ResourceTypeEnum type : ResourceTypeEnum.values()) {
            if (type.value == value) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown value: " + value);
    }

    @JsonValue  // 这个注解指示如何将其序列化为 JSON
    public int getValue() {
        return value;
    }
}