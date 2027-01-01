package kr.co.isajjim.domains.quote.application.mapper;

import kr.co.isajjim.domains.estimate.application.mapper.EstimateMapper;
import kr.co.isajjim.domains.estimate.application.response.EstimateDetailResponse;
import kr.co.isajjim.domains.estimate.application.response.LocationDetailResponse;
import kr.co.isajjim.domains.estimate.persistence.entity.Estimate;
import kr.co.isajjim.domains.quote.application.response.CustomerQuoteResponse;
import kr.co.isajjim.domains.quote.application.response.PartnerQuoteRequestResponse;
import kr.co.isajjim.domains.quote.application.response.QuoteRequestResponse;
import kr.co.isajjim.domains.payment.application.response.PaymentSummaryResponse;
import kr.co.isajjim.domains.payment.persistence.entity.MovingPayment;
import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import kr.co.isajjim.domains.quote.domain.service.UnavailableQuotes;
import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import kr.co.isajjim.domains.quote.persistence.entity.QuoteRequest;
import kr.co.isajjim.domains.user.persistence.entity.PartnerProfile;
import kr.co.isajjim.global.utils.ContactMasker;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

public class QuoteMapper {

    private static final Set<PartnerQuoteStatus> VISIBLE_TO_CUSTOMER = Set.of(PartnerQuoteStatus.SENT,
            PartnerQuoteStatus.SELECTED, PartnerQuoteStatus.COMPLETED, PartnerQuoteStatus.CANCELED);

    public static QuoteRequestResponse toCustomerResponse(QuoteRequest request, List<PartnerQuote> quotes,
                                                          Map<Long, PartnerProfile> profiles,
                                                          List<MovingPayment> payments, boolean acceptingQuotes,
                                                          Predicate<PartnerQuote> dayBooked,
                                                          LocalDateTime paymentDueAt, LocalDateTime autoCompleteAt) {
        return QuoteRequestResponse.builder()
                .quoteRequestId(request.getId())
                .estimateId(request.getEstimateId())
                .status(request.getStatus())
                .movingDate(request.getMovingDate())
                .movingScale(request.getMovingScale())
                .startArea(request.getStartArea())
                .endArea(request.getEndArea())
                .partnerCount(quotes.size())
                .expiresAt(request.getExpiresAt())
                .acceptingQuotes(acceptingQuotes)
                .quotes(quotes.stream()
                        .filter(quote -> VISIBLE_TO_CUSTOMER.contains(quote.getStatus()))
                        .map(quote -> toCustomerQuote(quote, profiles.get(quote.getPartnerId()), dayBooked.test(quote)))
                        .toList())
                .payment(PaymentSummaryResponse.of(payments, bookedPrice(quotes)))
                .paymentDueAt(paymentDueAt)
                .autoCompleteAt(autoCompleteAt)
                .issueReportedAt(request.getIssueReportedAt())
                .completedAt(request.getCompletedAt())
                .canceledBy(request.getCanceledBy())
                .cancelReason(request.getCancelReason())
                .createdDate(request.getCreatedDate())
                .build();
    }

    private static long bookedPrice(List<PartnerQuote> quotes) {
        return quotes.stream().filter(quote -> quote.getStatus() == PartnerQuoteStatus.SELECTED)
                .mapToLong(PartnerQuote::getPrice).findFirst().orElse(0);
    }

    private static CustomerQuoteResponse toCustomerQuote(PartnerQuote quote, PartnerProfile profile, boolean dayBooked) {
        boolean selected = quote.getStatus() == PartnerQuoteStatus.SELECTED;
        return CustomerQuoteResponse.builder()
                .quoteId(quote.getId())
                .partnerId(quote.getPartnerId())
                .companyName(quote.getCompanyName())
                .introduction(profile == null ? null
                        : selected ? profile.getIntroduction() : ContactMasker.mask(profile.getIntroduction()))
                .contactPhone(profile == null || !selected ? null : profile.getContactPhone())
                .status(quote.getStatus())
                .price(quote.getPrice())
                .message(quote.getMessage())
                .proposedPrice(quote.getProposedPrice())
                .proposedReason(quote.getProposedReason())
                .sentAt(quote.getSentAt())
                .dayBooked(dayBooked)
                .build();
    }

    public static PartnerQuoteRequestResponse toPartnerResponse(PartnerQuote quote, boolean canSendQuote,
                                                                UnavailableQuotes unavailable) {
        QuoteRequest request = quote.getQuoteRequest();
        boolean canceled = quote.getStatus() == PartnerQuoteStatus.CANCELED;
        return PartnerQuoteRequestResponse.builder()
                .quoteRequestId(request.getId())
                .status(quote.getStatus())
                .movingDate(request.getMovingDate())
                .movingScale(request.getMovingScale())
                .startArea(request.getStartArea())
                .endArea(request.getEndArea())
                .expiresAt(request.getExpiresAt())
                .canSendQuote(canSendQuote)
                .dayBooked(unavailable.isBooked(quote))
                .dayClosed(unavailable.isClosed(quote))
                .shortOfTrucks(unavailable.isShortOfTrucks(quote))
                .customerId(VISIBLE_TO_CUSTOMER.contains(quote.getStatus()) ? request.getCustomerId() : null)
                .price(quote.getPrice())
                .message(quote.getMessage())
                .proposedPrice(quote.getProposedPrice())
                .proposedReason(quote.getProposedReason())
                .issueReportedAt(quote.getStatus() == PartnerQuoteStatus.SELECTED ? request.getIssueReportedAt() : null)
                .completedAt(quote.getStatus() == PartnerQuoteStatus.COMPLETED ? request.getCompletedAt() : null)
                .canceledBy(canceled ? request.getCanceledBy() : null)
                .cancelReason(canceled ? request.getCancelReason() : null)
                .createdDate(quote.getCreatedDate())
                .build();
    }

    public static EstimateDetailResponse toPartnerEstimate(Estimate estimate, PartnerQuote quote,
                                                           UnaryOperator<String> readUrl) {
        EstimateDetailResponse detail = EstimateMapper.fromEstimate(estimate, readUrl);
        if (quote.getStatus() == PartnerQuoteStatus.SELECTED) {
            return detail;
        }
        QuoteRequest request = quote.getQuoteRequest();
        return new EstimateDetailResponse(detail.createdDate(), detail.estimateId(),
                hideAddress(detail.startLocation(), request.getStartArea()),
                hideAddress(detail.endLocation(), request.getEndArea()),
                detail.preferredMovingDate(), detail.aiStatus(), detail.images(), detail.items());
    }

    private static LocationDetailResponse hideAddress(LocationDetailResponse location, String area) {
        return location == null ? null : new LocationDetailResponse(area, null, location.buildingType(),
                location.roomSize(), location.floor(), location.elevator(), location.ladderTruck(),
                location.roomType(), location.duplex(), location.groundStair(), location.parking());
    }
}
