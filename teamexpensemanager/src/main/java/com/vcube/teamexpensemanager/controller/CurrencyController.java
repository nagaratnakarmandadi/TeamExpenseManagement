package com.vcube.teamexpensemanager.controller;

import java.math.BigDecimal;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.vcube.teamexpensemanager.service.CurrencyFxService;

@RestController
@RequestMapping("/api/v1/currencies")
public class CurrencyController {

    @Autowired
    private CurrencyFxService currencyFxService;

    @GetMapping("/rates")
    public ResponseEntity<Map<String, Object>> getRates(
            @RequestParam(defaultValue = "INR") String base) {
        String normalizedBase = currencyFxService.normalizeSupportedCurrency(base);
        Map<String, BigDecimal> rates = currencyFxService.getRatesRelativeTo(normalizedBase);
        return ResponseEntity.ok(Map.of(
                "baseCurrency", normalizedBase,
                "supportedCurrencies", rates.keySet(),
                "toBaseRates", rates
        ));
    }
}
