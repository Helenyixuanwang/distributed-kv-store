package com.cs6650.kvcommon.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ErrorResponse {
    @JsonProperty("error")            private String error;
    @JsonProperty("code")             private String code;             // optional (keep yours)
    @JsonProperty("key")              private String key;              // optional (keep yours)
    @JsonProperty("message")          private String message;          // <-- added
    @JsonProperty("expectedVersion")  private Long expectedVersion;    // <-- added (null unless 409)
    @JsonProperty("details")          private String details;
}
