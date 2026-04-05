package com.venn.accountload.integration;

import com.venn.accountload.dto.LoadRequest;
import com.venn.accountload.dto.LoadResponse;
import com.venn.accountload.exception.DuplicateLoadException;
import com.venn.accountload.service.AccountLoadService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class IntegrationTest {

    @Autowired
    private AccountLoadService accountLoadService;


    // Cumulative Behavior Tests
    @Test
    @DisplayName("Daily amount limit: accepts loads up to $5000, declines beyond")
    void dailyAmountLimitIntegration() {
        // Load 1: $3000 — accepted (daily total: $3000)
        LoadResponse r1 = processLoad("1", "100", "$3000.00", "2000-01-01T08:00:00Z");
        assertThat(r1.isAccepted()).isTrue();

        // Load 2: $2500 — declined (would make daily total $5500 > $5000)
        LoadResponse r2 = processLoad("2", "100", "$2500.00", "2000-01-01T10:00:00Z");
        assertThat(r2.isAccepted()).isFalse();

        // Load 3: $1500 — accepted (daily total: $4500, decline didn't count)
        LoadResponse r3 = processLoad("3", "100", "$1500.00", "2000-01-01T12:00:00Z");
        assertThat(r3.isAccepted()).isTrue();
    }

    @Test
    @DisplayName("Daily count limit: accepts 3 loads, declines 4th")
    void dailyCountLimitIntegration() {
        // Loads 1-3: small amounts, all accepted
        LoadResponse r1 = processLoad("1", "200", "$10.00", "2000-01-01T08:00:00Z");
        LoadResponse r2 = processLoad("2", "200", "$10.00", "2000-01-01T09:00:00Z");
        LoadResponse r3 = processLoad("3", "200", "$10.00", "2000-01-01T10:00:00Z");
        assertThat(r1.isAccepted()).isTrue();
        assertThat(r2.isAccepted()).isTrue();
        assertThat(r3.isAccepted()).isTrue();

        // Load 4: declined (count limit), even though amount is tiny
        LoadResponse r4 = processLoad("4", "200", "$0.01", "2000-01-01T11:00:00Z");
        assertThat(r4.isAccepted()).isFalse();
    }

    @Test
    @DisplayName("Weekly amount limit: accumulates across days within same week")
    void weeklyAmountLimitIntegration() {
        // Monday: $5000 (daily max)
        processLoad("1", "300", "$5000.00", "2000-01-03T08:00:00Z");

        // Tuesday: $5000
        processLoad("2", "300", "$5000.00", "2000-01-04T08:00:00Z");

        // Wednesday: $5000
        processLoad("3", "300", "$5000.00", "2000-01-05T08:00:00Z");

        // Thursday: $5000
        processLoad("4", "300", "$5000.00", "2000-01-06T08:00:00Z");

        // Friday: $1000 — declined (weekly total would be $21000 > $20000)
        LoadResponse r5 = processLoad("5", "300", "$1000.00", "2000-01-07T08:00:00Z");
        assertThat(r5.isAccepted()).isFalse();
    }

    @Test
    @DisplayName("Day boundary resets daily counts and amounts")
    void dayBoundaryResetsDaily() {
        // Day 1: use all 3 load slots
        processLoad("1", "400", "$100.00", "2000-01-01T08:00:00Z");
        processLoad("2", "400", "$100.00", "2000-01-01T12:00:00Z");
        processLoad("3", "400", "$100.00", "2000-01-01T18:00:00Z");

        // Day 1: 4th declined
        LoadResponse r4 = processLoad("4", "400", "$100.00", "2000-01-01T20:00:00Z");
        assertThat(r4.isAccepted()).isFalse();

        // Day 2 (next day at midnight): accepted — daily counter reset
        LoadResponse r5 = processLoad("5", "400", "$100.00", "2000-01-02T00:00:00Z");
        assertThat(r5.isAccepted()).isTrue();
    }

    @Test
    @DisplayName("Week boundary resets weekly amounts")
    void weekBoundaryResetsWeekly() {
        // Week 1 (Mon-Sun): load $5000/day for 4 days = $20,000
        processLoad("1", "500", "$5000.00", "2000-01-03T08:00:00Z"); // Monday
        processLoad("2", "500", "$5000.00", "2000-01-04T08:00:00Z"); // Tuesday
        processLoad("3", "500", "$5000.00", "2000-01-05T08:00:00Z"); // Wednesday
        processLoad("4", "500", "$5000.00", "2000-01-06T08:00:00Z"); // Thursday

        // Friday same week: declined (weekly at $20,000)
        LoadResponse r5 = processLoad("5", "500", "$100.00", "2000-01-07T08:00:00Z");
        assertThat(r5.isAccepted()).isFalse();

        // Next Monday (new week): accepted — weekly counter reset
        LoadResponse r6 = processLoad("6", "500", "$5000.00", "2000-01-10T08:00:00Z");
        assertThat(r6.isAccepted()).isTrue();
    }


    // Duplicate Handling Tests
    @Test
    @DisplayName("Duplicate (id, customer_id) throws DuplicateLoadException")
    void duplicateThrowsException() {
        processLoad("1", "600", "$500.00", "2000-01-01T08:00:00Z");

        assertThatThrownBy(() -> processLoad("1", "600", "$500.00", "2000-01-01T09:00:00Z"))
                .isInstanceOf(DuplicateLoadException.class);
    }

    @Test
    @DisplayName("Same id, different customer_id are independent loads")
    void sameIdDifferentCustomerIsIndependent() {
        LoadResponse r1 = processLoad("1", "700", "$500.00", "2000-01-01T08:00:00Z");
        LoadResponse r2 = processLoad("1", "701", "$500.00", "2000-01-01T09:00:00Z");

        assertThat(r1.isAccepted()).isTrue();
        assertThat(r2.isAccepted()).isTrue();
    }

    // Edge Cases
    @Test
    @DisplayName("Exactly $5000 single load is accepted")
    void exactlyAtDailyLimit() {
        LoadResponse response = processLoad("1", "800", "$5000.00", "2000-01-01T08:00:00Z");
        assertThat(response.isAccepted()).isTrue();
    }

    @Test
    @DisplayName("$5000.01 single load is declined")
    void justOverDailyLimit() {
        LoadResponse response = processLoad("1", "801", "$5000.01", "2000-01-01T08:00:00Z");
        assertThat(response.isAccepted()).isFalse();
    }

    @Test
    @DisplayName("Declined load does not affect subsequent capacity")
    void declinedLoadDoesNotAffectCapacity() {
        // Load $3000 (accepted, daily total: $3000)
        processLoad("1", "900", "$3000.00", "2000-01-01T08:00:00Z");

        // Try $3000 again (declined — would be $6000)
        LoadResponse declined = processLoad("2", "900", "$3000.00", "2000-01-01T09:00:00Z");
        assertThat(declined.isAccepted()).isFalse();

        // Load $2000 (accepted — daily total is still $3000 + $2000 = $5000)
        LoadResponse r3 = processLoad("3", "900", "$2000.00", "2000-01-01T10:00:00Z");
        assertThat(r3.isAccepted()).isTrue();
    }

    // Helpers
    private LoadResponse processLoad(String id, String customerId, String amount, String time) {
        LoadRequest request = LoadRequest.builder()
                .id(id)
                .customerId(customerId)
                .loadAmount(amount)
                .time(time)
                .build();
        return accountLoadService.processLoad(request);
    }
}
