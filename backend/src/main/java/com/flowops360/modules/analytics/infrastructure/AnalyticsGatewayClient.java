package com.flowops360.modules.analytics.infrastructure;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonAnomalyRequest;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonAnomalyResponse;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonForecastRequest;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonForecastResponse;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonInventoryRequest;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.PythonInventoryResponse;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
public class AnalyticsGatewayClient {

    private final RestClient restClient;
    private final String internalApiKey;

    public AnalyticsGatewayClient(
            @Value("${flowops.analytics.service-url:http://localhost:8000}") String baseUrl,
            @Value("${flowops.analytics.internal-api-key:}") String internalApiKey
    ) {
        this(createDefaultMapper(), baseUrl, internalApiKey);
    }

    @Autowired
    public AnalyticsGatewayClient(
            ObjectMapper objectMapper,
            @Value("${flowops.analytics.service-url:http://localhost:8000}") String baseUrl,
            @Value("${flowops.analytics.internal-api-key:}") String internalApiKey
    ) {
        ObjectMapper isoMapper = (objectMapper != null ? objectMapper.copy() : createDefaultMapper())
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(3000);
        factory.setReadTimeout(8000);
        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .messageConverters(converters -> {
                    converters.removeIf(c -> c instanceof MappingJackson2HttpMessageConverter);
                    converters.add(0, new MappingJackson2HttpMessageConverter(isoMapper));
                })
                .build();
        this.internalApiKey = internalApiKey;
    }

    private static ObjectMapper createDefaultMapper() {
        return new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    public PythonForecastResponse requestForecast(PythonForecastRequest payload) {
        return post("/internal/v1/forecasts/demand", payload, PythonForecastResponse.class);
    }

    public PythonInventoryResponse requestInventoryRecommendations(PythonInventoryRequest payload) {
        return post("/internal/v1/recommendations/inventory", payload, PythonInventoryResponse.class);
    }

    public PythonAnomalyResponse requestAnomalyDetection(PythonAnomalyRequest payload) {
        return post("/internal/v1/anomalies/detect", payload, PythonAnomalyResponse.class);
    }

    private <T> T post(String uri, Object body, Class<T> responseType) {
        try {
            RestClient.RequestBodySpec spec = restClient.post()
                    .uri(uri)
                    .contentType(MediaType.APPLICATION_JSON);
            if (internalApiKey != null && !internalApiKey.isBlank()) {
                spec = spec.header("X-Analytics-Service-Key", internalApiKey);
            }
            T result = spec.body(body).retrieve().body(responseType);
            if (result == null) {
                throw new BusinessException(ErrorCode.PAYMENT_GATEWAY_ERROR, "Empty response from AI analytics service");
            }
            return result;
        } catch (BusinessException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessException(ErrorCode.INTERNAL_ERROR,
                    "AI analytics service unavailable: " + ex.getMessage());
        }
    }
}
