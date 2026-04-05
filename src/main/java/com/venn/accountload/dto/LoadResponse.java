package com.venn.accountload.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoadResponse {

    private String id;

    @JsonProperty("customer_id")
    private String customerId;

    private boolean accepted;
}
