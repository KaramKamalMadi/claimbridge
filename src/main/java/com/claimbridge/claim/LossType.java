package com.claimbridge.claim;

import java.util.Arrays;

public enum LossType {
    WATER,
    FIRE,
    STORM,
    THEFT,
    GLASS,
    OTHER;

    public static LossType fromCode(String code) {
        if (code == null) {
            return null;
        }
        return Arrays.stream(values())
                .filter(type -> type.name().equalsIgnoreCase(code.trim()))
                .findFirst()
                .orElse(null);
    }
}
