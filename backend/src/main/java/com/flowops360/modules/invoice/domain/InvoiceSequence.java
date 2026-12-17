package com.flowops360.modules.invoice.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import java.io.Serializable;
import java.util.Objects;

@Entity
@Table(name = "invoice_sequences")
public class InvoiceSequence {

    @EmbeddedId
    private InvoiceSequenceId id;

    @Column(name = "`last_value`", nullable = false)
    private long lastValue = 0L;

    protected InvoiceSequence() {
    }

    public InvoiceSequence(Long organizationId, int fiscalYear) {
        this.id = new InvoiceSequenceId(organizationId, fiscalYear);
        this.lastValue = 0L;
    }

    public long nextValue() {
        this.lastValue += 1;
        return this.lastValue;
    }

    public InvoiceSequenceId getId() { return id; }
    public long getLastValue() { return lastValue; }

    @Embeddable
    public static class InvoiceSequenceId implements Serializable {
        @Column(name = "organization_id", nullable = false)
        private Long organizationId;

        @Column(name = "fiscal_year", nullable = false)
        private int fiscalYear;

        protected InvoiceSequenceId() {
        }

        public InvoiceSequenceId(Long organizationId, int fiscalYear) {
            this.organizationId = organizationId;
            this.fiscalYear = fiscalYear;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof InvoiceSequenceId that)) return false;
            return fiscalYear == that.fiscalYear && Objects.equals(organizationId, that.organizationId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(organizationId, fiscalYear);
        }
    }
}
