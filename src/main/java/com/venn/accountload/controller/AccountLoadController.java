package com.venn.accountload.controller;

import com.venn.accountload.dto.LoadRequest;
import com.venn.accountload.dto.LoadResponse;
import com.venn.accountload.service.AccountLoadService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/addFund")
@RequiredArgsConstructor
@Slf4j
public class AccountLoadController {

    private final AccountLoadService accountLoadService;

    /**
     * Processes a fund load attempt against velocity limits.
     *
     * Returns 200 with an accepted/declined result.
     * Returns 204 for duplicate load attempts (handled by GlobalExceptionHandler).
     * Returns 400 for invalid requests.
     */
    @PostMapping
    public ResponseEntity<LoadResponse> processLoad(@Valid @RequestBody LoadRequest request) {
        log.debug("Received load request: id={}, customerId={}", request.getId(), request.getCustomerId());
        LoadResponse response = accountLoadService.processLoad(request);
        return ResponseEntity.ok(response);
    }
}
