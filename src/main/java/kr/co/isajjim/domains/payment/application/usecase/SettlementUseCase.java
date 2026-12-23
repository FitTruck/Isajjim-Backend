package kr.co.isajjim.domains.payment.application.usecase;

import kr.co.isajjim.domains.payment.application.mapper.PaymentMapper;
import kr.co.isajjim.domains.payment.application.request.SettlementAccountRequest;
import kr.co.isajjim.domains.payment.application.response.AdminSettlementResponse;
import kr.co.isajjim.domains.payment.application.response.SettlementAccountResponse;
import kr.co.isajjim.domains.payment.application.response.SettlementResponse;
import kr.co.isajjim.domains.payment.domain.constant.SettlementStatus;
import kr.co.isajjim.domains.payment.domain.service.SettlementService;
import kr.co.isajjim.domains.payment.persistence.entity.Settlement;
import kr.co.isajjim.domains.payment.persistence.entity.SettlementAccount;
import kr.co.isajjim.domains.quote.domain.constant.QuoteNotificationType;
import kr.co.isajjim.domains.quote.domain.event.QuoteNotificationEvent;
import kr.co.isajjim.domains.user.domain.service.PartnerProfileService;
import kr.co.isajjim.global.annotation.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@UseCase
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SettlementUseCase {

    private final SettlementService settlementService;
    private final PartnerProfileService partnerProfileService;
    private final ApplicationEventPublisher eventPublisher;

    public Page<SettlementResponse> getList(Long partnerId, SettlementStatus status, Pageable pageable) {
        return settlementService.getByPartner(partnerId, status, pageable).map(PaymentMapper::toSettlement);
    }

    public SettlementAccountResponse getAccount(Long partnerId) {
        return settlementService.findAccount(partnerId).map(PaymentMapper::toAccount)
                .orElseGet(() -> new SettlementAccountResponse(null, null, null));
    }

    @Transactional
    public SettlementAccountResponse updateAccount(Long partnerId, SettlementAccountRequest request) {
        // 탈퇴와 겹쳐 주인 없는 계좌가 남지 않도록 업체를 잠근다.
        partnerProfileService.getApprovedByUserIdForUpdate(partnerId);
        return PaymentMapper.toAccount(settlementService.saveAccount(partnerId, request.bankName().trim(),
                request.accountNumber(), request.holderName().trim()));
    }

    public Page<AdminSettlementResponse> getAll(SettlementStatus status, Pageable pageable) {
        Page<Settlement> settlements = settlementService.getAll(status, pageable);
        List<Long> partnerIds = settlements.map(Settlement::getPartnerId).stream().distinct().toList();
        Map<Long, SettlementAccount> accounts = settlementService.getAccounts(partnerIds).stream()
                .collect(Collectors.toMap(SettlementAccount::getPartnerId, Function.identity()));
        return settlements.map(settlement ->
                PaymentMapper.toAdminSettlement(settlement, accounts.get(settlement.getPartnerId())));
    }

    @Transactional
    public AdminSettlementResponse payOut(Long settlementId) {
        Settlement settlement = settlementService.payOut(settlementId);
        eventPublisher.publishEvent(new QuoteNotificationEvent(List.of(settlement.getPartnerId()),
                QuoteNotificationType.SETTLEMENT_PAID, settlement.getQuoteRequestId(),
                String.format("%,d원이 정산되었습니다.", settlement.getPayoutAmount())));
        return PaymentMapper.toAdminSettlement(settlement,
                settlementService.findAccount(settlement.getPartnerId()).orElse(null));
    }
}
