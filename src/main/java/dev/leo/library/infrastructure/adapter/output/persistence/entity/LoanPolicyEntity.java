package dev.leo.library.infrastructure.adapter.output.persistence.entity;

import dev.leo.library.domain.model.UserRole;
import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "loan_policies")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
@EqualsAndHashCode(of = "id")
public class LoanPolicyEntity {

    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", length = 20, nullable = false, unique = true)
    private UserRole role;

    /** Días de préstamo por defecto. */
    @Column(name = "loan_days", nullable = false)
    private Integer loanDays;

    /** Máximo de préstamos activos simultáneos. */
    @Column(name = "max_active_loans", nullable = false)
    private Integer maxActiveLoans;

    @Column(name = "max_renewals", nullable = false)
    private Integer maxRenewals;

    /** Días máximos que se pueden extender en cada renovación. */
    @Column(name = "renewal_days", nullable = false)
    private Integer renewalDays;

    @Column(name = "fine_per_day", nullable = false, precision = 10, scale = 2)
    private BigDecimal finePerDay;

    /** Deuda pendiente a partir de la cual se bloquean nuevos préstamos (se bloquea si deuda > este valor). */
    @Column(name = "max_pending_fine", nullable = false, precision = 10, scale = 2)
    private BigDecimal maxPendingFine;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public static LoanPolicyEntity defaults() {
        return LoanPolicyEntity.builder()
                .loanDays(14).maxActiveLoans(3).maxRenewals(3).renewalDays(7)
                .finePerDay(new BigDecimal("1.00")).maxPendingFine(BigDecimal.ZERO)
                .build();
    }

    @PrePersist
    protected void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = Instant.now();
    }
}