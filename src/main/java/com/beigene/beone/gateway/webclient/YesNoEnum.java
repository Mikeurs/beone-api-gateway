package com.beigene.beone.gateway.webclient;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum YesNoEnum {
    Y(0),
    N(1);

    private final int value;

    YesNoEnum(int value) {
        this.value = value;
    }

    @JsonValue
    public int getValue() {
        return value;
    }

    @JsonCreator
    public static YesNoEnum fromValue(int value) {
        for (YesNoEnum e : YesNoEnum.values()) {
            if (e.value == value) {
                return e;
            }
        }
        throw new IllegalArgumentException("Unknown value: " + value);
    }
}
