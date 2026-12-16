package com.flowops360.modules.analytics.application;

import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.BiDashboardResponse;
import com.flowops360.modules.analytics.infrastructure.BiAnalyticsQueryRepository;
import com.flowops360.modules.tenant.application.SubscriptionService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
public class BiAnalyticsService {

    private final BiAnalyticsQueryRepository queryRepository;
    private final SubscriptionService subscriptionService;

    public BiAnalyticsService(
            BiAnalyticsQueryRepository queryRepository,
            SubscriptionService subscriptionService
    ) {
        this.queryRepository = queryRepository;
        this.subscriptionService = subscriptionService;
    }

    @Transactional(readOnly = true)
    public BiDashboardResponse getDashboard(Long orgId, LocalDate startDate, LocalDate endDate, Long warehouseId) {
        subscriptionService.requireFeature(orgId, "BI_ANALYTICS");
        return queryRepository.buildDashboard(orgId, startDate, endDate, warehouseId);
    }
}
