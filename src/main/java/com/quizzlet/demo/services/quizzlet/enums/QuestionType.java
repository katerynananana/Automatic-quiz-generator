package com.quizzlet.demo.services.quizzlet.enums;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

public enum QuestionType {
    SINGLE_CHOICE("single_choice"),
    MULTIPLE_CHOICE("multiple_choice"),
    MATCHING("matching"),
    OPEN_ANSWER("open_answer"),
    NUMERIC("numeric"),
    TRUE_FALSE("true_false");

    private final String value;

    QuestionType(String value) { this.value = value; }

    @JsonValue
    public String getValue() { return value; }

    @JsonCreator
    public static QuestionType from(String v) {
        for (QuestionType t : values()) {
            if (t.value.equalsIgnoreCase(v)) return t;
        }
        throw new IllegalArgumentException("Unknown question type: " + v);
    }
}

