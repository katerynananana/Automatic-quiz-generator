package com.quizzlet.demo.domain.model;


import com.fasterxml.jackson.annotation.JsonInclude;
import com.quizzlet.demo.domain.enums.Difficulty;
import com.quizzlet.demo.domain.enums.QuestionType;
import lombok.Data;

import java.util.List;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class QuizzletAssistantRequestSettings {

    private String language;
    private Integer count;
    private List<QuestionType> types;
    private Difficulty difficulty;
    private String theme;
    private String markdown;
}