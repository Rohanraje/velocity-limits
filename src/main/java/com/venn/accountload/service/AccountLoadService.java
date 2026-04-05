package com.venn.accountload.service;

import com.venn.accountload.config.VelocityLimitProperties;
import com.venn.accountload.dto.LoadRequest;
import com.venn.accountload.dto.LoadResponse;
import com.venn.accountload.entity.LoadTransaction;
import com.venn.accountload.entity.ProcessedLoad;
import com.venn.accountload.exception.DuplicateLoadException;
import com.venn.accountload.exception.InvalidLoadRequestException;
import com.venn.accountload.repository.LoadTransactionRepository;
import com.venn.accountload.repository.ProcessedLoadRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.*;
import java.time.temporal.TemporalAdjusters;

@Service
@RequiredArgsConstructor
@Slf4j
public class AccountLoadService {

    private final LoadTransactionRepository loadTransactionRepository;
    private final ProcessedLoadRepository processedLoadRepository;
    private final VelocityLimitProperties velocityLimitProperties;

    /**
     * Processes a fund load attempt. Evaluates velocity limits and returns
     * whether the load was accepted or declined.
     *
     * @param request the load request
     * @return LoadResponse with an acceptance result, or null if duplicate
     * @throws DuplicateLoadException if this load ID was already processed for this customer
     * @throws InvalidLoadRequestException if the request data is malformed
     */
    @Transactional
    public LoadResponse processLoad(LoadRequest request) {
        Long loadId = Long.parseLong(request.getId());
        Long customerId = Long.parseLong(request.getCustomerId());

        log.debug("Processing load attempt: loadId={}, customerId={}", loadId, customerId);

        // Step 1: Duplicate check
        if (processedLoadRepository.existsByLoadIdAndCustomerId(loadId, customerId)) {
            log.info("Duplicate load detected, ignoring: loadId={}, customerId={}", loadId, customerId);
            throw new DuplicateLoadException(loadId, customerId);
        }

        // Step 2: Parse amount
        BigDecimal amount = parseAmount(request.getLoadAmount());

        // Step 3: Parse transaction time
        Instant transactionTime = parseTime(request.getTime());

        // Step 4: Calculate time boundaries
        Instant dayStart = getDayStart(transactionTime);
        Instant dayEnd = getDayEnd(transactionTime);
        Instant weekStart = getWeekStart(transactionTime);
        Instant weekEnd = getWeekEnd(transactionTime);

        // Step 5: Query current daily stats
        BigDecimal dailyTotal = loadTransactionRepository
                .sumAmountByCustomerIdAndTimeBetween(customerId, dayStart, dayEnd);
        int dailyCount = loadTransactionRepository
                .countByCustomerIdAndTimeBetween(customerId, dayStart, dayEnd);

        // Step 6: Query current weekly stats
        BigDecimal weeklyTotal = loadTransactionRepository
                .sumAmountByCustomerIdAndTimeBetween(customerId, weekStart, weekEnd);

        // Step 7: Evaluate velocity limits
        boolean accepted = evaluateLimits(amount, dailyTotal, dailyCount, weeklyTotal, customerId, loadId);

        // Step 8: Persist accepted load to transaction ledger
        if (accepted) {
            LoadTransaction transaction = LoadTransaction.builder()
                    .loadId(loadId)
                    .customerId(customerId)
                    .amount(amount)
                    .transactionTime(transactionTime)
                    .build();
            loadTransactionRepository.save(transaction);
            log.info("Load accepted: loadId={}, customerId={}, amount={}", loadId, customerId, amount);
        } else {
            log.info("Load declined: loadId={}, customerId={}, amount={}", loadId, customerId, amount);
        }

        // Step 9: Record in idempotency register
        ProcessedLoad processedLoad = ProcessedLoad.builder()
                .loadId(loadId)
                .customerId(customerId)
                .accepted(accepted)
                .processedAt(Instant.now())
                .build();
        processedLoadRepository.save(processedLoad);

        // Step 10: Build response
        return LoadResponse.builder()
                .id(String.valueOf(loadId))
                .customerId(String.valueOf(customerId))
                .accepted(accepted)
                .build();
    }

