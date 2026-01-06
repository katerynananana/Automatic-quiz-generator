package com.quizzlet.demo.services.quizzlet.model;

import lombok.Data;

import java.util.List;

@Data
public class  GenerateOnFilesRequest {
    private QuizzletAssistantRequestSettings settings;
    private List<String> fileIds;
    private List<String> fileIds_Vision;
}

