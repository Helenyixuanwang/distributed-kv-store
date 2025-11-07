package com.cs6650.kvcommon.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Request body for PUT /v1/kv/{key}
 * The key is provided in the URL path; only the value is required here.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SetRequest {

    @JsonProperty("value")
    @NotBlank(message = "Value cannot be null or empty")
    private String value;

    // Optional field — kept for future conditional writes (ignored in A4)
    @JsonProperty("version")
    private Long version;
}