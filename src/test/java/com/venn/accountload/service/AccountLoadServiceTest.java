package com.venn.accountload.service;

import com.venn.accountload.config.VelocityLimitProperties;
import com.venn.accountload.dto.LoadRequest;
import com.venn.accountload.dto.LoadResponse;
import com.venn.accountload.exception.DuplicateLoadException;
import com.venn.accountload.exception.InvalidLoadRequestException;
import com.venn.accountload.repository.LoadTransactionRepository;
import com.venn.accountload.repository.ProcessedLoadRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountLoadServiceTest {

    @Mock
    private LoadTransactionRepository loadTransactionRepository;

    @Mock
    private ProcessedLoadRepository processedLoadRepository;

    @Mock
    private VelocityLimitProperties velocityLimitProperties;

    @InjectMocks
    private AccountLoadService service;

    @BeforeEach
    void setUp() {
        lenient().when(velocityLimitProperties.getDailyAmountLimit()).thenReturn(new BigDecimal("5000.00"));
        lenient().when(velocityLimitProperties.getWeeklyAmountLimit()).thenReturn(new BigDecimal("20000.00"));
        lenient().when(velocityLimitProperties.getDailyLoadCountLimit()).thenReturn(3);
    }

    // Amount Parsing Tests
    @Nested
    @DisplayName("Amount Parsing")
    class AmountParsingTests {

        @Test
        @DisplayName("Parses standard dollar amount: $3318.47")
        void parsesStandardAmount() {
            BigDecimal result = service.parseAmount("$3318.47");
            assertThat(result).isEqualByComparingTo("3318.47");
        }

        @Test
        @DisplayName("Parses amount with commas: $1,234.56")
        void parsesAmountWithCommas() {
            BigDecimal result = service.parseAmount("$1,234.56");
            assertThat(result).isEqualByComparingTo("1234.56");
        }

        @Test
        @DisplayName("Parses amount without dollar sign: 500.00")
        void parsesAmountWithoutDollarSign() {
            BigDecimal result = service.parseAmount("500.00");
            assertThat(result).isEqualByComparingTo("500.00");
        }

        @Test
        @DisplayName("Rejects zero amount: $0.00")
        void rejectsZeroAmount() {
            assertThatThrownBy(() -> service.parseAmount("$0.00"))
                    .isInstanceOf(InvalidLoadRequestException.class)
                    .hasMessageContaining("greater than zero");
        }

        @Test
        @DisplayName("Rejects null amount")
        void rejectsNullAmount() {
            assertThatThrownBy(() -> service.parseAmount(null))
                    .isInstanceOf(InvalidLoadRequestException.class)
                    .hasMessageContaining("empty");
        }

        @Test
        @DisplayName("Rejects empty amount")
        void rejectsEmptyAmount() {
            assertThatThrownBy(() -> service.parseAmount(""))
                    .isInstanceOf(InvalidLoadRequestException.class)
                    .hasMessageContaining("empty");
        }

        @Test
        @DisplayName("Rejects malformed amount")
        void rejectsMalformedAmount() {
            assertThatThrownBy(() -> service.parseAmount("$abc"))
                    .isInstanceOf(InvalidLoadRequestException.class)
                    .hasMessageContaining("Invalid load amount format");
        }

        @Test
        @DisplayName("Rejects negative amount")
        void rejectsNegativeAmount() {
            assertThatThrownBy(() -> service.parseAmount("$-100.00"))
                    .isInstanceOf(InvalidLoadRequestException.class)
                    .hasMessageContaining("greater than zero");
        }
    }

    // Time Parsing Tests
    @Nested
    @DisplayName("Time Parsing")
    class TimeParsingTests {

        @Test
        @DisplayName("Parses valid ISO 8601 time")
        void parsesValidTime() {
            Instant result = service.parseTime("2000-01-01T00:00:00Z");
            assertThat(result).isEqualTo(Instant.parse("2000-01-01T00:00:00Z"));
        }

        @Test
        @DisplayName("Rejects null time")
        void rejectsNullTime() {
            assertThatThrownBy(() -> service.parseTime(null))
                    .isInstanceOf(InvalidLoadRequestException.class)
                    .hasMessageContaining("empty");
        }

        @Test
        @DisplayName("Rejects invalid time format")
        void rejectsInvalidTimeFormat() {
            assertThatThrownBy(() -> service.parseTime("not-a-date"))
                    .isInstanceOf(InvalidLoadRequestException.class)
                    .hasMessageContaining("Invalid time format");
        }
    }

    // Day Boundary Tests
    @Nested
    @DisplayName("Day Boundaries")
    class DayBoundaryTests {

        @Test
        @DisplayName("Day start is midnight UTC")
        void dayStartIsMidnight() {
            Instant time = Instant.parse("2000-01-15T14:30:00Z");
            Instant dayStart = service.getDayStart(time);
            assertThat(dayStart).isEqualTo(Instant.parse("2000-01-15T00:00:00Z"));
        }

        @Test
        @DisplayName("Day end is next midnight UTC")
        void dayEndIsNextMidnight() {
            Instant time = Instant.parse("2000-01-15T14:30:00Z");
            Instant dayEnd = service.getDayEnd(time);
            assertThat(dayEnd).isEqualTo(Instant.parse("2000-01-16T00:00:00Z"));
        }

        @Test
        @DisplayName("Exactly midnight belongs to new day")
        void midnightBelongsToNewDay() {
            Instant midnight = Instant.parse("2000-01-02T00:00:00Z");
            Instant dayStart = service.getDayStart(midnight);
            assertThat(dayStart).isEqualTo(Instant.parse("2000-01-02T00:00:00Z"));
        }
    }

    // Week Boundary Tests
    @Nested
    @DisplayName("Week Boundaries")
    class WeekBoundaryTests {

        @Test
        @DisplayName("Week start for Saturday Jan 1 2000 is Monday Dec 27 1999")
        void weekStartForSaturday() {
            Instant saturday = Instant.parse("2000-01-01T10:00:00Z");
            Instant weekStart = service.getWeekStart(saturday);
            assertThat(weekStart).isEqualTo(Instant.parse("1999-12-27T00:00:00Z"));
        }

        @Test
        @DisplayName("Week start for Monday is that Monday")
        void weekStartForMonday() {
            Instant monday = Instant.parse("2000-01-03T10:00:00Z");
            Instant weekStart = service.getWeekStart(monday);
            assertThat(weekStart).isEqualTo(Instant.parse("2000-01-03T00:00:00Z"));
        }

        @Test
        @DisplayName("Week end is 7 days after week start")
        void weekEndIs7DaysAfterStart() {
            Instant wednesday = Instant.parse("2000-01-05T10:00:00Z");
            Instant weekEnd = service.getWeekEnd(wednesday);
            assertThat(weekEnd).isEqualTo(Instant.parse("2000-01-10T00:00:00Z"));
        }

        @Test
        @DisplayName("Week end for Monday is next Monday")
        void weekEndForMondayIsNextMonday() {
            Instant monday = Instant.parse("2000-01-03T10:00:00Z");
            Instant weekEnd = service.getWeekEnd(monday);
            assertThat(weekEnd).isEqualTo(Instant.parse("2000-01-10T00:00:00Z"));
        }

        @Test
        @DisplayName("Week end for Sunday is next Monday")
        void weekEndForSundayIsNextMonday() {
            Instant sunday = Instant.parse("2000-01-09T23:59:59Z");
            Instant weekEnd = service.getWeekEnd(sunday);
            assertThat(weekEnd).isEqualTo(Instant.parse("2000-01-10T00:00:00Z"));
        }
    }

    // Velocity Limit Evaluation Tests
    @Nested
    @DisplayName("Daily Amount Limit")
    class DailyAmountLimitTests {

        @Test
        @DisplayName("Accepts load under daily limit")
        void acceptsUnderLimit() {
            setupMocks("1", "100", BigDecimal.ZERO, 0, BigDecimal.ZERO);

            LoadResponse response = service.processLoad(buildRequest("1", "100", "$3000.00", "2000-01-01T10:00:00Z"));

            assertThat(response.isAccepted()).isTrue();
            verify(loadTransactionRepository).save(any());
        }

        @Test
        @DisplayName("Accepts load exactly at daily limit")
        void acceptsAtExactLimit() {
            setupMocks("1", "100", BigDecimal.ZERO, 0, BigDecimal.ZERO);

            LoadResponse response = service.processLoad(buildRequest("1", "100", "$5000.00", "2000-01-01T10:00:00Z"));

            assertThat(response.isAccepted()).isTrue();
        }

        @Test
        @DisplayName("Declines load that would exceed daily limit")
        void declinesOverLimit() {
            setupMocks("1", "100", new BigDecimal("3000.00"), 1, new BigDecimal("3000.00"));

            LoadResponse response = service.processLoad(buildRequest("1", "100", "$2500.00", "2000-01-01T12:00:00Z"));

            assertThat(response.isAccepted()).isFalse();
            verify(loadTransactionRepository, never()).save(any());
        }

        @Test
        @DisplayName("Declines single load exceeding $5000")
        void declinesSingleLoadExceedingLimit() {
            setupMocks("1", "100", BigDecimal.ZERO, 0, BigDecimal.ZERO);

            LoadResponse response = service.processLoad(buildRequest("1", "100", "$5000.01", "2000-01-01T10:00:00Z"));

            assertThat(response.isAccepted()).isFalse();
        }
    }

    @Nested
    @DisplayName("Weekly Amount Limit")
    class WeeklyAmountLimitTests {

        @Test
        @DisplayName("Declines load that would exceed weekly limit")
        void declinesOverWeeklyLimit() {
            // Daily is fine (0 so far today) but weekly is at 18000
            setupMocks("1", "100", BigDecimal.ZERO, 0, new BigDecimal("18000.00"));

            LoadResponse response = service.processLoad(buildRequest("1", "100", "$3000.00", "2000-01-05T10:00:00Z"));

            assertThat(response.isAccepted()).isFalse();
        }

        @Test
        @DisplayName("Accepts load exactly at weekly limit")
        void acceptsAtExactWeeklyLimit() {
            setupMocks("1", "100", BigDecimal.ZERO, 0, new BigDecimal("15000.00"));

            LoadResponse response = service.processLoad(buildRequest("1", "100", "$5000.00", "2000-01-05T10:00:00Z"));

            assertThat(response.isAccepted()).isTrue();
        }
    }

    @Nested
    @DisplayName("Daily Load Count Limit")
    class DailyCountLimitTests {

        @Test
        @DisplayName("Accepts 1st, 2nd, 3rd loads")
        void acceptsWithinCountLimit() {
            setupMocks("1", "100", new BigDecimal("100.00"), 2, new BigDecimal("100.00"));

            LoadResponse response = service.processLoad(buildRequest("1", "100", "$50.00", "2000-01-01T10:00:00Z"));

            assertThat(response.isAccepted()).isTrue();
        }

        @Test
        @DisplayName("Declines 4th load regardless of amount")
        void declinesFourthLoad() {
            setupMocks("1", "100", new BigDecimal("30.00"), 3, new BigDecimal("30.00"));

            LoadResponse response = service.processLoad(buildRequest("1", "100", "$0.01", "2000-01-01T15:00:00Z"));

            assertThat(response.isAccepted()).isFalse();
        }
    }


    // Duplicate Detection Tests
    @Nested
    @DisplayName("Duplicate Detection")
    class DuplicateDetectionTests {

        @Test
        @DisplayName("Throws DuplicateLoadException for repeated (id, customer_id)")
        void throwsOnDuplicate() {
            when(processedLoadRepository.existsByLoadIdAndCustomerId(1L, 100L)).thenReturn(true);

            assertThatThrownBy(() ->
                    service.processLoad(buildRequest("1", "100", "$500.00", "2000-01-01T10:00:00Z")))
                    .isInstanceOf(DuplicateLoadException.class);

            verify(loadTransactionRepository, never()).save(any());
            verify(processedLoadRepository, never()).save(any());
        }

        @Test
        @DisplayName("Same id, different customer_id are independent")
        void sameIdDifferentCustomerIsIndependent() {
            setupMocks("1", "200", BigDecimal.ZERO, 0, BigDecimal.ZERO);

            LoadResponse response = service.processLoad(buildRequest("1", "200", "$500.00", "2000-01-01T10:00:00Z"));

            assertThat(response.isAccepted()).isTrue();
        }
    }

    // Declined Loads Don't Count
    @Nested
    @DisplayName("Declined Loads Don't Affect Capacity")
    class DeclinedLoadsDontCountTests {

        @Test
        @DisplayName("Declined load does not persist to transactions ledger")
        void declinedLoadNotPersistedToLedger() {
            setupMocks("1", "100", new BigDecimal("4500.00"), 2, new BigDecimal("4500.00"));

            LoadResponse response = service.processLoad(buildRequest("1", "100", "$1000.00", "2000-01-01T12:00:00Z"));

            assertThat(response.isAccepted()).isFalse();
            verify(loadTransactionRepository, never()).save(any());
            // But it IS saved to processed_loads for idempotency
            verify(processedLoadRepository).save(any());
        }
    }


    // Response Structure Tests
    @Nested
    @DisplayName("Response Structure")
    class ResponseStructureTests {

        @Test
        @DisplayName("Response contains correct id and customer_id")
        void responseHasCorrectFields() {
            setupMocks("42", "999", BigDecimal.ZERO, 0, BigDecimal.ZERO);

            LoadResponse response = service.processLoad(buildRequest("42", "999", "$100.00", "2000-01-01T10:00:00Z"));

            assertThat(response.getId()).isEqualTo("42");
            assertThat(response.getCustomerId()).isEqualTo("999");
        }
    }


    // Helpers
    private LoadRequest buildRequest(String id, String customerId, String amount, String time) {
        return LoadRequest.builder()
                .id(id)
                .customerId(customerId)
                .loadAmount(amount)
                .time(time)
                .build();
    }

    /**
     * Sets up mock responses for the typical processLoad flow.
     */
    private void setupMocks(String loadId, String customerId,
                            BigDecimal dailySum, int dailyCount, BigDecimal weeklySum) {
        Long loadIdLong = Long.parseLong(loadId);
        Long customerIdLong = Long.parseLong(customerId);
        when(processedLoadRepository.existsByLoadIdAndCustomerId(loadIdLong, customerIdLong)).thenReturn(false);
        when(loadTransactionRepository.sumAmountByCustomerIdAndTimeBetween(eq(customerIdLong), any(), any()))
                .thenReturn(dailySum)   // first call = daily
                .thenReturn(weeklySum); // second call = weekly
        when(loadTransactionRepository.countByCustomerIdAndTimeBetween(eq(customerIdLong), any(), any()))
                .thenReturn(dailyCount);
    }
}
