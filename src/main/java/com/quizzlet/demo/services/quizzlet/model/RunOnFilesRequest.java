package com.quizzlet.demo.services.quizzlet.model;

import lombok.Data;

import java.util.List;

@Data
public class RunOnFilesRequest {
    private QuizzletAssistantRequestSettings settings;
    private List<String> fileIds;
}
