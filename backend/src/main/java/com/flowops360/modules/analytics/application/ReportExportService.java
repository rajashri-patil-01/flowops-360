package com.flowops360.modules.analytics.application;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.BiDashboardResponse;
import com.flowops360.modules.analytics.application.dto.AnalyticsDtos.ReportExportResponse;
import com.flowops360.modules.analytics.domain.DemandForecast;
import com.flowops360.modules.analytics.domain.ReportExport;
import com.flowops360.modules.analytics.infrastructure.DemandForecastRepository;
import com.flowops360.modules.analytics.infrastructure.ReportExportRepository;
import com.flowops360.modules.order.domain.Order;
import com.flowops360.modules.payment.domain.Payment;
import com.flowops360.modules.payment.domain.Refund;
import com.flowops360.modules.tenant.application.SubscriptionService;
import com.flowops360.shared.application.PageResponse;
import com.flowops360.shared.application.TenantContext;
import com.flowops360.shared.exception.BusinessException;
import com.flowops360.shared.infrastructure.audit.AuditService;
import com.lowagie.text.Document;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class ReportExportService {

    @PersistenceContext
    private EntityManager em;

    private final BiAnalyticsService biAnalyticsService;
    private final DemandForecastRepository forecastRepository;
    private final ReportExportRepository reportExportRepository;
    private final SubscriptionService subscriptionService;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public ReportExportService(
            BiAnalyticsService biAnalyticsService,
            DemandForecastRepository forecastRepository,
            ReportExportRepository reportExportRepository,
            SubscriptionService subscriptionService,
            AuditService auditService,
            ObjectMapper objectMapper
    ) {
        this.biAnalyticsService = biAnalyticsService;
        this.forecastRepository = forecastRepository;
        this.reportExportRepository = reportExportRepository;
        this.subscriptionService = subscriptionService;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    public record GeneratedReportFile(String filename, String contentType, byte[] bytes) {
    }

    @Transactional
    public GeneratedReportFile exportReport(
            Long orgId, String reportTypeRaw, String formatRaw,
            LocalDate startDate, LocalDate endDate, Long warehouseId) {
        subscriptionService.requireFeature(orgId, "REPORT_EXPORT");

        String reportType = reportTypeRaw.trim().toUpperCase();
        String format = formatRaw.trim().toUpperCase();
        if (!format.equals("CSV") && !format.equals("PDF")) {
            throw new BusinessException("Unsupported export format: " + format + " (expected CSV or PDF)");
        }

        List<String> headers;
        List<List<String>> rows = new ArrayList<>();

        switch (reportType) {
            case "SALES", "REVENUE" -> {
                headers = List.of("Order Number", "Status", "Payment Status", "Currency", "Total Amount", "Created At");
                List<Order> orders = em.createQuery(
                        "SELECT o FROM Order o WHERE o.organizationId = :orgId ORDER BY o.createdAt DESC",
                        Order.class).setParameter("orgId", orgId).setMaxResults(500).getResultList();
                for (Order o : orders) {
                    LocalDate created = o.getCreatedAt().atZone(ZoneOffset.UTC).toLocalDate();
                    if ((startDate != null && created.isBefore(startDate)) || (endDate != null && created.isAfter(endDate))) {
                        continue;
                    }
                    rows.add(List.of(o.getOrderNumber(), o.getStatus().name(), o.getPaymentStatus(),
                            o.getCurrency(), o.getTotalAmount().toPlainString(), o.getCreatedAt().toString()));
                }
            }
            case "PAYMENTS" -> {
                headers = List.of("Payment ID", "Order ID", "Provider", "Gateway Txn", "Captured", "Refunded", "Status");
                List<Payment> payments = em.createQuery(
                        "SELECT p FROM Payment p WHERE p.organizationId = :orgId ORDER BY p.createdAt DESC",
                        Payment.class).setParameter("orgId", orgId).setMaxResults(500).getResultList();
                for (Payment p : payments) {
                    rows.add(List.of(String.valueOf(p.getId()), String.valueOf(p.getOrderId()),
                            p.getGatewayProvider(), String.valueOf(p.getGatewayTxnId()),
                            p.getCapturedAmount().toPlainString(), p.getRefundedAmount().toPlainString(),
                            p.getStatus().name()));
                }
            }
            case "REFUNDS" -> {
                headers = List.of("Refund ID", "Payment ID", "Amount", "Currency", "Status", "Reason", "Created At");
                List<Refund> refunds = em.createQuery(
                        "SELECT r FROM Refund r WHERE r.organizationId = :orgId ORDER BY r.createdAt DESC",
                        Refund.class).setParameter("orgId", orgId).setMaxResults(500).getResultList();
                for (Refund r : refunds) {
                    rows.add(List.of(String.valueOf(r.getId()), String.valueOf(r.getPaymentId()),
                            r.getAmount().toPlainString(), r.getCurrency(), r.getStatus().name(),
                            r.getReason(), r.getCreatedAt().toString()));
                }
            }
            case "INVENTORY", "WAREHOUSE" -> {
                headers = List.of("Warehouse Code", "Warehouse Name", "On Hand", "Reserved", "Available", "Low Stock SKUs", "Valuation");
                BiDashboardResponse bi = biAnalyticsService.getDashboard(orgId, startDate, endDate, warehouseId);
                bi.warehousePerformance().forEach(w -> rows.add(List.of(
                        w.warehouseCode(), w.warehouseName(),
                        String.valueOf(w.totalOnHandUnits()), String.valueOf(w.totalReservedUnits()),
                        String.valueOf(w.availableUnits()), String.valueOf(w.lowStockSkus()),
                        w.inventoryCostValuation().toPlainString())));
            }
            case "PRODUCT_PERFORMANCE" -> {
                headers = List.of("Product ID", "SKU", "Product Name", "Units Sold", "Gross Revenue");
                BiDashboardResponse bi = biAnalyticsService.getDashboard(orgId, startDate, endDate, warehouseId);
                bi.topSellingProducts().forEach(p -> rows.add(List.of(
                        String.valueOf(p.productId()), p.sku(), p.productName(),
                        String.valueOf(p.unitsSold()), p.grossRevenue().toPlainString())));
            }
            case "FORECAST" -> {
                headers = List.of("SKU", "Frequency", "Period Start", "Period End", "Predicted Qty", "Lower Bound", "Upper Bound");
                List<DemandForecast> forecasts = forecastRepository.findByOrganizationIdOrderByPeriodStartAsc(orgId);
                forecasts.forEach(f -> rows.add(List.of(
                        f.getSku(), f.getFrequency(), f.getPeriodStart().toString(), f.getPeriodEnd().toString(),
                        f.getPredictedQuantity().toPlainString(), f.getLowerBound().toPlainString(),
                        f.getUpperBound().toPlainString())));
            }
            default -> throw new BusinessException("Unsupported report type: " + reportType);
        }

        String ext = format.equals("CSV") ? "csv" : "pdf";
        String filename = "flowops-" + reportType.toLowerCase() + "-" + LocalDate.now(ZoneOffset.UTC) + "." + ext;
        byte[] content = format.equals("CSV")
                ? renderCsv(headers, rows)
                : renderPdf(reportType + " REPORT (Organization #" + orgId + ")", headers, rows);

        String contentType = format.equals("CSV") ? "text/csv; charset=UTF-8" : "application/pdf";

        String paramsJson = "{}";
        try {
            paramsJson = objectMapper.writeValueAsString(Map.of(
                    "reportType", reportType, "format", format,
                    "startDate", String.valueOf(startDate), "endDate", String.valueOf(endDate)));
        } catch (Exception ignored) {
        }

        ReportExport saved = reportExportRepository.save(new ReportExport(
                orgId, reportType, format, filename, paramsJson, rows.size(), TenantContext.getUserId()));
        auditService.record("REPORT_EXPORTED", "REPORT_EXPORT", saved.getId(), null,
                Map.of("reportType", reportType, "format", format, "rowCount", rows.size()));

        return new GeneratedReportFile(filename, contentType, content);
    }

    @Transactional(readOnly = true)
    public PageResponse<ReportExportResponse> listExportHistory(Long orgId, Pageable pageable) {
        return PageResponse.from(
                reportExportRepository.findByOrganizationIdOrderByCreatedAtDescIdDesc(orgId, pageable)
                        .map(ReportExportResponse::from));
    }

    private byte[] renderCsv(List<String> headers, List<List<String>> rows) {
        StringBuilder sb = new StringBuilder();
        sb.append(String.join(",", headers)).append('\n');
        for (List<String> row : rows) {
            for (int i = 0; i < row.size(); i++) {
                if (i > 0) sb.append(',');
                sb.append(escapeCsvCell(row.get(i)));
            }
            sb.append('\n');
        }
        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private String escapeCsvCell(String raw) {
        String v = raw != null ? raw : "";
        if (!v.isEmpty() && (v.charAt(0) == '=' || v.charAt(0) == '+' || v.charAt(0) == '-' || v.charAt(0) == '@')) {
            v = "'" + v;
        }
        return "\"" + v.replace("\"", "\"\"") + "\"";
    }

    private byte[] renderPdf(String title, List<String> headers, List<List<String>> rows) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4.rotate(), 32, 32, 36, 32);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 16, new Color(15, 23, 42));
            Font headFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 9, Color.WHITE);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 8, Color.BLACK);

            doc.add(new Paragraph("FLOWOPS 360 — " + title, titleFont));
            String istTime = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'IST'")
                    .withZone(ZoneId.of("Asia/Kolkata"))
                    .format(Instant.now());
            doc.add(new Paragraph("Generated: " + istTime, bodyFont));
            doc.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(headers.size());
            table.setWidthPercentage(100);
            for (String h : headers) {
                var cell = new com.lowagie.text.pdf.PdfPCell(new Phrase(h, headFont));
                cell.setBackgroundColor(new Color(15, 23, 42));
                cell.setPadding(5);
                table.addCell(cell);
            }
            for (List<String> r : rows) {
                for (String cellVal : r) {
                    table.addCell(new Phrase(cellVal != null ? cellVal : "-", bodyFont));
                }
            }
            doc.add(table);
            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate PDF report", ex);
        }
    }
}
