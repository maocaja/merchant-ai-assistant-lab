package com.merchant.ai.tools;

import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class FakeSalesTool implements SalesTool {

    @Override
    public SalesData getSales(String merchantId, String period) {
        return new SalesData(
                new BigDecimal("1500000.00"),
                42,
                period,
                "COP"
        );
    }
}
