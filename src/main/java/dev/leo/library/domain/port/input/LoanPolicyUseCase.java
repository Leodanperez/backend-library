package dev.leo.library.domain.port.input;

import dev.leo.library.application.dto.request.LoanPolicyRequest;
import dev.leo.library.application.dto.response.LoanPolicyResponse;

import java.util.List;

public interface LoanPolicyUseCase {
    List<LoanPolicyResponse> findAll();
    LoanPolicyResponse findById(Long id);
    LoanPolicyResponse findForRole(dev.leo.library.domain.model.UserRole role);
    void update(Long id, LoanPolicyRequest dto);
}