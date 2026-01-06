package com.quizzlet.demo.services.quizzlet.model;


import com.fasterxml.jackson.annotation.JsonInclude;
import com.quizzlet.demo.services.quizzlet.enums.Difficulty;
import com.quizzlet.demo.services.quizzlet.enums.QuestionType;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class QuizzletAssistantRequestSettings {

    /** Output language: "ru", "en", "de" ... */
    private String language;

    /** Number of questions to generate */
    private Integer count;

    /** Allowed question types (whitelist). If null/empty -> model may choose any supported types. */
    private List<QuestionType> types;

    /** easy | progressive | hard */
    private Difficulty difficulty;

    /** Optional topic focus or theme (e.g., "networking basics", "Java streams") */
    private String theme;

    /** Optional user comment / preferences (style, focus, exclusions). Not a knowledge source. */
    private String userComment;

    /** Optional extra study material provided as markdown/text (fallback if files are missing/incomplete). */
    private String markdown;

    /** Optional: shuffle questions in final output */
    private Boolean shuffleQuestions;

    /** Optional: for choice questions, shuffle options */
    private Boolean shuffleOptions;

    /** Optional: default points per question (if you score). If null -> omit in UI / treat as 1. */
    private Integer defaultPoints;

    /** Optional: enforce short explanations */
    private Boolean shortExplanations;

    /** Optional: avoid trick questions */
    private Boolean avoidTrickQuestions;

    /** Optional: randomization seed (useful for reproducibility). */
    private String seed;

    /** Optional: generation constraints */
    private Constraints constraints;

    @Data
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Constraints {
        /** For single_choice/multiple_choice: min number of options */
        private Integer minOptions;      // e.g. 4

        /** For single_choice/multiple_choice: max number of options */
        private Integer maxOptions;      // e.g. 6

        /** For numeric: tolerance default (0 means exact) */
        private Double numericTolerance; // e.g. 0.01

        /** For numeric: default unit when not specified in content */
        private String numericUnit;      // e.g. "" or "kg"

        /** For open_answer: case sensitivity default */
        private Boolean caseSensitive;   // default false

        /** For matching: default shuffle_right */
        private Boolean shuffleRight;    // default true

        /** Cap length of question text (chars). Helps UI */
        private Integer maxQuestionLength;
    }
}