package com.venn.accountload.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LoadRequest {

    @NotBlank(message = "Load ID is required")
    private String id;

    @NotBlank(message = "Customer ID is required")
    @JsonProperty("customer_id")
    private String customerId;

    @NotBlank(message = "Load amount is required")
    @JsonProperty("load_amount")
    private String loadAmount;

    @NotBlank(message = "Time is required")
    private String time;
}
