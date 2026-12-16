package com.flowops360.modules.reconciliation.application;

import com.flowops360.modules.reconciliation.application.dto.ReconciliationDtos.StatementRowInput;
import com.flowops360.shared.exception.BusinessException;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Validates and parses bank/payment CSV statements safely (size limits, extension checks, formula sanitization).
 */
@Component
public class StatementCsvParser {

    private static final long MAX_BYTES = 5L * 1024 * 1024;

    public List<StatementRowInput> parse(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("Statement CSV file must not be empty");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new BusinessException("Statement CSV exceeds maximum allowed size of 5 MB");
        }
        String filename = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase() : "";
        if (!filename.endsWith(".csv")) {
            throw new BusinessException("Only .csv statement files are supported");
        }

        List<StatementRowInput> rows = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String header = reader.readLine();
            if (header == null) {
                throw new BusinessException("Statement CSV has no header row");
            }

            String line;
            int lineNum = 1;
            while ((line = reader.readLine()) != null) {
                lineNum++;
                if (line.isBlank()) {
                    continue;
                }
                String[] parts = line.split(",", -1);
                if (parts.length < 4) {
                    throw new BusinessException("Invalid CSV column count at line " + lineNum
                            + " (expected: external_txn_id,order_ref,amount,currency,txn_date)");
                }
                String externalTxnId = sanitizeCell(parts[0]);
                String orderRef = sanitizeCell(parts[1]);
                BigDecimal amount;
                try {
                    amount = new BigDecimal(parts[2].trim());
                } catch (NumberFormatException ex) {
                    throw new BusinessException("Invalid amount at CSV line " + lineNum);
                }
                if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new BusinessException("Statement amount must be positive at CSV line " + lineNum);
                }
                String currency = sanitizeCell(parts[3]).toUpperCase();
                if (currency.length() != 3) {
                    throw new BusinessException("Invalid 3-letter currency at CSV line " + lineNum);
                }
                LocalDate txnDate = (parts.length >= 5 && !parts[4].trim().isBlank())
                        ? LocalDate.parse(parts[4].trim())
                        : LocalDate.now();

                rows.add(new StatementRowInput(externalTxnId, orderRef, amount, currency, txnDate));
            }
        } catch (IOException ex) {
            throw new BusinessException("Failed to read CSV statement: " + ex.getMessage());
        }

        if (rows.isEmpty()) {
            throw new BusinessException("Statement CSV contains no transaction rows");
        }
        return rows;
    }

    private String sanitizeCell(String raw) {
        String trimmed = raw == null ? "" : raw.trim();
        if (!trimmed.isEmpty()) {
            char first = trimmed.charAt(0);
            if (first == '=' || first == '+' || first == '-' || first == '@') {
                return "'" + trimmed;
            }
        }
        return trimmed;
    }
}
