package com.venn.accountload.entity;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Entity
@Table(name = "processed_loads")
@IdClass(ProcessedLoadId.class)
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProcessedLoad {

    @Id
    @Column(nullable = false)
    private Long loadId;

    @Id
    @Column(nullable = false)
    private Long customerId;

    @Column(nullable = false)
    private boolean accepted;

    @Column(nullable = false)
    private Instant processedAt;

    @PrePersist
    protected void onCreate() {
        if (this.processedAt == null) {
            this.processedAt = Instant.now();
        }
    }
}
