package com.vcube.teamexpensemanager.service;

import java.math.BigDecimal;
import java.util.Map;

public interface CurrencyFxService {

    String normalizeSupportedCurrency(String code);

    BigDecimal getRate(String fromCurrency, String toCurrency);

    BigDecimal convert(BigDecimal amount, String fromCurrency, String toCurrency);

    Map<String, BigDecimal> getRatesRelativeTo(String baseCurrency);
}
