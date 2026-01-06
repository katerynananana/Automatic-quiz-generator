package com.quizzlet.demo.services.quizzlet.model;


import com.fasterxml.jackson.annotation.JsonEnumDefaultValue;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.time.Instant;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
@JsonIgnoreProperties(ignoreUnknown = true)
public class OpenAiFile {
    private String id;
    private String object;
    private Long bytes;

    @JsonProperty("created_at")
    private Long createdAt;

    @JsonProperty("expires_at")
    private Long expiresAt;

    private String filename;
    private Purpose purpose;

    public Instant getCreatedAtInstant() {
        return createdAt != null ? Instant.ofEpochSecond(createdAt) : null;
    }
    public Instant getExpiresAtInstant() {
        return expiresAt != null ? Instant.ofEpochSecond(expiresAt) : null;
    }

    public enum Purpose {
        @JsonEnumDefaultValue UNKNOWN,
        ASSISTANTS("assistants"),
        RESPONSES("responses"),
        FINE_TUNE("fine-tune"),
        VISION("vision");

        private final String wire;
        Purpose() { this.wire = name().toLowerCase(); }
        Purpose(String wire) { this.wire = wire; }

        @com.fasterxml.jackson.annotation.JsonCreator
        public static Purpose from(String v) {
            if (v == null) return UNKNOWN;
            for (Purpose p : values()) if (p.wire.equalsIgnoreCase(v)) return p;
            return UNKNOWN;
        }

        @com.fasterxml.jackson.annotation.JsonValue
        public String toValue() { return wire; }
    }
}