package com.quizzlet.demo.services.quizzlet.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.Map;

@Data
public class VectorStore {

    private String id;
    
    private String object;

    private String name;

    @JsonProperty("created_at")
    private Long createdAt;

    private String status;

    private Map<String, Object> metadata;

    @JsonProperty("last_active_at")
    private Long lastActiveAt;

    @JsonProperty("file_count")
    private Integer fileCount;


}
