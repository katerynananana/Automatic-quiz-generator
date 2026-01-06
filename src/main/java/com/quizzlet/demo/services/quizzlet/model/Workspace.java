package com.quizzlet.demo.services.quizzlet.model;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class Workspace {

    private String workspacePassword;

    private Long tokenInputUsage;

    private Long tokenOutputUsage;

    private OpenAiThread openAiThread;
}
