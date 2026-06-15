package com.merchant.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;

@SpringBootApplication(exclude = DataSourceAutoConfiguration.class)
public class MerchantAiAssistantLabApplication {

    public static void main(String[] args) {
        SpringApplication.run(MerchantAiAssistantLabApplication.class, args);
    }
}
