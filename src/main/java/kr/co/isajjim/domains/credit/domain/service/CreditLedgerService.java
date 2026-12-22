package kr.co.isajjim.domains.credit.domain.service;

import kr.co.isajjim.domains.credit.application.response.AdminCreditBalanceOverviewResponse;
import kr.co.isajjim.domains.credit.application.response.AdminCreditTransactionResponse;
import kr.co.isajjim.domains.credit.persistence.entity.CreditBalance;
import kr.co.isajjim.domains.credit.persistence.entity.CreditTransaction;
import kr.co.isajjim.domains.credit.persistence.repository.CreditBalanceRepository;
import kr.co.isajjim.domains.credit.persistence.repository.CreditTransactionRepository;
import kr.co.isajjim.domains.user.domain.constant.ApprovalStatus;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CreditLedgerService {

    private final CreditBalanceRepository creditBalanceRepository;
    private final CreditTransactionRepository creditTransactionRepository;
    private final UserService userService;

    public long getBalance(Long userId) {
        return creditBalanceRepository.findByUser_Id(userId)
                .map(CreditBalance::available)
                .orElse(0L);
    }

    public Page<CreditTransaction> getHistory(Long userId, Pageable pageable) {
        return creditTransactionRepository.findByUser_Id(userId, pageable);
    }

    public Page<AdminCreditBalanceOverviewResponse> getBalanceOverview(String keyword, Pageable pageable) {
        return creditBalanceRepository.findOverviews(ApprovalStatus.APPROVED, keyword, pageable);
    }

    public Page<AdminCreditTransactionResponse> getAllHistory(String keyword, Pageable pageable) {
        return creditTransactionRepository.findOverviews(ApprovalStatus.APPROVED, keyword, pageable);
    }

    @Transactional
    void charge(Long userId, Long amount, Long orderId) {
        CreditBalance balance = getOrCreateForUpdate(userId);
        balance.increase(amount);
        creditTransactionRepository.save(CreditTransaction.charge(
                balance.getUser(), amount, balance.getBalance(), "TOSS_CHARGE", orderId));
    }

    @Transactional
    public long consume(Long userId, Long amount, String referenceType, Long referenceId) {
        CreditBalance balance = getOrCreateForUpdate(userId);
        balance.decrease(amount);
        creditTransactionRepository.save(CreditTransaction.consume(
                balance.getUser(), amount, balance.getBalance(), referenceType, referenceId));
        return balance.available();
    }

    @Transactional
    void reserveRefund(Long userId, Long amount) {
        getOrCreateForUpdate(userId).reserve(amount);
    }

    @Transactional
    void settleRefund(Long userId, Long amount, Long orderId) {
        CreditBalance balance = getOrCreateForUpdate(userId);
        balance.settleRefund(amount);
        creditTransactionRepository.save(CreditTransaction.refund(
                balance.getUser(), amount, balance.getBalance(), "TOSS_REFUND", orderId));
    }

    private CreditBalance getOrCreateForUpdate(Long userId) {
        // 최초 충전은 잠글 잔액 행이 없다. 모든 쓰기에서 사용자 → 잔액 순으로 잠근다.
        UserEntity user = userService.getUserForUpdate(userId);
        return creditBalanceRepository.findByUser_IdForUpdate(userId)
                .orElseGet(() -> creditBalanceRepository.save(CreditBalance.createEmpty(user)));
    }
}
