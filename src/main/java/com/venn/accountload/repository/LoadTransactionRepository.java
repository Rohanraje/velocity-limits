package com.venn.accountload.repository;

import com.venn.accountload.entity.LoadTransaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Repository
public interface LoadTransactionRepository extends JpaRepository<LoadTransaction, UUID> {

    @Query("SELECT COALESCE(SUM(lt.amount), 0) FROM LoadTransaction lt " +
            "WHERE lt.customerId = :customerId " +
            "AND lt.transactionTime >= :startTime " +
            "AND lt.transactionTime < :endTime")
    BigDecimal sumAmountByCustomerIdAndTimeBetween(
            @Param("customerId") Long customerId,
            @Param("startTime") Instant startTime,
            @Param("endTime") Instant endTime);

    @Query("SELECT COUNT(lt) FROM LoadTransaction lt " +
            "WHERE lt.customerId = :customerId " +
            "AND lt.transactionTime >= :startTime " +
            "AND lt.transactionTime < :endTime")
    int countByCustomerIdAndTimeBetween(
            @Param("customerId") Long customerId,
            @Param("startTime") Instant startTime,
            @Param("endTime") Instant endTime);
}
