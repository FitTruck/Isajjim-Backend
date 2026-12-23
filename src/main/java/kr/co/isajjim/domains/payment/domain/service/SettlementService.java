package kr.co.isajjim.domains.payment.domain.service;

import kr.co.isajjim.domains.payment.domain.constant.SettlementStatus;
import kr.co.isajjim.domains.payment.persistence.entity.MovingPayment;
import kr.co.isajjim.domains.payment.persistence.entity.Settlement;
import kr.co.isajjim.domains.payment.persistence.entity.SettlementAccount;
import kr.co.isajjim.domains.payment.persistence.repository.SettlementAccountRepository;
import kr.co.isajjim.domains.payment.persistence.repository.SettlementRepository;
import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class SettlementService {

    private static final int SETTLEMENT_BUSINESS_DAYS = 3;

    private final SettlementRepository settlementRepository;
    private final SettlementAccountRepository settlementAccountRepository;
    private final FeePolicy feePolicy;

    public void create(PartnerQuote quote, List<MovingPayment> payments, LocalDate completedDate) {
        if (payments.isEmpty()) {
            return;
        }
        settlementRepository.save(Settlement.create(quote.getQuoteRequest().getId(), quote.getPartnerId(),
                quote.getCompanyName(),
                payments.stream().mapToLong(MovingPayment::paidAmount).sum(),
                payments.stream().mapToLong(MovingPayment::feeAmount).sum(),
                addBusinessDays(completedDate)));
    }

    public Page<Settlement> getByPartner(Long partnerId, SettlementStatus status, Pageable pageable) {
        return settlementRepository.findByPartner(partnerId, status, unsorted(pageable));
    }

    public Page<Settlement> getAll(SettlementStatus status, Pageable pageable) {
        return settlementRepository.findAllByStatus(status, unsorted(pageable));
    }

    public Settlement payOut(Long settlementId) {
        Settlement settlement = settlementRepository.findByIdForUpdate(settlementId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_SETTLEMENT));
        if (!settlement.isPending()) {
            throw new BaseException(ResponseCode.ALREADY_PAID_SETTLEMENT);
        }
        if (!settlementAccountRepository.existsById(settlement.getPartnerId())) {
            throw new BaseException(ResponseCode.SETTLEMENT_ACCOUNT_REQUIRED);
        }
        settlement.payOut();
        return settlement;
    }

    // 결제를 받은 뒤 보낼 계좌가 없는 일을 막는다.
    public void validateAccount(Long partnerId) {
        if (feePolicy.isEnabled() && !settlementAccountRepository.existsById(partnerId)) {
            throw new BaseException(ResponseCode.SETTLEMENT_ACCOUNT_REQUIRED);
        }
    }

    public Optional<SettlementAccount> findAccount(Long partnerId) {
        return settlementAccountRepository.findById(partnerId);
    }

    public List<SettlementAccount> getAccounts(Collection<Long> partnerIds) {
        return settlementAccountRepository.findAllById(partnerIds);
    }

    public SettlementAccount saveAccount(Long partnerId, String bankName, String accountNumber, String holderName) {
        SettlementAccount account = settlementAccountRepository.findById(partnerId)
                .orElseGet(() -> SettlementAccount.create(partnerId));
        account.update(bankName, accountNumber, holderName);
        return settlementAccountRepository.save(account);
    }

    public void validateAllPaidOut(Long partnerId) {
        if (settlementRepository.existsByPartnerIdAndStatus(partnerId, SettlementStatus.PENDING)) {
            throw new BaseException(ResponseCode.UNPAID_SETTLEMENT);
        }
    }

    public void deleteAccount(Long partnerId) {
        settlementAccountRepository.findById(partnerId).ifPresent(settlementAccountRepository::delete);
    }

    // 주말만 뺀다. 공휴일은 반영하지 않으므로 실제 기한보다 이르게 잡힐 수 있다.
    private static LocalDate addBusinessDays(LocalDate date) {
        LocalDate due = date;
        int remaining = SETTLEMENT_BUSINESS_DAYS;
        while (remaining > 0) {
            due = due.plusDays(1);
            if (due.getDayOfWeek() != DayOfWeek.SATURDAY && due.getDayOfWeek() != DayOfWeek.SUNDAY) {
                remaining--;
            }
        }
        return due;
    }

    private static Pageable unsorted(Pageable pageable) {
        return pageable.isUnpaged() ? pageable : PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
    }
}
