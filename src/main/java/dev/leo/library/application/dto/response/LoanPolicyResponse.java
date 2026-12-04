package dev.leo.library.application.dto.response;

import dev.leo.library.domain.model.UserRole;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.LoanPolicyEntity;

import java.math.BigDecimal;

public record LoanPolicyResponse(
        Long id,
        UserRole role,
        Integer loanDays,
        Integer maxActiveLoans,
        Integer maxRenewals,
        Integer renewalDays,
        BigDecimal finePerDay,
        BigDecimal maxPendingFine
) {
    public static LoanPolicyResponse from(LoanPolicyEntity p) {
        return new LoanPolicyResponse(p.getId(), p.getRole(), p.getLoanDays(), p.getMaxActiveLoans(),
                p.getMaxRenewals(), p.getRenewalDays(), p.getFinePerDay(), p.getMaxPendingFine());
    }
}