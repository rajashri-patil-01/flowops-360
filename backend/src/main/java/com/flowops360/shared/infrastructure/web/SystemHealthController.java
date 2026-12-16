package com.flowops360.shared.infrastructure.web;

import com.flowops360.shared.application.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/v1/system")
@Tag(name = "System", description = "Platform metadata & readiness endpoints")
public class SystemHealthController {

    private final String applicationName;

    public SystemHealthController(@Value("${spring.application.name}") String applicationName) {
        this.applicationName = applicationName;
    }

    @GetMapping("/info")
    @Operation(summary = "Get service metadata")
    public ApiResponse<Map<String, String>> info() {
        return ApiResponse.ok(Map.of(
                "service", applicationName,
                "apiVersion", "v1",
                "status", "OPERATIONAL"
        ));
    }
}
