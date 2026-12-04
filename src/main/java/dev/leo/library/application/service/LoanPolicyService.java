package dev.leo.library.application.service;

import dev.leo.library.application.dto.request.LoanPolicyRequest;
import dev.leo.library.application.dto.response.LoanPolicyResponse;
import dev.leo.library.domain.exception.LoanPolicyNotFoundException;
import dev.leo.library.domain.model.UserRole;
import dev.leo.library.domain.port.input.LoanPolicyUseCase;
import dev.leo.library.infrastructure.adapter.output.persistence.entity.LoanPolicyEntity;
import dev.leo.library.infrastructure.adapter.output.persistence.repository.LoanPolicyJpaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class LoanPolicyService implements LoanPolicyUseCase {

    private final LoanPolicyJpaRepository repository;

    /** Política del rol; si no existe, se usan valores por defecto. */
    public LoanPolicyEntity getPolicyFor(UserRole role) {
        if (role == null) return LoanPolicyEntity.defaults();
        return repository.findByRole(role).orElseGet(LoanPolicyEntity::defaults);
    }

    @Override
    public List<LoanPolicyResponse> findAll() {
        return repository.findAll(Sort.by("role").ascending()).stream().map(LoanPolicyResponse::from).toList();
    }

    @Override
    public LoanPolicyResponse findById(Long id) {
        return LoanPolicyResponse.from(findEntityById(id));
    }

    @Override
    public LoanPolicyResponse findForRole(UserRole role) {
        return LoanPolicyResponse.from(getPolicyFor(role));
    }

    @Override
    @Transactional
    public void update(Long id, LoanPolicyRequest dto) {
        LoanPolicyEntity policy = findEntityById(id);
        policy.setLoanDays(dto.loanDays());
        policy.setMaxActiveLoans(dto.maxActiveLoans());
        policy.setMaxRenewals(dto.maxRenewals());
        policy.setRenewalDays(dto.renewalDays());
        policy.setFinePerDay(dto.finePerDay());
        policy.setMaxPendingFine(dto.maxPendingFine());
        repository.save(policy);
    }

    private LoanPolicyEntity findEntityById(Long id) {
        return repository.findById(id).orElseThrow(() -> new LoanPolicyNotFoundException(id));
    }
}