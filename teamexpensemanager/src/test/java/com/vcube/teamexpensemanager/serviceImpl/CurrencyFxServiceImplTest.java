package com.vcube.teamexpensemanager.serviceImpl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.vcube.teamexpensemanager.exceptions.BadRequestException;

class CurrencyFxServiceImplTest {

    private final CurrencyFxServiceImpl fxService = new CurrencyFxServiceImpl();

    @Test
    void convertsUsdAndEurToInrAccurately() {
        assertThat(fxService.getRate("INR", "INR")).isEqualByComparingTo("1.000000");
        assertThat(fxService.getRate("USD", "INR")).isEqualByComparingTo("84.500000");
        assertThat(fxService.convert(new BigDecimal("100.00"), "usd", "inr"))
                .isEqualByComparingTo("8450.00");

        Map<String, BigDecimal> rates = fxService.getRatesRelativeTo("INR");
        assertThat(rates).containsKeys("INR", "USD", "EUR", "GBP");
        assertThat(rates.get("USD")).isEqualByComparingTo("84.500000");
    }

    @Test
    void rejectsUnsupportedCurrencyCode() {
        assertThatThrownBy(() -> fxService.normalizeSupportedCurrency("XYZ"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Unsupported currency code");
    }
}
