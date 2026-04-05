package com.venn.accountload.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.venn.accountload.dto.LoadRequest;
import com.venn.accountload.dto.LoadResponse;
import com.venn.accountload.exception.DuplicateLoadException;
import com.venn.accountload.service.AccountLoadService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Processes the full input.txt fixture and compares the output line-by-line
 * against the expected output.txt. This is the definitive correctness test.
 */
@SpringBootTest
@DirtiesContext
class FileValidationTest {

    @Autowired
    private AccountLoadService accountLoadService;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @DisplayName("Full file processing matches expected output exactly")
    void fullFileProcessingMatchesExpectedOutput() throws Exception {
        // Load expected output lines
        List<String> expectedLines = readResourceLines("expected_output.txt");

        // Process input and collect actual output lines
        List<String> actualLines = new ArrayList<>();
        List<String> inputLines = readResourceLines("input.txt");

        int duplicateCount = 0;
        for (String line : inputLines) {
            if (line.trim().isEmpty()) continue;

            try {
                LoadRequest request = objectMapper.readValue(line, LoadRequest.class);
                LoadResponse response = accountLoadService.processLoad(request);
                String outputLine = objectMapper.writeValueAsString(response);
                actualLines.add(outputLine);
            } catch (DuplicateLoadException e) {
                duplicateCount++;
                // No output for duplicates — correct behavior
            }
        }

        System.out.printf("Processed %d input lines → %d output lines, %d duplicates skipped%n",
                inputLines.size(), actualLines.size(), duplicateCount);

        // Compare line counts
        assertThat(actualLines).hasSameSizeAs(expectedLines);

        // Compare each line
        int mismatches = 0;
        for (int i = 0; i < expectedLines.size(); i++) {
            LoadResponse expected = objectMapper.readValue(expectedLines.get(i), LoadResponse.class);
            LoadResponse actual = objectMapper.readValue(actualLines.get(i), LoadResponse.class);

            if (!expected.getId().equals(actual.getId()) ||
                    !expected.getCustomerId().equals(actual.getCustomerId()) ||
                    expected.isAccepted() != actual.isAccepted()) {

                System.out.printf("MISMATCH at line %d:%n  Expected: %s%n  Actual:   %s%n",
                        i + 1, expectedLines.get(i), actualLines.get(i));
                mismatches++;
            }
        }

        System.out.printf("Result: %d/%d lines match (%d mismatches)%n",
                expectedLines.size() - mismatches, expectedLines.size(), mismatches);

        assertThat(mismatches)
                .as("All output lines should match expected output")
                .isZero();
    }

    private List<String> readResourceLines(String resourceName) throws Exception {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                Objects.requireNonNull(getClass().getClassLoader().getResourceAsStream(resourceName),
                        "Resource not found: " + resourceName)))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.trim().isEmpty()) {
                    lines.add(line.trim());
                }
            }
        }
        return lines;
    }
}
