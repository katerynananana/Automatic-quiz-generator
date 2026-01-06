package com.quizzlet.demo.services.quizzlet.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

import java.util.List;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public class VectorStoreFilesList {

    private String object;
    private List<Item> data;
    private String first_id;
    private String last_id;
    private Boolean has_more;

    @Data
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Item {
        private String id;
        private String object;
        private Long created_at;
        private String vector_store_id;
    }
}
