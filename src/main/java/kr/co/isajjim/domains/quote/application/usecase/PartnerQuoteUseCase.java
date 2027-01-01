package kr.co.isajjim.domains.quote.application.usecase;

import kr.co.isajjim.domains.chat.domain.service.ChatService;
import kr.co.isajjim.domains.estimate.application.response.EstimateDetailResponse;
import kr.co.isajjim.domains.estimate.domain.service.EstimateService;
import kr.co.isajjim.domains.payment.application.response.PaymentSummaryResponse;
import kr.co.isajjim.domains.payment.domain.service.MovingPaymentService;
import kr.co.isajjim.domains.payment.domain.service.SettlementService;
import kr.co.isajjim.domains.quote.application.mapper.QuoteMapper;
import kr.co.isajjim.domains.quote.application.request.PartnerQuoteSendRequest;
import kr.co.isajjim.domains.quote.application.request.PriceChangeRequest;
import kr.co.isajjim.domains.quote.application.request.QuoteCancelRequest;
import kr.co.isajjim.domains.quote.application.response.PartnerQuoteRequestDetailResponse;
import kr.co.isajjim.domains.quote.application.response.PartnerQuoteRequestResponse;
import kr.co.isajjim.domains.quote.domain.constant.CanceledBy;
import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import kr.co.isajjim.domains.quote.domain.constant.QuoteNotificationType;
import kr.co.isajjim.domains.quote.domain.service.QuoteNotifier;
import kr.co.isajjim.domains.quote.domain.service.QuoteService;
import kr.co.isajjim.domains.quote.domain.service.UnavailableQuotes;
import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import kr.co.isajjim.domains.quote.persistence.entity.QuoteRequest;
import kr.co.isajjim.domains.user.domain.service.PartnerProfileService;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.entity.PartnerProfile;
import kr.co.isajjim.global.annotation.UseCase;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@UseCase
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PartnerQuoteUseCase {

    private static final int MAX_SCHEDULE_DAYS = 366;

    private final QuoteService quoteService;
    private final EstimateService estimateService;
    private final MovingPaymentService movingPaymentService;
    private final SettlementService settlementService;
    private final PartnerProfileService partnerProfileService;
    private final UserService userService;
    private final ChatService chatService;
    private final QuoteNotifier quoteNotifier;
    private final S3Service s3Service;

    public Page<PartnerQuoteRequestResponse> getList(Long partnerId, PartnerQuoteStatus status, Pageable pageable) {
        partnerProfileService.getApprovedByUserId(partnerId);
        Page<PartnerQuote> page = quoteService.getPartnerRequests(partnerId, status, pageable);
        List<Long> requestIds = page.map(quote -> quote.getQuoteRequest().getId()).getContent();
        List<PartnerQuote> quotes = quoteService.getQuotes(requestIds);
        Map<Long, List<PartnerQuote>> quotesByRequest = quotes.stream()
                .collect(Collectors.groupingBy(quote -> quote.getQuoteRequest().getId()));
        UnavailableQuotes unavailable = quoteService.getUnavailableQuotes(quotes);
        return page.map(quote -> toResponse(quote, quotesByRequest.get(quote.getQuoteRequest().getId()), unavailable));
    }

    public List<PartnerQuoteRequestResponse> getSchedule(Long partnerId, LocalDate from, LocalDate to) {
        if (from.isAfter(to) || ChronoUnit.DAYS.between(from, to) > MAX_SCHEDULE_DAYS) {
            throw new BaseException(ResponseCode.INVALID_METHOD_ARGUMENT);
        }
        partnerProfileService.getApprovedByUserId(partnerId);
        return quoteService.getSchedule(partnerId, from, to).stream()
                .map(quote -> QuoteMapper.toPartnerResponse(quote, false, UnavailableQuotes.NONE))
                .toList();
    }

    public PartnerQuoteRequestDetailResponse get(Long quoteRequestId, Long partnerId) {
        partnerProfileService.getApprovedByUserId(partnerId);
        PartnerQuote quote = quoteService.getForPartner(quoteRequestId, partnerId);
        QuoteRequest request = quote.getQuoteRequest();
        EstimateDetailResponse estimate = canViewEstimate(quote)
                ? estimateService.findDetail(request.getEstimateId())
                        .map(found -> QuoteMapper.toPartnerEstimate(found, quote,
                                s3Service::generateRoomPhotoReadUrl)).orElse(null)
                : null;
        String customerName = quote.getStatus() == PartnerQuoteStatus.SELECTED
                ? userService.getDisplayName(request.getCustomerId()) : null;
        boolean booked = quote.getStatus() == PartnerQuoteStatus.SELECTED
                || quote.getStatus() == PartnerQuoteStatus.COMPLETED;
        PaymentSummaryResponse payment = booked ? PaymentSummaryResponse.of(
                movingPaymentService.getPayments(List.of(quoteRequestId)), quote.getPrice()) : null;
        return new PartnerQuoteRequestDetailResponse(toResponse(quote), customerName, estimate, payment);
    }

    // 그사이 쉬는 날이 바뀌거나 다른 이사가 예약되면 고객에게 알림이 빠지므로 업체도 잠그고, 잠근 뒤의 데이터를 읽는다.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PartnerQuoteRequestResponse send(Long quoteRequestId, Long partnerId, PartnerQuoteSendRequest body) {
        PartnerQuote quote = quoteService.getForPartnerUpdate(quoteRequestId, partnerId);
        // 승인 취소는 업체를 먼저 잠그고 예약된 요청을 잠그므로, 예약된 요청이면 업체를 잠그기 전에 끝낸다.
        if (!quote.getQuoteRequest().isOpen()) {
            throw new BaseException(ResponseCode.QUOTE_CLOSED);
        }
        PartnerProfile profile = partnerProfileService.getApprovedByUserIdForUpdate(partnerId);
        settlementService.validateAccount(partnerId);
        boolean first = quote.getStatus() != PartnerQuoteStatus.SENT;
        quoteService.sendQuote(quote, profile.getCompanyName(), body.price(), body.message());
        // 견적을 보내기 전에 만든 채팅방도 업체 앱의 목록에 나오게 한다.
        chatService.assignPartner(partnerId, quote.getQuoteRequest().getCustomerId());
        notifyCustomer(quote, QuoteNotificationType.QUOTE_SENT,
                profile.getCompanyName() + (first ? "에서 견적을 보냈습니다." : "에서 견적을 수정했습니다."));
        return toResponse(quote);
    }

    @Transactional
    public PartnerQuoteRequestResponse withdraw(Long quoteRequestId, Long partnerId) {
        PartnerQuote quote = getApprovedForUpdate(quoteRequestId, partnerId);
        quoteService.withdrawQuote(quote);
        quoteNotifier.notifyWithdrawn(quote);
        return toResponse(quote);
    }

    @Transactional
    public PartnerQuoteRequestResponse decline(Long quoteRequestId, Long partnerId) {
        PartnerQuote quote = getApprovedForUpdate(quoteRequestId, partnerId);
        boolean sent = quote.getStatus() == PartnerQuoteStatus.SENT;
        quoteService.declineRequest(quote);
        if (sent) {
            quoteNotifier.notifyWithdrawn(quote);
        }
        return toResponse(quote);
    }

    @Transactional
    public PartnerQuoteRequestResponse proposePrice(Long quoteRequestId, Long partnerId, PriceChangeRequest body) {
        PartnerQuote quote = getApprovedForUpdate(quoteRequestId, partnerId);
        quoteService.proposePrice(quote, body.price(), body.reason());
        notifyCustomer(quote, QuoteNotificationType.PRICE_CHANGE_PROPOSED,
                quote.getCompanyName() + "에서 금액 변경을 요청했습니다. 동의해야 적용됩니다.");
        return toResponse(quote);
    }

    @Transactional
    public PartnerQuoteRequestResponse cancelReservation(Long quoteRequestId, Long partnerId, QuoteCancelRequest body) {
        PartnerQuote quote = getApprovedForUpdate(quoteRequestId, partnerId);
        if (quote.getStatus() != PartnerQuoteStatus.SELECTED) {
            throw new BaseException(ResponseCode.INVALID_QUOTE_STATUS);
        }
        quoteService.cancelRequest(quote.getQuoteRequest(), List.of(quote), CanceledBy.PARTNER, body.reason());
        notifyCustomer(quote, QuoteNotificationType.CANCELED_BY_PARTNER,
                quote.getCompanyName() + "에서 이사 예약을 취소했습니다.");
        return toResponse(quote);
    }

    @Transactional
    public void requestCompletion(Long quoteRequestId, Long partnerId) {
        PartnerQuote quote = getApprovedForUpdate(quoteRequestId, partnerId);
        quoteService.validateCompletionRequest(quote);
        notifyCustomer(quote, QuoteNotificationType.COMPLETION_REQUESTED,
                quote.getCompanyName() + "에서 이사 완료 확인을 요청했습니다.");
    }

    // 끝난 요청의 업체에는 고객이 그 뒤에 고친 견적서를 보여주지 않는다.
    private static boolean canViewEstimate(PartnerQuote quote) {
        return switch (quote.getStatus()) {
            case RECEIVED, SENT, DECLINED -> quote.getQuoteRequest().isOpen();
            case SELECTED, COMPLETED -> true;
            case CLOSED, CANCELED -> false;
        };
    }

    private PartnerQuote getApprovedForUpdate(Long quoteRequestId, Long partnerId) {
        PartnerQuote quote = quoteService.getForPartnerUpdate(quoteRequestId, partnerId);
        partnerProfileService.getApprovedByUserId(partnerId);
        return quote;
    }

    private void notifyCustomer(PartnerQuote quote, QuoteNotificationType type, String body) {
        QuoteRequest request = quote.getQuoteRequest();
        quoteNotifier.notify(request.getCustomerId(), type, request, body);
    }

    private PartnerQuoteRequestResponse toResponse(PartnerQuote quote) {
        List<PartnerQuote> quotes = quoteService.getQuotes(quote.getQuoteRequest().getId());
        return toResponse(quote, quotes, quoteService.getUnavailableQuotes(quotes));
    }

    private PartnerQuoteRequestResponse toResponse(PartnerQuote quote, List<PartnerQuote> quotes,
                                                   UnavailableQuotes unavailable) {
        return QuoteMapper.toPartnerResponse(quote, quoteService.canSendQuote(quote, quotes, unavailable), unavailable);
    }
}
