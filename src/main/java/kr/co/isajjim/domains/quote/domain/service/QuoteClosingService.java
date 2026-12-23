package kr.co.isajjim.domains.quote.domain.service;

import kr.co.isajjim.domains.payment.domain.service.SettlementService;
import kr.co.isajjim.domains.quote.domain.constant.CanceledBy;
import kr.co.isajjim.domains.quote.domain.constant.QuoteNotificationType;
import kr.co.isajjim.domains.quote.domain.event.QuoteNotificationEvent;
import kr.co.isajjim.domains.quote.persistence.entity.QuoteRequest;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

// 계정이 사라지거나 업체 승인이 취소될 때 남은 견적과 예약을 정리한다.
// 두 메서드 모두 업체 프로필을 먼저 잠근 뒤 호출해야 그사이 새 예약이 생기지 않는다.
@Service
@RequiredArgsConstructor
public class QuoteClosingService {

    private final QuoteService quoteService;
    private final SettlementService settlementService;
    private final ApplicationEventPublisher eventPublisher;

    public void closeForWithdrawal(Long userId) {
        quoteService.validateNoReservation(userId);
        settlementService.validateAllPaidOut(userId);
        settlementService.deleteAccount(userId);
        for (Long requestId : quoteService.getOpenRequestIds(userId)) {
            QuoteRequest request = quoteService.getForCustomerUpdate(requestId, userId);
            List<Long> partnerIds = quoteService.cancelRequest(request, quoteService.getQuotes(requestId),
                    CanceledBy.CUSTOMER, "회원 탈퇴");
            if (!partnerIds.isEmpty()) {
                eventPublisher.publishEvent(new QuoteNotificationEvent(partnerIds,
                        QuoteNotificationType.CANCELED_BY_CUSTOMER, requestId, "고객이 견적 요청을 취소했습니다."));
            }
        }
        quoteService.closeByPartner(userId);
    }

    public void closeForRevokedPartner(Long partnerId) {
        for (Long requestId : quoteService.getReservedRequestIds(partnerId)) {
            QuoteRequest request = quoteService.getForUpdate(requestId);
            if (request.isReserved()) {
                // 이미 끝났을 수 있는 이사를 자동으로 환불하지 않는다.
                if (!LocalDate.now().isBefore(request.getMovingDate())) {
                    throw new BaseException(ResponseCode.UNFINISHED_MOVING);
                }
                quoteService.cancelRequest(request, quoteService.getQuotes(requestId),
                        CanceledBy.PARTNER, "업체 승인이 취소되었습니다.");
                eventPublisher.publishEvent(new QuoteNotificationEvent(List.of(request.getCustomerId()),
                        QuoteNotificationType.CANCELED_BY_PARTNER, requestId,
                        "업체 승인이 취소되어 이사 예약이 취소되었습니다."));
            }
        }
        quoteService.closeByPartner(partnerId);
    }
}
