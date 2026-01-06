package com.quizzlet.demo.services.quizzlet.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.util.List;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public class VectorStoreList {
    private String object;
    private List<VectorStore> data;
    private String first_id;
    private String last_id;
    private Boolean has_more;
}
