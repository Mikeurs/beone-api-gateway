package com.beigene.beone.gateway.webclient;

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

}
