package com.quizzlet.demo.services.quizzlet.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.Map;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public class OpenAiThread {
    private String id;

    private String object;

    @JsonProperty("created_at")
    private Long createdAt;

    private Map<String, String> metadata;

    @JsonProperty("tool_resources")
    private ToolResources toolResources;

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class ToolResources {
        @JsonProperty("code_interpreter")
        private CodeInterpreterResources codeInterpreter;
    }

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class CodeInterpreterResources {
        @JsonProperty("file_ids")
        private java.util.List<String> fileIds;
    }
}
