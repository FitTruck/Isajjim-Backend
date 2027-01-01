package kr.co.isajjim.domains.quote.application.usecase;

import kr.co.isajjim.domains.estimate.domain.service.EstimateService;
import kr.co.isajjim.domains.estimate.persistence.entity.Estimate;
import kr.co.isajjim.domains.payment.domain.service.MovingPaymentService;
import kr.co.isajjim.domains.payment.persistence.entity.MovingPayment;
import kr.co.isajjim.domains.quote.application.mapper.QuoteMapper;
import kr.co.isajjim.domains.quote.application.request.CustomerQuoteCancelRequest;
import kr.co.isajjim.domains.quote.application.request.PriceChangeAnswerRequest;
import kr.co.isajjim.domains.quote.application.request.QuoteIssueRequest;
import kr.co.isajjim.domains.quote.application.request.QuoteSelectRequest;
import kr.co.isajjim.domains.quote.application.response.QuoteRequestResponse;
import kr.co.isajjim.domains.quote.domain.constant.CanceledBy;
import kr.co.isajjim.domains.quote.domain.constant.QuoteNotificationType;
import kr.co.isajjim.domains.quote.domain.service.PartnerMatchingService;
import kr.co.isajjim.domains.quote.domain.service.QuoteNotifier;
import kr.co.isajjim.domains.quote.domain.service.QuoteService;
import kr.co.isajjim.domains.quote.domain.service.UnavailableQuotes;
import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import kr.co.isajjim.domains.quote.persistence.entity.QuoteRequest;
import kr.co.isajjim.domains.user.domain.service.PartnerProfileService;
import kr.co.isajjim.domains.user.persistence.entity.PartnerProfile;
import kr.co.isajjim.global.annotation.UseCase;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@UseCase
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CustomerQuoteUseCase {

    private final QuoteService quoteService;
    private final PartnerMatchingService partnerMatchingService;
    private final EstimateService estimateService;
    private final MovingPaymentService movingPaymentService;
    private final PartnerProfileService partnerProfileService;
    private final QuoteNotifier quoteNotifier;

    @Transactional
    public QuoteRequestResponse create(Long estimateId, Long customerId) {
        Estimate estimate = estimateService.getForUpdate(estimateId);
        estimate.validateOwner(customerId);

        QuoteRequest request = quoteService.prepareRequest(estimate, customerId);
        List<Long> partnerIds = partnerMatchingService.recommend(request, estimate.getTrucks());
        if (partnerIds.isEmpty()) {
            throw new BaseException(ResponseCode.NO_MATCHING_PARTNER);
        }
        List<PartnerQuote> quotes = quoteService.createRequest(request, partnerIds);
        quoteNotifier.notify(partnerIds, QuoteNotificationType.REQUEST_RECEIVED, request,
                request.getMovingDate() + " " + request.getStartArea() + " → " + request.getEndArea());
        return toResponse(request, quotes);
    }

    public Page<QuoteRequestResponse> getList(Long customerId, Long estimateId, Pageable pageable) {
        Page<QuoteRequest> requests = quoteService.getCustomerRequests(customerId, estimateId, pageable);
        List<PartnerQuote> quotes = quoteService.getQuotes(requests.map(QuoteRequest::getId).getContent());
        Map<Long, List<PartnerQuote>> quotesByRequest = quotes.stream()
                .collect(Collectors.groupingBy(quote -> quote.getQuoteRequest().getId()));
        Map<Long, PartnerProfile> profiles = getProfiles(quotes);
        UnavailableQuotes unavailable = quoteService.getUnavailableQuotes(quotes);
        Map<Long, List<MovingPayment>> payments = movingPaymentService
                .getPayments(requests.map(QuoteRequest::getId).getContent()).stream()
                .collect(Collectors.groupingBy(MovingPayment::getQuoteRequestId));
        return requests.map(request -> toResponse(request,
                quotesByRequest.getOrDefault(request.getId(), List.of()), profiles,
                payments.getOrDefault(request.getId(), List.of()), unavailable));
    }

    public QuoteRequestResponse get(Long quoteRequestId, Long customerId) {
        QuoteRequest request = quoteService.getForCustomer(quoteRequestId, customerId);
        return toResponse(request, quoteService.getQuotes(quoteRequestId));
    }

    // 잠금을 기다리는 동안 확정된 다른 예약까지 보도록 READ_COMMITTED로 읽는다.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public QuoteRequestResponse select(Long quoteRequestId, Long customerId, QuoteSelectRequest body) {
        QuoteRequest request = quoteService.getForCustomerUpdate(quoteRequestId, customerId);
        // 업체의 탈퇴·승인 취소·다른 예약과 겹치지 않도록 견적을 읽기 전에 업체를 잠근다.
        PartnerProfile partner = partnerProfileService.getApprovedByUserIdForUpdate(
                quoteService.getPartnerId(quoteRequestId, body.quoteId()));
        List<PartnerQuote> quotes = quoteService.getQuotes(quoteRequestId);
        PartnerQuote selected = quoteService.findQuote(quotes, body.quoteId());
        quoteService.validateAvailability(request, partner,
                estimateService.getDetail(request.getEstimateId()).getTrucks());
        List<Long> notSelected = quoteService.selectQuote(request, quotes, selected, body.price());

        quoteNotifier.notify(selected.getPartnerId(), QuoteNotificationType.QUOTE_SELECTED, request,
                request.getMovingDate() + " 이사가 예약되었습니다.");
        quoteNotifier.notify(notSelected, QuoteNotificationType.QUOTE_NOT_SELECTED, request, "고객이 다른 업체를 선택했습니다.");
        quoteService.getOpenSentQuotes(selected.getPartnerId()).stream()
                .filter(quote -> quote.getQuoteRequest().getMovingDate().equals(request.getMovingDate()))
                .forEach(quoteNotifier::notifyUnavailable);
        return toResponse(request, quotes);
    }

    @Transactional
    public QuoteRequestResponse answerPriceChange(Long quoteRequestId, Long customerId, PriceChangeAnswerRequest body) {
        QuoteRequest request = quoteService.getForCustomerUpdate(quoteRequestId, customerId);
        PartnerQuote reserved = quoteService.answerPriceChange(request, body.accepted(), body.price());
        quoteNotifier.notify(reserved.getPartnerId(), QuoteNotificationType.PRICE_CHANGE_ANSWERED, request,
                body.accepted() ? "고객이 금액 변경에 동의했습니다." : "고객이 금액 변경을 거절했습니다.");
        return toResponse(request, quoteService.getQuotes(quoteRequestId));
    }

    @Transactional
    public QuoteRequestResponse cancel(Long quoteRequestId, Long customerId, CustomerQuoteCancelRequest body) {
        QuoteRequest request = quoteService.getForCustomerUpdate(quoteRequestId, customerId);
        quoteService.validateExpectedStatus(request, body.expectedStatus());
        List<PartnerQuote> quotes = quoteService.getQuotes(quoteRequestId);
        List<Long> partnerIds = quoteService.cancelRequest(request, quotes, CanceledBy.CUSTOMER, body.reason());
        quoteNotifier.notify(partnerIds, QuoteNotificationType.CANCELED_BY_CUSTOMER, request, "고객이 이사를 취소했습니다.");
        return toResponse(request, quotes);
    }

    @Transactional
    public QuoteRequestResponse complete(Long quoteRequestId, Long customerId) {
        QuoteRequest request = quoteService.getForCustomerUpdate(quoteRequestId, customerId);
        List<PartnerQuote> quotes = quoteService.getQuotes(quoteRequestId);
        PartnerQuote completed = quoteService.completeMoving(request, quotes);
        quoteNotifier.notify(completed.getPartnerId(), QuoteNotificationType.MOVING_COMPLETED, request,
                "고객이 이사 완료를 확인했습니다.");
        return toResponse(request, quotes);
    }

    @Transactional
    public QuoteRequestResponse reportIssue(Long quoteRequestId, Long customerId, QuoteIssueRequest body) {
        QuoteRequest request = quoteService.getForCustomerUpdate(quoteRequestId, customerId);
        List<PartnerQuote> quotes = quoteService.getQuotes(quoteRequestId);
        PartnerQuote reserved = quoteService.reportIssue(request, quotes, body.detail().strip());
        quoteNotifier.notify(reserved.getPartnerId(), QuoteNotificationType.ISSUE_REPORTED, request,
                "고객이 이사에 문제가 있다고 알려 관리자가 확인하고 있습니다.");
        return toResponse(request, quotes);
    }

    private QuoteRequestResponse toResponse(QuoteRequest request, List<PartnerQuote> quotes) {
        return toResponse(request, quotes, getProfiles(quotes),
                movingPaymentService.getPayments(List.of(request.getId())), quoteService.getUnavailableQuotes(quotes));
    }

    private QuoteRequestResponse toResponse(QuoteRequest request, List<PartnerQuote> quotes,
                                            Map<Long, PartnerProfile> profiles, List<MovingPayment> payments,
                                            UnavailableQuotes unavailable) {
        return QuoteMapper.toCustomerResponse(request, quotes, profiles, payments,
                quoteService.isAcceptingQuotes(request, quotes, unavailable),
                unavailable::contains, quoteService.getPaymentDueAt(request),
                quoteService.getAutoCompleteAt(request, quotes, payments));
    }

    private Map<Long, PartnerProfile> getProfiles(Collection<PartnerQuote> quotes) {
        List<Long> partnerIds = quotes.stream().map(PartnerQuote::getPartnerId).distinct().toList();
        return partnerProfileService.getByUserIds(partnerIds).stream()
                .collect(Collectors.toMap(profile -> profile.getUser().getId(), Function.identity()));
    }
}
