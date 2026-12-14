package com.orderpayment.pg;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "pg")
public record PgProperties(String baseUrl, Duration connectTimeout, Duration readTimeout) {
}
