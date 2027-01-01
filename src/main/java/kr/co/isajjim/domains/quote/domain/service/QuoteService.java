package kr.co.isajjim.domains.quote.domain.service;

import kr.co.isajjim.domains.estimate.domain.constant.AIStatus;
import kr.co.isajjim.domains.estimate.persistence.entity.Estimate;
import kr.co.isajjim.domains.estimate.persistence.entity.EstimateItem;
import kr.co.isajjim.domains.estimate.persistence.entity.LocationDetail;
import kr.co.isajjim.domains.payment.domain.service.MovingPaymentService;
import kr.co.isajjim.domains.payment.domain.service.SettlementService;
import kr.co.isajjim.domains.payment.persistence.entity.MovingPayment;
import kr.co.isajjim.domains.quote.domain.constant.CanceledBy;
import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import kr.co.isajjim.domains.quote.domain.constant.QuoteRequestStatus;
import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import kr.co.isajjim.domains.quote.persistence.entity.QuoteRequest;
import kr.co.isajjim.domains.quote.persistence.repository.PartnerQuoteRepository;
import kr.co.isajjim.domains.quote.persistence.repository.PartnerQuoteRepository.BookedDay;
import kr.co.isajjim.domains.quote.persistence.repository.QuoteRequestRepository;
import kr.co.isajjim.domains.user.domain.constant.MovingScale;
import kr.co.isajjim.domains.user.persistence.entity.PartnerProfile;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.utils.ContactMasker;
import kr.co.isajjim.global.utils.PageRequests;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class QuoteService {

    public static final int MAX_QUOTES = 5;
    private static final int RESPONSE_HOURS = 24;
    private static final int MAX_DAILY_REQUESTS = 10;
    private static final int SMALL_MOVING_MAX_KG = 2_000;
    private static final int AREA_PARTS = 3;
    private static final Pattern ATTACHED_NUMBER = Pattern.compile("(?<=[로길동리가읍면])\\d[\\d-]*(번지|번|호)?$");
    private static final List<PartnerQuoteStatus> AWAITING_CHOICE =
            List.of(PartnerQuoteStatus.RECEIVED, PartnerQuoteStatus.SENT);

    private final QuoteRequestRepository quoteRequestRepository;
    private final PartnerQuoteRepository partnerQuoteRepository;
    private final MovingPaymentService movingPaymentService;
    private final SettlementService settlementService;

    // 견적서를 잠근 상태에서 호출해야 같은 견적서로 두 번 요청되지 않는다.
    public QuoteRequest prepareRequest(Estimate estimate, Long customerId) {
        if (quoteRequestRepository.existsByEstimateIdAndStatusNot(estimate.getId(), QuoteRequestStatus.CANCELED)) {
            throw new BaseException(ResponseCode.DUPLICATE_QUOTE_REQUEST);
        }
        LocalDateTime now = LocalDateTime.now();
        if (quoteRequestRepository.countByCustomerIdAndCreatedDateAfter(customerId, now.minusDays(1))
                >= MAX_DAILY_REQUESTS) {
            throw new BaseException(ResponseCode.DAILY_QUOTE_REQUEST_LIMIT);
        }
        LocalDate movingDate = estimate.getPreferredMovingDate();
        int requiredCapacityKg = requiredCapacityKg(estimate);
        boolean analyzing = estimate.getAiStatus() == AIStatus.PENDING || estimate.getAiStatus() == AIStatus.PROCESSING;
        if (analyzing || movingDate == null || requiredCapacityKg == 0) {
            throw new BaseException(ResponseCode.INCOMPLETE_ESTIMATE);
        }
        if (!movingDate.isAfter(now.toLocalDate())) {
            throw new BaseException(ResponseCode.INVALID_MOVING_DATE);
        }
        LocalDateTime deadline = now.plusHours(RESPONSE_HOURS);
        LocalDateTime movingDay = movingDate.atStartOfDay();
        return QuoteRequest.builder()
                .estimateId(estimate.getId())
                .customerId(customerId)
                .movingDate(movingDate)
                .movingScale(requiredCapacityKg <= SMALL_MOVING_MAX_KG ? MovingScale.SMALL : MovingScale.FAMILY)
                .startArea(area(estimate.getStartLocation()))
                .endArea(area(estimate.getEndLocation()))
                .requiredCapacityKg(requiredCapacityKg)
                .expiresAt(deadline.isBefore(movingDay) ? deadline : movingDay)
                .build();
    }

    public List<PartnerQuote> createRequest(QuoteRequest request, List<Long> partnerIds) {
        QuoteRequest saved = quoteRequestRepository.save(request);
        return partnerQuoteRepository.saveAll(partnerIds.stream()
                .map(partnerId -> PartnerQuote.receive(saved, partnerId))
                .toList());
    }

    public QuoteRequest getForUpdate(Long quoteRequestId) {
        return quoteRequestRepository.findByIdForUpdate(quoteRequestId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_QUOTE_REQUEST));
    }

    public Long getPartnerId(Long quoteRequestId, Long quoteId) {
        return partnerQuoteRepository.findPartnerId(quoteId, quoteRequestId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_QUOTE_REQUEST));
    }

    public List<Long> getReservedRequestIds(Long partnerId) {
        return partnerQuoteRepository.findRequestIdsByPartnerIdAndStatus(partnerId, PartnerQuoteStatus.SELECTED);
    }

    public QuoteRequest getForCustomer(Long quoteRequestId, Long customerId) {
        return quoteRequestRepository.findByIdAndCustomerId(quoteRequestId, customerId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_QUOTE_REQUEST));
    }

    public QuoteRequest getForCustomerUpdate(Long quoteRequestId, Long customerId) {
        QuoteRequest request = getForUpdate(quoteRequestId);
        if (!request.getCustomerId().equals(customerId)) {
            throw new BaseException(ResponseCode.NOT_FOUND_QUOTE_REQUEST);
        }
        return request;
    }

    public PartnerQuote getForPartner(Long quoteRequestId, Long partnerId) {
        return partnerQuoteRepository.findByQuoteRequest_IdAndPartnerId(quoteRequestId, partnerId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_QUOTE_REQUEST));
    }

    // MySQL은 첫 일반 조회 시점의 데이터를 계속 보여주므로 다른 조회보다 먼저 요청을 잠근다.
    public PartnerQuote getForPartnerUpdate(Long quoteRequestId, Long partnerId) {
        getForUpdate(quoteRequestId);
        return getForPartner(quoteRequestId, partnerId);
    }

    public Page<QuoteRequest> getCustomerRequests(Long customerId, Long estimateId, Pageable pageable) {
        return quoteRequestRepository.findByCustomer(customerId, estimateId, PageRequests.unsorted(pageable));
    }

    public Page<PartnerQuote> getPartnerRequests(Long partnerId, PartnerQuoteStatus status, Pageable pageable) {
        return partnerQuoteRepository.findByPartner(partnerId, status, PageRequests.unsorted(pageable));
    }

    public List<PartnerQuote> getSchedule(Long partnerId, LocalDate from, LocalDate to) {
        return partnerQuoteRepository.findSchedule(partnerId, PartnerQuoteStatus.SELECTED, from, to);
    }

    public List<PartnerQuote> getQuotes(Long quoteRequestId) {
        return partnerQuoteRepository.findByQuoteRequest_IdOrderById(quoteRequestId);
    }

    public List<PartnerQuote> getQuotes(Collection<Long> quoteRequestIds) {
        return quoteRequestIds.isEmpty() ? List.of()
                : partnerQuoteRepository.findByQuoteRequest_IdInOrderById(quoteRequestIds);
    }

    // 한 사용자와 다른 사용자들 사이에서 금액까지 보낸 견적. 거두거나 거절한 견적은 금액이 지워져 빠진다.
    public List<PartnerQuote> getSentQuotesBetween(Long userId, Collection<Long> otherIds) {
        return partnerQuoteRepository.findSentBetween(userId, otherIds);
    }

    public boolean isReserved(Long partnerId, Long customerId) {
        return partnerQuoteRepository.existsByPartnerIdAndQuoteRequest_CustomerIdAndStatus(
                partnerId, customerId, PartnerQuoteStatus.SELECTED);
    }

    // 그날 다른 이사가 예약된 업체의 견적은 고를 수 없으므로 5개에 넣지 않는다.
    // 그 예약이 취소되면 견적이 되살아나 잠시 5개를 넘을 수 있다.
    public boolean isAcceptingQuotes(QuoteRequest request, List<PartnerQuote> quotes, Set<BookedDay> bookedDays) {
        return isBeforeDeadline(request) && quotes.stream()
                .filter(quote -> quote.getStatus() == PartnerQuoteStatus.SENT && !isDayBooked(quote, bookedDays))
                .count() < MAX_QUOTES;
    }

    // 아직 고를 수 있는 견적의 업체들이 그 이사 날짜에 잡아 둔 예약
    public Set<BookedDay> getBookedDays(Collection<PartnerQuote> quotes) {
        List<PartnerQuote> undecided = quotes.stream().filter(QuoteService::isUndecided).toList();
        if (undecided.isEmpty()) {
            return Set.of();
        }
        return partnerQuoteRepository.findBookedDays(
                undecided.stream().map(PartnerQuote::getPartnerId).collect(Collectors.toSet()),
                undecided.stream().map(quote -> quote.getQuoteRequest().getMovingDate()).collect(Collectors.toSet()));
    }

    // 업체가 같은 날 다른 이사를 예약해 이 요청을 맡을 수 없는지
    public boolean isDayBooked(PartnerQuote quote, Set<BookedDay> bookedDays) {
        return isUndecided(quote)
                && bookedDays.contains(new BookedDay(quote.getPartnerId(), quote.getQuoteRequest().getMovingDate()));
    }

    // 이미 보낸 견적은 5개가 다 찬 뒤에도 기한 안에서 고칠 수 있다.
    public boolean canSendQuote(PartnerQuote quote, List<PartnerQuote> quotes, Set<BookedDay> bookedDays) {
        return !isDayBooked(quote, bookedDays) && switch (quote.getStatus()) {
            case SENT -> isBeforeDeadline(quote.getQuoteRequest());
            case RECEIVED, DECLINED -> isAcceptingQuotes(quote.getQuoteRequest(), quotes, bookedDays);
            default -> false;
        };
    }

    public void sendQuote(PartnerQuote quote, String companyName, long price, String message) {
        List<PartnerQuote> quotes = getQuotes(quote.getQuoteRequest().getId());
        Set<BookedDay> bookedDays = getBookedDays(quotes);
        if (isDayBooked(quote, bookedDays)) {
            throw new BaseException(ResponseCode.DAY_ALREADY_BOOKED);
        }
        if (!canSendQuote(quote, quotes, bookedDays)) {
            throw new BaseException(ResponseCode.QUOTE_CLOSED);
        }
        quote.send(companyName, price, ContactMasker.mask(message));
    }

    public void withdrawQuote(PartnerQuote quote) {
        requireStatus(quote, PartnerQuoteStatus.SENT);
        quote.withdraw();
    }

    public void declineRequest(PartnerQuote quote) {
        if (!quote.isAwaitingChoice()) {
            throw new BaseException(ResponseCode.INVALID_QUOTE_STATUS);
        }
        quote.decline();
    }

    public PartnerQuote findQuote(List<PartnerQuote> quotes, Long quoteId) {
        return quotes.stream().filter(quote -> quote.getId().equals(quoteId)).findFirst()
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_QUOTE_REQUEST));
    }

    // 업체 프로필을 잠근 상태에서 호출해야 같은 날에 두 번 예약되지 않는다.
    public void validateAvailability(QuoteRequest request, PartnerProfile profile) {
        // 이미 예약된 요청을 다시 고르면 그 예약 때문에 업체가 안 된다고 답하지 않도록 먼저 확인한다.
        if (!request.isOpen()) {
            throw new BaseException(ResponseCode.INVALID_QUOTE_STATUS);
        }
        boolean booked = !partnerQuoteRepository.findBookedDays(List.of(profile.getUser().getId()),
                List.of(request.getMovingDate())).isEmpty();
        if (booked || profile.getTruckCapacityKg() < request.getRequiredCapacityKg()) {
            throw new BaseException(ResponseCode.PARTNER_FULLY_BOOKED);
        }
    }

    public void validateCompletionRequest(PartnerQuote quote) {
        requireStatus(quote, PartnerQuoteStatus.SELECTED);
        requireMovingDay(quote.getQuoteRequest());
    }

    // 선택되지 않은 업체 중 견적을 보냈던 업체의 ID를 돌려준다.
    public List<Long> selectQuote(QuoteRequest request, List<PartnerQuote> quotes, PartnerQuote selected, long price) {
        if (!request.isOpen()) {
            throw new BaseException(ResponseCode.INVALID_QUOTE_STATUS);
        }
        requireStatus(selected, PartnerQuoteStatus.SENT);
        if (request.getMovingDate().isBefore(LocalDate.now())) {
            throw new BaseException(ResponseCode.INVALID_QUOTE_STATUS);
        }
        if (selected.getPrice() != price) {
            throw new BaseException(ResponseCode.QUOTE_PRICE_CHANGED);
        }
        selected.updateStatus(PartnerQuoteStatus.SELECTED);
        request.reserve();
        return closeAwaiting(quotes);
    }

    // 요청을 잠근 상태에서 호출해야 한다. 기대한 상태를 보내지 않는 이전 앱은 확인하지 않는다.
    public void validateExpectedStatus(QuoteRequest request, QuoteRequestStatus expected) {
        if (expected != null && request.getStatus() != expected) {
            throw new BaseException(ResponseCode.INVALID_QUOTE_STATUS);
        }
    }

    // 취소를 알려야 하는 업체의 ID를 돌려준다.
    public List<Long> cancelRequest(QuoteRequest request, List<PartnerQuote> quotes, CanceledBy by, String reason) {
        if (request.isReserved()) {
            // 이사를 마친 고객이 취소해 전액을 돌려받는 일을 막는다.
            if (by == CanceledBy.CUSTOMER && !LocalDate.now().isBefore(request.getMovingDate())) {
                throw new BaseException(ResponseCode.CANCEL_PERIOD_ENDED);
            }
            PartnerQuote reserved = getReserved(quotes);
            reserved.updateStatus(PartnerQuoteStatus.CANCELED);
            request.cancel(by, reason);
            movingPaymentService.refundExcess(request.getId(), 0, reason);
            return List.of(reserved.getPartnerId());
        }
        if (!request.isOpen()) {
            throw new BaseException(ResponseCode.INVALID_QUOTE_STATUS);
        }
        request.cancel(by, reason);
        return closeAwaiting(quotes);
    }

    public PartnerQuote completeMoving(QuoteRequest request, List<PartnerQuote> quotes) {
        if (!request.isReserved()) {
            throw new BaseException(ResponseCode.INVALID_QUOTE_STATUS);
        }
        requireMovingDay(request);
        PartnerQuote reserved = getReserved(quotes);
        // 고객이 동의하지 않은 변경 금액은 적용하지 않는다.
        reserved.answerProposal(false);
        List<MovingPayment> payments = movingPaymentService.getPaidInFull(request.getId(), reserved.getPrice());
        reserved.updateStatus(PartnerQuoteStatus.COMPLETED);
        request.complete();
        settlementService.create(reserved, payments, request.getCompletedAt().toLocalDate());
        return reserved;
    }

    public void proposePrice(PartnerQuote quote, long price, String reason) {
        requireStatus(quote, PartnerQuoteStatus.SELECTED);
        if (quote.getPrice() == price) {
            throw new BaseException(ResponseCode.INVALID_METHOD_ARGUMENT);
        }
        quote.proposePrice(price, reason);
    }

    public PartnerQuote answerPriceChange(QuoteRequest request, boolean accepted, long price) {
        if (!request.isReserved()) {
            throw new BaseException(ResponseCode.INVALID_QUOTE_STATUS);
        }
        PartnerQuote reserved = getReserved(getQuotes(request.getId()));
        if (reserved.getProposedPrice() == null || reserved.getProposedPrice() != price) {
            throw new BaseException(ResponseCode.QUOTE_PRICE_CHANGED);
        }
        reserved.answerProposal(accepted);
        movingPaymentService.refundExcess(request.getId(), reserved.getPrice(), "이사 비용 변경");
        return reserved;
    }

    public void validateNoReservation(Long userId) {
        if (quoteRequestRepository.existsByCustomerIdAndStatus(userId, QuoteRequestStatus.RESERVED)
                || partnerQuoteRepository.existsByPartnerIdAndStatus(userId, PartnerQuoteStatus.SELECTED)) {
            throw new BaseException(ResponseCode.ACTIVE_RESERVATION);
        }
    }

    public List<Long> getOpenRequestIds(Long customerId) {
        return quoteRequestRepository.findIdsByCustomerIdAndStatus(customerId, QuoteRequestStatus.OPEN);
    }

    public void closeByPartner(Long partnerId) {
        partnerQuoteRepository.closeByPartner(partnerId, AWAITING_CHOICE, PartnerQuoteStatus.CLOSED);
    }

    private static List<Long> closeAwaiting(List<PartnerQuote> quotes) {
        List<PartnerQuote> awaiting = quotes.stream().filter(PartnerQuote::isAwaitingChoice).toList();
        List<Long> senders = awaiting.stream()
                .filter(quote -> quote.getStatus() == PartnerQuoteStatus.SENT)
                .map(PartnerQuote::getPartnerId)
                .toList();
        awaiting.forEach(quote -> quote.updateStatus(PartnerQuoteStatus.CLOSED));
        return senders;
    }

    private static PartnerQuote getReserved(List<PartnerQuote> quotes) {
        return quotes.stream().filter(quote -> quote.getStatus() == PartnerQuoteStatus.SELECTED).findFirst()
                .orElseThrow(() -> new BaseException(ResponseCode.INVALID_QUOTE_STATUS));
    }

    private static void requireStatus(PartnerQuote quote, PartnerQuoteStatus status) {
        if (quote.getStatus() != status) {
            throw new BaseException(ResponseCode.INVALID_QUOTE_STATUS);
        }
    }

    private static void requireMovingDay(QuoteRequest request) {
        if (LocalDate.now().isBefore(request.getMovingDate())) {
            throw new BaseException(ResponseCode.MOVING_NOT_STARTED);
        }
    }

    private static boolean isBeforeDeadline(QuoteRequest request) {
        return request.isOpen() && LocalDateTime.now().isBefore(request.getExpiresAt());
    }

    // 고객이 아직 업체를 고르지 않았고 업체도 견적을 보낼 수 있거나 보낸 상태인지
    private static boolean isUndecided(PartnerQuote quote) {
        boolean sendable = quote.isAwaitingChoice() || quote.getStatus() == PartnerQuoteStatus.DECLINED;
        return sendable && quote.getQuoteRequest().isOpen();
    }

    private static int requiredCapacityKg(Estimate estimate) {
        long total = estimate.getEstimateItems().stream()
                .filter(item -> item.getType() != null && item.getQuantity() != null && item.getQuantity() > 0)
                .mapToLong(QuoteService::capacityKg)
                .sum();
        return (int) Math.min(total, Integer.MAX_VALUE);
    }

    private static long capacityKg(EstimateItem item) {
        return (long) item.getType().getCapacityKg() * item.getQuantity();
    }

    // 예약 전에는 업체에 번지를 보여주지 않는다. "서울 강남구 테헤란로 123"은 "서울 강남구 테헤란로"가 된다.
    private static String area(LocationDetail location) {
        if (location == null || location.getAddress() == null || location.getAddress().isBlank()) {
            throw new BaseException(ResponseCode.INCOMPLETE_ESTIMATE);
        }
        return Arrays.stream(location.getAddress().strip().split("\\s+"))
                .limit(AREA_PARTS)
                .takeWhile(part -> !Character.isDigit(part.charAt(0)))
                .map(part -> ATTACHED_NUMBER.matcher(part).replaceFirst(""))
                .collect(Collectors.joining(" "));
    }
}
