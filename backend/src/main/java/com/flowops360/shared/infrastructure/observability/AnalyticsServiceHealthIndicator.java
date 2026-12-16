package com.flowops360.shared.infrastructure.observability;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component("pythonAnalytics")
public class AnalyticsServiceHealthIndicator implements HealthIndicator {

    private final RestClient restClient;
    private final String serviceUrl;

    public AnalyticsServiceHealthIndicator(
            @Value("${flowops.analytics.service-url:http://localhost:8000}") String serviceUrl
    ) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(2000);
        this.restClient = RestClient.builder()
                .baseUrl(serviceUrl)
                .requestFactory(factory)
                .build();
        this.serviceUrl = serviceUrl;
    }

    @Override
    public Health health() {
        try {
            String body = restClient.get().uri("/health").retrieve().body(String.class);
            return Health.up()
                    .withDetail("url", serviceUrl)
                    .withDetail("response", body != null ? body : "ok")
                    .build();
        } catch (Exception ex) {
            // Optional AI sidecar: report UNKNOWN so core container readiness stays UP if analytics is temporarily offline
            return Health.unknown()
                    .withDetail("url", serviceUrl)
                    .withDetail("status", "UNREACHABLE")
                    .withDetail("reason", ex.getClass().getSimpleName() + ": " + ex.getMessage())
                    .build();
        }
    }
}
