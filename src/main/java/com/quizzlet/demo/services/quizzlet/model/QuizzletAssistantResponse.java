package com.quizzlet.demo.services.quizzlet.model;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.quizzlet.demo.services.quizzlet.enums.Difficulty;
import com.quizzlet.demo.services.quizzlet.enums.QuestionType;
import lombok.Data;

import java.util.List;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class QuizzletAssistantResponse {
    private String title;
    private String language;

    private Difficulty difficulty;

    @JsonProperty("question_count")
    private Integer questionCount;

    private List<Question> questions;

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Question {
        private Integer id;
        private QuestionType type;
        private String question;
        private List<String> options;

        private List<Object> answer;
        private String explanation;
    }
}