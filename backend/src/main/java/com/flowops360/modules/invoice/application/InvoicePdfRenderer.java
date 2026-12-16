package com.flowops360.modules.invoice.application;

import com.flowops360.modules.invoice.domain.CreditNote;
import com.flowops360.modules.invoice.domain.Invoice;
import com.flowops360.modules.invoice.domain.InvoiceItem;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Generates clean, printable enterprise PDF tax invoices using OpenPDF.
 */
@Component
public class InvoicePdfRenderer {

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm 'IST'")
            .withZone(ZoneId.of("Asia/Kolkata"));

    public byte[] render(Invoice invoice, String organizationName, List<CreditNote> creditNotes) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document doc = new Document(PageSize.A4, 36, 36, 40, 36);
            PdfWriter.getInstance(doc, out);
            doc.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, new Color(15, 23, 42));
            Font subFont = FontFactory.getFont(FontFactory.HELVETICA, 10, new Color(71, 85, 105));
            Font boldFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 10, new Color(15, 23, 42));
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 9, Color.BLACK);

            Paragraph header = new Paragraph("FLOWOPS 360 — TAX INVOICE", titleFont);
            doc.add(header);
            doc.add(new Paragraph("Issuer: " + organizationName, subFont));
            doc.add(new Paragraph("Invoice #: " + invoice.getInvoiceNumber()
                    + "   |   Order ID: #" + invoice.getOrderId()
                    + "   |   Payment ID: #" + (invoice.getPaymentId() != null ? invoice.getPaymentId() : "-"), boldFont));
            doc.add(new Paragraph("Status: " + invoice.getStatus().name()
                    + "   |   Issued: " + DATE_FMT.format(invoice.getIssuedAt()), subFont));
            if (invoice.getBillingSnapshot() != null) {
                doc.add(new Paragraph("Billing Details: " + invoice.getBillingSnapshot(), subFont));
            }
            doc.add(new Paragraph(" "));

            PdfPTable table = new PdfPTable(new float[]{2.0f, 3.2f, 1.0f, 1.4f, 1.4f, 1.4f, 1.5f});
            table.setWidthPercentage(100);

            addHeaderCell(table, "SKU", boldFont);
            addHeaderCell(table, "Description", boldFont);
            addHeaderCell(table, "Qty", boldFont);
            addHeaderCell(table, "Unit Price", boldFont);
            addHeaderCell(table, "Discount", boldFont);
            addHeaderCell(table, "Tax", boldFont);
            addHeaderCell(table, "Line Total", boldFont);

            for (InvoiceItem item : invoice.getItems()) {
                table.addCell(new Phrase(item.getSku(), bodyFont));
                table.addCell(new Phrase(item.getDescription(), bodyFont));
                addRightCell(table, String.valueOf(item.getQuantity()), bodyFont);
                addRightCell(table, item.getUnitPrice().toPlainString(), bodyFont);
                addRightCell(table, item.getDiscountAmount().toPlainString(), bodyFont);
                addRightCell(table, item.getTaxAmount().toPlainString(), bodyFont);
                addRightCell(table, item.getLineTotal().toPlainString(), bodyFont);
            }
            doc.add(table);

            doc.add(new Paragraph(" "));
            Paragraph totals = new Paragraph(
                    String.format("Subtotal: %s %s   |   Discount: -%s   |   Tax: %s   |   TOTAL: %s %s",
                            invoice.getCurrency(),
                            invoice.getSubtotalAmount(),
                            invoice.getDiscountAmount(),
                            invoice.getTaxAmount(),
                            invoice.getCurrency(),
                            invoice.getTotalAmount()),
                    boldFont
            );
            totals.setAlignment(Element.ALIGN_RIGHT);
            doc.add(totals);

            if (creditNotes != null && !creditNotes.isEmpty()) {
                doc.add(new Paragraph(" "));
                doc.add(new Paragraph("Associated Credit Notes:", boldFont));
                for (CreditNote cn : creditNotes) {
                    doc.add(new Paragraph(String.format("• %s: %s %s (%s)",
                            cn.getCreditNoteNumber(), cn.getCurrency(), cn.getAmount(), cn.getReason()), bodyFont));
                }
            }

            doc.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate invoice PDF", ex);
        }
    }

    private void addHeaderCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBackgroundColor(new Color(241, 245, 249));
        cell.setPadding(6);
        table.addCell(cell);
    }

    private void addRightCell(PdfPTable table, String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setHorizontalAlignment(Element.ALIGN_RIGHT);
        table.addCell(cell);
    }
}
