package com.venn.accountload.controller;

import com.venn.accountload.dto.LoadResponse;
import com.venn.accountload.exception.DuplicateLoadException;
import com.venn.accountload.exception.GlobalExceptionHandler;
import com.venn.accountload.exception.InvalidLoadRequestException;
import com.venn.accountload.service.AccountLoadService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(AccountLoadController.class)
@Import(GlobalExceptionHandler.class)
class AccountLoadControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private AccountLoadService accountLoadService;

    private static final String ENDPOINT = "/api/v1/addFund";

    @Test
    @DisplayName("POST /loads — accepted load returns 200 with correct JSON")
    void acceptedLoadReturns200() throws Exception {
        LoadResponse response = LoadResponse.builder()
                .id("1234")
                .customerId("100")
                .accepted(true)
                .build();
        when(accountLoadService.processLoad(any())).thenReturn(response);

        String requestJson = """
                {"id":"1234","customer_id":"100","load_amount":"$500.00","time":"2000-01-01T10:00:00Z"}
                """;

        mockMvc.perform(post(ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value("1234"))
                .andExpect(jsonPath("$.customer_id").value("100"))
                .andExpect(jsonPath("$.accepted").value(true));
    }

    @Test
    @DisplayName("POST /loads — declined load returns 200 with accepted=false")
    void declinedLoadReturns200() throws Exception {
        LoadResponse response = LoadResponse.builder()
                .id("1234")
                .customerId("100")
                .accepted(false)
                .build();
        when(accountLoadService.processLoad(any())).thenReturn(response);

        String requestJson = """
                {"id":"1234","customer_id":"100","load_amount":"$6000.00","time":"2000-01-01T10:00:00Z"}
                """;

        mockMvc.perform(post(ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accepted").value(false));
    }

    @Test
    @DisplayName("POST /loads — duplicate load returns 204 No Content")
    void duplicateLoadReturns204() throws Exception {
        when(accountLoadService.processLoad(any()))
                .thenThrow(new DuplicateLoadException(1234L, 100L));

        String requestJson = """
                {"id":"1234","customer_id":"100","load_amount":"$500.00","time":"2000-01-01T10:00:00Z"}
                """;

        mockMvc.perform(post(ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));
    }

    @Test
    @DisplayName("POST /loads — invalid amount returns 400")
    void invalidAmountReturns400() throws Exception {
        when(accountLoadService.processLoad(any()))
                .thenThrow(new InvalidLoadRequestException("Invalid load amount format: $abc"));

        String requestJson = """
                {"id":"1234","customer_id":"100","load_amount":"$abc","time":"2000-01-01T10:00:00Z"}
                """;

        mockMvc.perform(post(ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Invalid load amount format: $abc"));
    }

    @Test
    @DisplayName("POST /loads — missing required fields returns 400")
    void missingFieldsReturns400() throws Exception {
        String requestJson = """
                {"id":"1234"}
                """;

        mockMvc.perform(post(ENDPOINT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson))
                .andExpect(status().isBadRequest());
    }
}
