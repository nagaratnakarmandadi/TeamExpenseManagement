package com.vcube.teamexpensemanager.serviceImpl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.vcube.teamexpensemanager.exceptions.BadRequestException;
import com.vcube.teamexpensemanager.service.CurrencyFxService;

/**
 * Deterministic multi-currency FX conversion service anchored against USD reference rates.
 * Ensures balances, budgets, and settlements always normalize cleanly into workspace base currency.
 */
@Service
public class CurrencyFxServiceImpl implements CurrencyFxService {

    // Units of each currency per 1 USD (used cleanly for cross-rate calculation: targetPerUsd / sourcePerUsd)
    private static final Map<String, BigDecimal> UNITS_PER_USD = Map.of(
            "USD", new BigDecimal("1.000000"),
            "INR", new BigDecimal("84.500000"),
            "EUR", new BigDecimal("0.920000"),
            "GBP", new BigDecimal("0.790000"),
            "AED", new BigDecimal("3.672500"),
            "SGD", new BigDecimal("1.340000"),
            "AUD", new BigDecimal("1.540000"),
            "CAD", new BigDecimal("1.400000"),
            "JPY", new BigDecimal("150.000000")
    );

    @Override
    public String normalizeSupportedCurrency(String code) {
        if (code == null || code.isBlank()) {
            return "INR";
        }
        String normalized = code.trim().toUpperCase(Locale.ROOT);
        if (!UNITS_PER_USD.containsKey(normalized)) {
            throw new BadRequestException("Unsupported currency code '" + normalized
                    + "'. Supported: " + String.join(", ", UNITS_PER_USD.keySet()));
        }
        return normalized;
    }

    @Override
    public BigDecimal getRate(String fromCurrency, String toCurrency) {
        String from = normalizeSupportedCurrency(fromCurrency);
        String to = normalizeSupportedCurrency(toCurrency);
        if (from.equals(to)) {
            return BigDecimal.ONE.setScale(6, RoundingMode.HALF_UP);
        }
        BigDecimal fromPerUsd = UNITS_PER_USD.get(from);
        BigDecimal toPerUsd = UNITS_PER_USD.get(to);
        return toPerUsd.divide(fromPerUsd, 6, RoundingMode.HALF_UP);
    }

    @Override
    public BigDecimal convert(BigDecimal amount, String fromCurrency, String toCurrency) {
        if (amount == null) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        BigDecimal rate = getRate(fromCurrency, toCurrency);
        return amount.multiply(rate).setScale(2, RoundingMode.HALF_UP);
    }

    @Override
    public Map<String, BigDecimal> getRatesRelativeTo(String baseCurrency) {
        String base = normalizeSupportedCurrency(baseCurrency);
        Map<String, BigDecimal> result = new LinkedHashMap<>();
        for (String code : UNITS_PER_USD.keySet().stream().sorted().toList()) {
            // How many units of `base` equal 1 unit of `code`
            result.put(code, getRate(code, base));
        }
        return result;
    }
}
