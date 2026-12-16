package com.flowops360.modules.analytics.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "forecast_model_versions")
public class ForecastModelVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "organization_id", nullable = false)
    private Long organizationId;

    @Column(name = "product_id", nullable = false)
    private Long productId;

    @Column(name = "model_name", nullable = false, length = 80)
    private String modelName;

    @Column(name = "model_version", nullable = false, length = 64)
    private String modelVersion;

    @Column(name = "baseline_name", nullable = false, length = 80)
    private String baselineName;

    @Column(name = "train_observations", nullable = false)
    private int trainObservations;

    @Column(name = "test_observations", nullable = false)
    private int testObservations;

    @Column(name = "baseline_mae", precision = 12, scale = 4)
    private BigDecimal baselineMae;

    @Column(name = "selected_mae", precision = 12, scale = 4)
    private BigDecimal selectedMae;

    @Column(name = "wape", precision = 10, scale = 4)
    private BigDecimal wape;

    @Column(name = "sufficient_data", nullable = false)
    private boolean sufficientData;

    @Column(name = "confidence_level", nullable = false, length = 24)
    private String confidenceLevel;

    @Column(name = "notes", length = 500)
    private String notes;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    protected ForecastModelVersion() {
    }

    public ForecastModelVersion(
            Long organizationId, Long productId, String modelName, String modelVersion,
            String baselineName, int trainObservations, int testObservations,
            BigDecimal baselineMae, BigDecimal selectedMae, BigDecimal wape,
            boolean sufficientData, String confidenceLevel, String notes
    ) {
        this.organizationId = organizationId;
        this.productId = productId;
        this.modelName = modelName;
        this.modelVersion = modelVersion;
        this.baselineName = baselineName;
        this.trainObservations = trainObservations;
        this.testObservations = testObservations;
        this.baselineMae = baselineMae;
        this.selectedMae = selectedMae;
        this.wape = wape;
        this.sufficientData = sufficientData;
        this.confidenceLevel = confidenceLevel;
        this.notes = notes;
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public Long getProductId() { return productId; }
    public String getModelName() { return modelName; }
    public String getModelVersion() { return modelVersion; }
    public String getBaselineName() { return baselineName; }
    public int getTrainObservations() { return trainObservations; }
    public int getTestObservations() { return testObservations; }
    public BigDecimal getBaselineMae() { return baselineMae; }
    public BigDecimal getSelectedMae() { return selectedMae; }
    public BigDecimal getWape() { return wape; }
    public boolean isSufficientData() { return sufficientData; }
    public String getConfidenceLevel() { return confidenceLevel; }
    public String getNotes() { return notes; }
    public Instant getCreatedAt() { return createdAt; }
}
