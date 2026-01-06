package com.quizzlet.demo.services.quizzlet.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum Difficulty {
    EASY("easy"),
    PROGRESSIVE("progressive"),
    HARD("hard");

    private final String value;

    Difficulty(String value) { this.value = value; }

    @JsonValue
    public String getValue() { return value; }

    @JsonCreator
    public static Difficulty from(String v) {
        for (Difficulty d : values()) {
            if (d.value.equalsIgnoreCase(v)) return d;
        }
        throw new IllegalArgumentException("Unknown difficulty: " + v);
    }
}