    /**
     * Evaluates all three velocity limits against the proposed load.
     */
    private boolean evaluateLimits(BigDecimal amount, BigDecimal dailyTotal, int dailyCount,
                                   BigDecimal weeklyTotal, Long customerId, Long loadId) {

        // Rule 1: Daily load count limit (cheapest check — simple integer comparison)
        int projectedDailyCount = dailyCount + 1;
        if (projectedDailyCount > velocityLimitProperties.getDailyLoadCountLimit()) {
            log.debug("Daily load count limit exceeded for customerId={}, loadId={}: projected={}, limit={}",
                    customerId, loadId, projectedDailyCount, velocityLimitProperties.getDailyLoadCountLimit());
            return false;
        }

        // Rule 2: Daily amount limit
        BigDecimal projectedDailyTotal = dailyTotal.add(amount);
        if (projectedDailyTotal.compareTo(velocityLimitProperties.getDailyAmountLimit()) > 0) {
            log.debug("Daily amount limit exceeded for customerId={}, loadId={}: projected={}, limit={}",
                    customerId, loadId, projectedDailyTotal, velocityLimitProperties.getDailyAmountLimit());
            return false;
        }

        // Rule 3: Weekly amount limit (broadest scope)
        BigDecimal projectedWeeklyTotal = weeklyTotal.add(amount);
        if (projectedWeeklyTotal.compareTo(velocityLimitProperties.getWeeklyAmountLimit()) > 0) {
            log.debug("Weekly amount limit exceeded for customerId={}, loadId={}: projected={}, limit={}",
                    customerId, loadId, projectedWeeklyTotal, velocityLimitProperties.getWeeklyAmountLimit());
            return false;
        }

        return true;
    }

    /**
     * Parses the dollar-prefixed amount string to BigDecimal.
     * e.g., "$3,318.47" -> 3318.47
     */
    BigDecimal parseAmount(String loadAmount) {
        if (loadAmount == null || loadAmount.isBlank()) {
            throw new InvalidLoadRequestException("Load amount is empty");
        }
        try {
            String cleaned = loadAmount.replace("$", "").replace(",", "").trim();
            BigDecimal amount = new BigDecimal(cleaned);
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                throw new InvalidLoadRequestException("Load amount must be greater than zero: " + loadAmount);
            }
            return amount;
        } catch (NumberFormatException e) {
            throw new InvalidLoadRequestException("Invalid load amount format: " + loadAmount, e);
        }
    }

    /**
     * Parses ISO 8601 time string to Instant.
     */
    Instant parseTime(String time) {
        if (time == null || time.isBlank()) {
            throw new InvalidLoadRequestException("Time is empty");
        }
        try {
            return Instant.parse(time);
        } catch (Exception e) {
            throw new InvalidLoadRequestException("Invalid time format: " + time, e);
        }
    }

    /**
     * Returns the start of the UTC day (midnight) for the given instant.
     */
    Instant getDayStart(Instant instant) {
        return instant.atZone(ZoneOffset.UTC).toLocalDate()
                .atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    /**
     * Returns the start of the next UTC day (exclusive upper bound).
     */
    Instant getDayEnd(Instant instant) {
        return instant.atZone(ZoneOffset.UTC).toLocalDate()
                .plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    /**
     * Returns the start of the ISO week (Monday 00:00:00 UTC) for the given instant.
     */
    Instant getWeekStart(Instant instant) {
        return instant.atZone(ZoneOffset.UTC).toLocalDate()
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .atStartOfDay(ZoneOffset.UTC).toInstant();
    }

    /**
     * Returns the start of the next ISO week (Monday 00:00:00 UTC, exclusive upper bound).
     * Simply adds 7 days to the week start — clean and avoids Monday edge case bugs.
     */
    Instant getWeekEnd(Instant instant) {
        return getWeekStart(instant).plus(Duration.ofDays(7));
    }
}
