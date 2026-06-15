package com.merchant.ai.tools;

import org.springframework.stereotype.Component;

@Component
public class FakeMerchantStatusTool implements MerchantStatusTool {

    @Override
    public MerchantStatusData getStatus(String merchantId) {
        return new MerchantStatusData(
                "ACTIVE",
                "LOW",
                "Cuenta operativa sin restricciones."
        );
    }
}
