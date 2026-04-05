package com.venn.accountload.repository;

import com.venn.accountload.entity.ProcessedLoad;
import com.venn.accountload.entity.ProcessedLoadId;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ProcessedLoadRepository extends JpaRepository<ProcessedLoad, ProcessedLoadId> {

    boolean existsByLoadIdAndCustomerId(Long loadId, Long customerId);
}
