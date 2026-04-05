package com.venn.accountload.entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProcessedLoadId implements Serializable {

    private Long loadId;
    private Long customerId;
}
