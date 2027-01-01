package kr.co.isajjim.domains.quote;

import kr.co.isajjim.domains.user.application.request.PartnerServiceInfoRequest;
import kr.co.isajjim.domains.user.application.usecase.PartnerServiceInfoUseCase;
import kr.co.isajjim.domains.chat.application.dto.request.ChatMessageRequest;
import kr.co.isajjim.domains.chat.application.dto.request.ChatReportRequest;
import kr.co.isajjim.domains.chat.application.dto.response.ChatRoomResponse;
import kr.co.isajjim.domains.chat.application.usecase.ChatReportUseCase;
import kr.co.isajjim.domains.chat.application.usecase.ChatUseCase;
import kr.co.isajjim.domains.chat.domain.constant.ChatRole;
import kr.co.isajjim.domains.chat.domain.constant.MessageType;
import kr.co.isajjim.domains.chat.domain.constant.ReportReason;
import kr.co.isajjim.domains.chat.domain.constant.ReportStatus;
import kr.co.isajjim.domains.chat.domain.event.ChatMessageSent;
import kr.co.isajjim.domains.chat.domain.service.ChatReportService;
import kr.co.isajjim.domains.chat.domain.service.ChatService;
import kr.co.isajjim.domains.chat.domain.service.DeviceTokenService;
import kr.co.isajjim.domains.estimate.application.request.EstimateItemUpdateRequest;
import kr.co.isajjim.domains.estimate.application.usecase.EstimateUseCase;
import kr.co.isajjim.domains.estimate.domain.constant.AIStatus;
import kr.co.isajjim.domains.estimate.domain.service.EstimateAnalysisService;
import kr.co.isajjim.domains.estimate.domain.service.EstimateNotificationService;
import kr.co.isajjim.domains.estimate.domain.service.EstimateService;
import kr.co.isajjim.domains.estimate.persistence.entity.Estimate;
import kr.co.isajjim.domains.estimate.persistence.entity.EstimateItem;
import kr.co.isajjim.domains.estimate.persistence.entity.ItemCategory;
import kr.co.isajjim.domains.estimate.persistence.entity.ItemType;
import kr.co.isajjim.domains.estimate.persistence.entity.LocationDetail;
import kr.co.isajjim.domains.estimate.persistence.repository.EstimateRepository;
import kr.co.isajjim.domains.furniture.domain.service.FurnitureService;
import kr.co.isajjim.domains.image.persistence.entity.Image;
import kr.co.isajjim.domains.notification.domain.constant.NotificationTarget;
import kr.co.isajjim.domains.notification.domain.service.NotificationService;
import kr.co.isajjim.domains.quote.application.request.CustomerQuoteCancelRequest;
import kr.co.isajjim.domains.quote.application.request.PartnerQuoteSendRequest;
import kr.co.isajjim.domains.quote.application.request.PriceChangeAnswerRequest;
import kr.co.isajjim.domains.quote.application.request.PriceChangeRequest;
import kr.co.isajjim.domains.quote.application.request.QuoteCancelRequest;
import kr.co.isajjim.domains.quote.application.request.QuoteSelectRequest;
import kr.co.isajjim.domains.quote.application.response.CustomerQuoteResponse;
import kr.co.isajjim.domains.quote.application.response.PartnerQuoteRequestResponse;
import kr.co.isajjim.domains.quote.application.response.QuoteRequestResponse;
import kr.co.isajjim.domains.quote.application.usecase.CustomerQuoteUseCase;
import kr.co.isajjim.domains.quote.application.usecase.PartnerQuoteUseCase;
import kr.co.isajjim.domains.quote.domain.constant.CanceledBy;
import kr.co.isajjim.domains.quote.domain.constant.PartnerQuoteStatus;
import kr.co.isajjim.domains.quote.domain.constant.QuoteNotificationType;
import kr.co.isajjim.domains.quote.domain.constant.QuoteRequestStatus;
import kr.co.isajjim.domains.quote.domain.event.QuoteNotificationEvent;
import kr.co.isajjim.domains.quote.domain.service.PartnerMatchingService;
import kr.co.isajjim.domains.payment.domain.service.FeePolicy;
import kr.co.isajjim.domains.payment.domain.service.MovingPaymentService;
import kr.co.isajjim.domains.payment.domain.service.SettlementService;
import kr.co.isajjim.domains.quote.domain.service.QuoteClosingService;
import kr.co.isajjim.domains.quote.domain.service.QuoteNotifier;
import kr.co.isajjim.domains.quote.domain.service.QuoteService;
import kr.co.isajjim.domains.quote.persistence.repository.PartnerQuoteRepository;
import kr.co.isajjim.domains.quote.persistence.repository.QuoteRequestRepository;
import kr.co.isajjim.domains.refreshtoken.domain.service.RefreshTokenService;
import kr.co.isajjim.domains.user.application.request.PartnerApprovalRequest;
import kr.co.isajjim.domains.user.application.usecase.AdminPartnerUseCase;
import kr.co.isajjim.domains.user.application.usecase.UserWithdrawalUseCase;
import kr.co.isajjim.domains.user.domain.constant.ApprovalStatus;
import kr.co.isajjim.domains.user.domain.constant.MovingScale;
import kr.co.isajjim.domains.user.domain.constant.ServiceRegion;
import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.domain.service.PartnerProfileService;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.entity.PartnerProfile;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.domains.user.persistence.repository.PartnerProfileRepository;
import kr.co.isajjim.domains.user.persistence.repository.UserRepository;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.llm.LlmProvider;
import kr.co.isajjim.global.security.constant.SocialProvider;
import kr.co.isajjim.global.sse.SseProvider;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import kr.co.isajjim.global.security.client.apple.AppleAuthClient;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@DataJpaTest(showSql = false)
@ActiveProfiles("test")
@RecordApplicationEvents
@Import({CustomerQuoteUseCase.class, PartnerQuoteUseCase.class, QuoteService.class, QuoteNotifier.class, QuoteClosingService.class,
        MovingPaymentService.class, SettlementService.class, FeePolicy.class, PartnerMatchingService.class,
        EstimateUseCase.class, EstimateService.class, PartnerProfileService.class, UserService.class,
        AdminPartnerUseCase.class, PartnerServiceInfoUseCase.class, UserWithdrawalUseCase.class, NotificationService.class, DeviceTokenService.class,
        ChatUseCase.class, ChatReportUseCase.class, ChatReportService.class, ChatService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class QuoteWorkflowTest {

    private static final String PHOTO = "https://example.org/room/1/photo.jpg";
    private static final LocalDate MOVING_DATE = LocalDate.now().plusDays(30);
    private static final PageRequest PAGE = PageRequest.of(0, 20);

    @Autowired private CustomerQuoteUseCase customers;
    @Autowired private PartnerQuoteUseCase partners;
    @Autowired private ChatUseCase chats;
    @Autowired private ChatService chatService;
    @Autowired private ChatReportUseCase reports;
    @Autowired private EstimateUseCase estimateUseCase;
    @Autowired private AdminPartnerUseCase admin;
    @Autowired private PartnerServiceInfoUseCase serviceInfo;
    @Autowired private UserWithdrawalUseCase withdrawal;
    @Autowired private UserRepository users;
    @Autowired private PartnerProfileRepository profiles;
    @Autowired private EstimateRepository estimates;
    @Autowired private QuoteRequestRepository requests;
    @Autowired private PartnerQuoteRepository quotes;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private TransactionTemplate transactions;
    @Autowired private ApplicationEvents events;
    @MockitoBean private EstimateNotificationService estimateNotifications;
    @MockitoBean private AppleAuthClient apple;
    @MockitoBean private EstimateAnalysisService analysis;
    @MockitoBean private FurnitureService furniture;
    @MockitoBean private LlmProvider llm;
    @MockitoBean private S3Service s3;
    @MockitoBean private SseProvider sse;
    @MockitoBean private RefreshTokenService sessions;
    @MockitoBean private RestTemplate http;

    private Long customer;

    @BeforeEach
    void setUp() {
        quotes.deleteAll();
        requests.deleteAll();
        profiles.deleteAll();
        customer = createUser("고객");
    }

    @DisplayName("요청부터 견적, 선택, 금액 변경, 완료까지 이어지고 단계마다 알림이 나간다.")
    @Test
    void completesTheWholeMove() {
        Long chosen = createPartner("고른 업체");
        Long other = createPartner("다른 업체");
        Long estimateId = createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1);

        Long id = customers.create(estimateId, customer).quoteRequestId();
        partners.send(id, chosen, new PartnerQuoteSendRequest(400_000L, "포장 포함"));
        partners.send(id, other, new PartnerQuoteSendRequest(450_000L, null));
        QuoteRequestResponse compared = customers.get(id, customer);
        assertThat(compared.quotes()).extracting("companyName").containsExactly("고른 업체", "다른 업체");
        assertThat(compared.quotes()).extracting("contactPhone").containsOnlyNulls();

        QuoteRequestResponse reserved = customers.select(id, customer, select(compared, chosen, 400_000L));
        assertThat(reserved.status()).isEqualTo(QuoteRequestStatus.RESERVED);
        assertThat(reserved.quotes()).singleElement().satisfies(quote -> {
            assertThat(quote.partnerId()).isEqualTo(chosen);
            assertThat(quote.contactPhone()).isEqualTo("02-1234-5678");
        });
        assertThat(partners.get(id, other).request().status()).isEqualTo(PartnerQuoteStatus.CLOSED);
        assertThat(partners.getSchedule(chosen, MOVING_DATE, MOVING_DATE)).hasSize(1);
        assertThat(partners.getSchedule(chosen, MOVING_DATE.plusDays(1), MOVING_DATE.plusDays(2))).isEmpty();

        partners.proposePrice(id, chosen, new PriceChangeRequest(500_000L, "사다리차 추가"));
        assertThat(customers.get(id, customer).quotes().get(0).price()).isEqualTo(400_000L);
        assertCode(() -> customers.answerPriceChange(id, customer, new PriceChangeAnswerRequest(true, 490_000L)),
                ResponseCode.QUOTE_PRICE_CHANGED);
        QuoteRequestResponse agreed = customers.answerPriceChange(id, customer, new PriceChangeAnswerRequest(true, 500_000L));
        assertThat(agreed.quotes().get(0).price()).isEqualTo(500_000L);

        partners.proposePrice(id, chosen, new PriceChangeRequest(900_000L, "동의하지 않은 추가금"));
        assertCode(() -> customers.complete(id, customer), ResponseCode.MOVING_NOT_STARTED);
        assertCode(() -> partners.requestCompletion(id, chosen), ResponseCode.MOVING_NOT_STARTED);
        moveTo(id, LocalDate.now());
        partners.requestCompletion(id, chosen);
        QuoteRequestResponse completed = customers.complete(id, customer);
        assertThat(completed.status()).isEqualTo(QuoteRequestStatus.COMPLETED);
        assertThat(completed.completedAt()).isNotNull();
        assertThat(completed.quotes().get(0).price()).isEqualTo(500_000L);
        assertCode(() -> customers.complete(id, customer), ResponseCode.INVALID_QUOTE_STATUS);
        assertThat(partners.getList(chosen, PartnerQuoteStatus.COMPLETED, PAGE).getContent())
                .singleElement().extracting("price").isEqualTo(500_000L);

        assertThat(events.stream(QuoteNotificationEvent.class).map(QuoteNotificationEvent::type)).containsExactly(
                QuoteNotificationType.REQUEST_RECEIVED, QuoteNotificationType.QUOTE_SENT, QuoteNotificationType.QUOTE_SENT,
                QuoteNotificationType.QUOTE_SELECTED, QuoteNotificationType.QUOTE_NOT_SELECTED,
                QuoteNotificationType.PRICE_CHANGE_PROPOSED, QuoteNotificationType.PRICE_CHANGE_ANSWERED,
                QuoteNotificationType.PRICE_CHANGE_PROPOSED, QuoteNotificationType.COMPLETION_REQUESTED,
                QuoteNotificationType.MOVING_COMPLETED);
    }

    @DisplayName("집 사진의 서명 주소는 요청을 받은 승인 업체가 견적서를 볼 수 있는 동안에만 발급한다.")
    @Test
    void signsRoomPhotosOnlyForPartnersAllowedToSeeThem() {
        when(s3.generateRoomPhotoReadUrl(PHOTO)).thenReturn(PHOTO + "?signed");
        Long partner = createPartner("업체");
        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        Long stranger = createPartner("요청받지 않은 업체");

        assertThat(partners.get(id, partner).estimate().images())
                .singleElement().extracting("imageUrl").isEqualTo(PHOTO + "?signed");
        clearInvocations(s3);
        assertThatThrownBy(() -> partners.get(id, stranger)).isInstanceOf(BaseException.class);
        partners.send(id, partner, new PartnerQuoteSendRequest(400_000L, null));
        customers.select(id, customer, select(customers.get(id, customer), partner, 400_000L));
        verifyNoInteractions(s3);
        assertThat(partners.get(id, partner).estimate().images())
                .singleElement().extracting("imageUrl").isEqualTo(PHOTO + "?signed");

        partners.cancelReservation(id, partner, new QuoteCancelRequest("차량 고장"));
        clearInvocations(s3);
        assertThat(partners.get(id, partner).estimate()).isNull();
        Long profileId = profiles.findByUser_Id(partner).orElseThrow().getId();
        admin.decide(profileId, new PartnerApprovalRequest(ApprovalStatus.REJECTED, "서류 만료"));
        assertCode(() -> partners.get(id, partner), ResponseCode.FORBIDDEN);
        verifyNoInteractions(s3);
    }

    @DisplayName("규모, 지역, 트럭이 맞고 승인됐고 그날 쉬지 않는 업체에만 요청이 간다.")
    @Test
    void requestsOnlyMatchingPartners() {
        Long matching = createPartner("맞는 업체");
        createPartner("소형 전용", Set.of(MovingScale.SMALL), Set.of(ServiceRegion.JEJU), 9, "제주", true);
        createPartner("다른 지역", scales(), Set.of(ServiceRegion.SEOUL), 9, "서울", true);
        close(createPartner("그 요일에 쉬는 업체"), Set.of(MOVING_DATE.plusDays(1).getDayOfWeek()), Set.of());
        close(createPartner("그날 임시로 쉬는 업체"), Set.of(), Set.of(MOVING_DATE));
        Long restingOtherDays = createPartner("다른 날 쉬는 업체");
        close(restingOtherDays, Set.of(MOVING_DATE.getDayOfWeek()), Set.of(MOVING_DATE.plusDays(1)));
        createPartner("트럭 부족", scales(), Set.of(ServiceRegion.JEJU), 2, "제주", true);
        createPartner("승인 전", scales(), Set.of(ServiceRegion.JEJU), 9, "제주", false);

        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 3), customer).quoteRequestId();

        assertThat(quotes.findByQuoteRequest_IdOrderById(id)).extracting("partnerId")
                .containsExactly(matching, restingOtherDays);
        assertThat(requests.findById(id).orElseThrow().getMovingScale()).isEqualTo(MovingScale.FAMILY);
    }

    @DisplayName("도착 지역도 다니는 업체, 같은 시 업체, 최근 요청이 적은 업체 순으로 최대 20곳을 고른다.")
    @Test
    void ranksPartnersAndLimitsRecipients() {
        List<Long> others = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            others.add(createPartner("먼 업체" + i, scales(), Set.of(ServiceRegion.JEJU), 9, "제주 서귀포시 1", true));
        }
        Long sameCity = createPartner("같은 시", scales(), Set.of(ServiceRegion.JEJU), 9, "제주특별자치도 제주시 1", true);
        Long bothRegions = createPartner("양쪽 지역", scales(), Set.of(ServiceRegion.JEJU, ServiceRegion.BUSAN), 9,
                "부산 해운대구 1", true);

        Long first = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        assertThat(quotes.findByQuoteRequest_IdOrderById(first)).hasSize(20).extracting("partnerId")
                .startsWith(bothRegions, sameCity).endsWith(others.get(17)).doesNotContain(others.get(18), others.get(19));

        Long second = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        assertThat(quotes.findByQuoteRequest_IdOrderById(second)).extracting("partnerId")
                .startsWith(bothRegions, sameCity, others.get(18), others.get(19));
    }

    @DisplayName("견적에 나온 크기 이상의 트럭을 대수만큼 가진 업체에만 요청이 간다.")
    @Test
    void requestsPartnersWithLargeEnoughTrucks() {
        createPartner("1톤만 아홉 대");
        createPartnerWithTrucks("2.5톤과 1톤", 9, 1, 0);
        Long twoMedium = createPartnerWithTrucks("2.5톤 두 대", 0, 2, 0);
        Long mediumAndLarge = createPartnerWithTrucks("2.5톤과 5톤", 0, 1, 1);

        Long medium = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_2_5_TON, 2), customer).quoteRequestId();
        Long large = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_5_TON, 1), customer).quoteRequestId();

        assertThat(quotes.findByQuoteRequest_IdOrderById(medium)).extracting("partnerId")
                .containsExactly(twoMedium, mediumAndLarge);
        assertThat(quotes.findByQuoteRequest_IdOrderById(large)).extracting("partnerId").containsExactly(mediumAndLarge);
    }

    @DisplayName("견적을 받은 뒤 업체가 트럭을 줄이면 고객에게 알리고, 견적을 보내거나 고를 수 없다.")
    @Test
    void rejectsPartnerWhoseTrucksBecameTooSmall() {
        Long partner = createPartnerWithTrucks("5톤 한 대", 0, 0, 1);
        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_5_TON, 1), customer).quoteRequestId();
        partners.send(id, partner, new PartnerQuoteSendRequest(900_000L, null));
        events.clear();
        changeTrucks(partner, 9, 0, 0);

        assertThat(events.stream(QuoteNotificationEvent.class)).singleElement()
                .extracting("type").isEqualTo(QuoteNotificationType.QUOTE_UNAVAILABLE);
        PartnerQuoteRequestResponse request = partners.get(id, partner).request();
        assertThat(request.shortOfTrucks()).isTrue();
        assertThat(request.canSendQuote()).isFalse();
        assertCode(() -> partners.send(id, partner, new PartnerQuoteSendRequest(800_000L, null)), ResponseCode.NOT_ENOUGH_TRUCKS);
        QuoteRequestResponse shown = customers.get(id, customer);
        assertThat(shown.quotes()).extracting(CustomerQuoteResponse::dayBooked).containsExactly(true);
        assertCode(() -> customers.select(id, customer, select(shown, partner, 900_000L)), ResponseCode.PARTNER_FULLY_BOOKED);
    }

    @DisplayName("견적은 이사 이틀 전까지 요청할 수 있고, 업체는 항상 24시간 안에 답할 수 있다.")
    @Test
    void requiresTwoDaysNotice() {
        createPartner("가 이사");
        LocalDate today = LocalDate.now();
        assertCode(() -> customers.create(createEstimate(customer, today.plusDays(1), ItemType.TRUCK_1_TON, 1), customer),
                ResponseCode.INVALID_MOVING_DATE);

        LocalDateTime before = LocalDateTime.now();
        QuoteRequestResponse request = customers.create(
                createEstimate(customer, today.plusDays(2), ItemType.TRUCK_1_TON, 1), customer);

        assertThat(request.expiresAt()).isAfterOrEqualTo(before.plusHours(24)).isBefore(request.movingDate().atStartOfDay());
    }

    @DisplayName("받은 요청의 날을 쉬는 날로 바꾸면 견적을 보내거나 고를 수 없고 고객에게 알리며, 휴무를 풀면 되돌아온다.")
    @Test
    void stopsQuotesOnClosedDay() {
        Long partner = createPartner("가 이사");
        Long sent = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        Long received = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        partners.send(sent, partner, new PartnerQuoteSendRequest(400_000L, null));
        events.clear();

        serviceInfo.update(partner, closedOn(Set.of(MOVING_DATE)));
        serviceInfo.update(partner, closedOn(Set.of(MOVING_DATE, MOVING_DATE.plusDays(1))));

        assertThat(events.stream(QuoteNotificationEvent.class)).singleElement().satisfies(event -> {
            assertThat(event.type()).isEqualTo(QuoteNotificationType.QUOTE_UNAVAILABLE);
            assertThat(event.recipientIds()).containsExactly(customer);
            assertThat(event.quoteRequestId()).isEqualTo(sent);
        });
        PartnerQuoteRequestResponse closed = partners.get(received, partner).request();
        assertThat(closed.dayClosed()).isTrue();
        assertThat(closed.dayBooked()).isFalse();
        assertThat(closed.canSendQuote()).isFalse();
        assertCode(() -> partners.send(received, partner, new PartnerQuoteSendRequest(400_000L, null)), ResponseCode.DAY_CLOSED);
        QuoteRequestResponse shown = customers.get(sent, customer);
        assertThat(shown.quotes()).extracting(CustomerQuoteResponse::dayBooked).containsExactly(true);
        assertCode(() -> customers.select(sent, customer, select(shown, partner, 400_000L)), ResponseCode.PARTNER_FULLY_BOOKED);

        serviceInfo.update(partner, closedOn(Set.of()));

        customers.select(sent, customer, select(customers.get(sent, customer), partner, 400_000L));
    }

    @DisplayName("예약된 날은 임시 휴무일로 지정할 수 없고, 쉬는 요일을 바꿔도 예약은 유지된다.")
    @Test
    void keepsReservationWhenPartnerChangesDaysOff() {
        Long partner = createPartner("가 이사");
        Long id = reserve(partner);

        assertCode(() -> serviceInfo.update(partner, closedOn(Set.of(MOVING_DATE))), ResponseCode.RESERVED_CLOSED_DATE);
        serviceInfo.update(partner, new PartnerServiceInfoRequest(Set.of(ServiceRegion.JEJU), 9, 0, 0,
                Set.of(MOVING_DATE.plusDays(1).getDayOfWeek()), null));

        assertThat(partners.get(id, partner).request().status()).isEqualTo(PartnerQuoteStatus.SELECTED);
        assertThat(partners.getSchedule(partner, MOVING_DATE, MOVING_DATE)).hasSize(1);
    }

    @DisplayName("예약이 있는 날에는 트럭이 남아도 그 업체에 요청이 가지 않는다.")
    @Test
    void excludesPartnersBookedThatDay() {
        Long partner = createPartner("트럭 아홉 대");
        reserve(partner);
        Long sameDay = createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1);
        assertCode(() -> customers.create(sameDay, customer), ResponseCode.NO_MATCHING_PARTNER);
        assertThat(requests.count()).isOne();

        Long nextDay = createEstimate(customer, MOVING_DATE.plusDays(1), ItemType.TRUCK_1_TON, 1);
        assertThat(customers.create(nextDay, customer).partnerCount()).isOne();
    }

    @DisplayName("업체가 견적을 거두면 고객 목록에서 사라지고 해당 요청에 철회 알림이 한 번 나간다.")
    @Test
    void notifiesCustomerWhenQuoteIsWithdrawn() {
        Long partner = createPartner("가 이사");
        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        partners.send(id, partner, new PartnerQuoteSendRequest(400_000L, null));
        assertThat(customers.get(id, customer).quotes()).hasSize(1);
        events.clear();

        partners.withdraw(id, partner);

        assertThat(customers.get(id, customer).quotes()).isEmpty();
        assertThat(events.stream(QuoteNotificationEvent.class)).singleElement().satisfies(event -> {
            assertThat(event.type()).isEqualTo(QuoteNotificationType.QUOTE_WITHDRAWN);
            assertThat(event.type().getTarget()).isEqualTo(NotificationTarget.CUSTOMER);
            assertThat(event.recipientIds()).containsExactly(customer);
            assertThat(event.quoteRequestId()).isEqualTo(id);
            assertThat(event.body()).contains("가 이사");
        });
    }

    @DisplayName("다른 고객이 같은 날 예약하면 그날 해당 업체의 견적을 받은 고객에게만 한 번 알린다.")
    @Test
    void notifiesCustomerWhenPartnerIsBookedThatDay() {
        Long partner = createPartner("가 이사");
        Long other = createUser("다른 고객");
        Long sent = customers.create(createEstimate(other, MOVING_DATE, ItemType.TRUCK_1_TON, 1), other).quoteRequestId();
        Long nextDay = customers.create(createEstimate(other, MOVING_DATE.plusDays(1), ItemType.TRUCK_1_TON, 1), other).quoteRequestId();
        customers.create(createEstimate(other, MOVING_DATE, ItemType.TRUCK_1_TON, 1), other);
        partners.send(sent, partner, new PartnerQuoteSendRequest(400_000L, null));
        partners.send(nextDay, partner, new PartnerQuoteSendRequest(400_000L, null));
        events.clear();

        reserve(partner);

        assertThat(customers.get(sent, other).quotes()).extracting(CustomerQuoteResponse::dayBooked).containsExactly(true);
        assertThat(customers.get(nextDay, other).quotes()).extracting(CustomerQuoteResponse::dayBooked).containsExactly(false);
        assertThat(events.stream(QuoteNotificationEvent.class)
                .filter(event -> event.type().getTarget() == NotificationTarget.CUSTOMER)
                .filter(event -> event.type() != QuoteNotificationType.QUOTE_SENT)).singleElement().satisfies(event -> {
            assertThat(event.type()).isEqualTo(QuoteNotificationType.QUOTE_UNAVAILABLE);
            assertThat(event.recipientIds()).containsExactly(other);
            assertThat(event.quoteRequestId()).isEqualTo(sent);
            assertThat(event.body()).contains("가 이사");
        });

        // 이미 고를 수 없다고 알린 견적은 그날을 쉬는 요일로 바꿔도 다시 알리지 않는다.
        events.clear();
        serviceInfo.update(partner, new PartnerServiceInfoRequest(Set.of(ServiceRegion.JEJU), 9, 0, 0,
                Set.of(MOVING_DATE.plusDays(1).getDayOfWeek()), null));
        assertThat(events.stream(QuoteNotificationEvent.class)).isEmpty();
    }

    @DisplayName("보낸 견적이 있는 요청을 넘기거나 업체가 탈퇴하거나 승인이 취소되면 고객에게 알린다.")
    @Test
    void notifiesCustomerWhenSentQuoteDisappears() {
        Long declining = createPartner("넘긴 업체");
        Long leaving = createPartner("탈퇴한 업체");
        Long revoked = createPartner("승인 취소된 업체");
        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        for (Long partner : List.of(declining, leaving, revoked)) {
            partners.send(id, partner, new PartnerQuoteSendRequest(400_000L, null));
        }
        events.clear();

        partners.decline(id, declining);
        withdrawal.withdraw(leaving);
        admin.delete(profiles.findByUser_Id(revoked).orElseThrow().getId());

        assertThat(customers.get(id, customer).quotes()).isEmpty();
        assertThat(events.stream(QuoteNotificationEvent.class)
                .filter(event -> event.type() == QuoteNotificationType.QUOTE_WITHDRAWN))
                .hasSize(3).allSatisfy(event -> assertThat(event.recipientIds()).containsExactly(customer));
    }

    @DisplayName("같은 날 다른 이사가 예약되면 견적을 보내거나 고칠 수 없고, 예약이 취소되면 다시 할 수 있다.")
    @Test
    void stopsQuotesOnBookedDay() {
        Long partner = createPartner("업체");
        Long sent = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        Long received = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        Long nextDay = customers.create(createEstimate(customer, MOVING_DATE.plusDays(1), ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        partners.send(sent, partner, new PartnerQuoteSendRequest(400_000L, null));
        Long reserved = reserve(partner);

        for (Long id : List.of(sent, received)) {
            var request = partners.get(id, partner).request();
            assertThat(request.dayBooked()).isTrue();
            assertThat(request.canSendQuote()).isFalse();
            assertCode(() -> partners.send(id, partner, new PartnerQuoteSendRequest(410_000L, null)), ResponseCode.DAY_ALREADY_BOOKED);
        }
        assertThat(partners.getList(partner, null, PAGE).getContent()).filteredOn("dayBooked", true)
                .extracting("quoteRequestId").containsExactlyInAnyOrder(sent, received);
        assertThat(partners.get(reserved, partner).request().dayBooked()).isFalse();
        assertCode(() -> customers.select(sent, customer, select(customers.get(sent, customer), partner, 400_000L)),
                ResponseCode.PARTNER_FULLY_BOOKED);
        partners.send(nextDay, partner, new PartnerQuoteSendRequest(400_000L, null));

        partners.cancelReservation(reserved, partner, new QuoteCancelRequest("차량 고장"));
        assertThat(partners.send(received, partner, new PartnerQuoteSendRequest(410_000L, null)).dayBooked()).isFalse();
    }

    @DisplayName("동시에 견적을 보내도 다섯 개까지만 받고, 하나를 거두면 다시 한 자리가 생긴다.")
    @Test
    void acceptsAtMostFiveQuotesConcurrently() throws Exception {
        List<Long> partnerIds = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            partnerIds.add(createPartner("업체" + i));
        }
        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        var barrier = new CyclicBarrier(8);
        List<ResponseCode> results = new ArrayList<>();
        var pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<ResponseCode>> futures = partnerIds.stream().map(partnerId -> pool.submit((Callable<ResponseCode>) () -> {
                barrier.await(5, TimeUnit.SECONDS);
                try {
                    partners.send(id, partnerId, new PartnerQuoteSendRequest(400_000L, null));
                    return ResponseCode.OK;
                } catch (BaseException e) {
                    return e.getResponseCode();
                }
            })).toList();
            for (var future : futures) {
                results.add(future.get(20, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(results).filteredOn(ResponseCode.OK::equals).hasSize(5);
        assertThat(results).filteredOn(ResponseCode.QUOTE_CLOSED::equals).hasSize(3);
        QuoteRequestResponse full = customers.get(id, customer);
        assertThat(full.quotes()).hasSize(5);
        assertThat(full.acceptingQuotes()).isFalse();

        Long sender = full.quotes().get(0).partnerId();
        assertThat(partners.send(id, sender, new PartnerQuoteSendRequest(390_000L, null)).price()).isEqualTo(390_000L);
        Long waiting = partnerIds.get(results.indexOf(ResponseCode.QUOTE_CLOSED));
        partners.withdraw(id, sender);
        assertThat(partners.get(id, waiting).request().canSendQuote()).isTrue();
        partners.send(id, waiting, new PartnerQuoteSendRequest(410_000L, null));
        assertThat(customers.get(id, customer).quotes()).hasSize(5);
    }

    @DisplayName("견적을 보낸 업체가 그날 다른 이사를 예약하면 그 견적은 고를 수 없다고 알리고 다섯 개에 세지 않는다.")
    @Test
    void doesNotCountQuotesOfPartnersBookedThatDay() {
        List<Long> partnerIds = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            partnerIds.add(createPartner("업체" + i));
        }
        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        partnerIds.subList(0, 5).forEach(partner -> partners.send(id, partner, new PartnerQuoteSendRequest(400_000L, null)));
        Long booked = partnerIds.get(0);
        Long sixth = partnerIds.get(5);
        Long seventh = partnerIds.get(6);
        assertThat(customers.get(id, customer).acceptingQuotes()).isFalse();
        assertCode(() -> partners.send(id, sixth, new PartnerQuoteSendRequest(400_000L, null)), ResponseCode.QUOTE_CLOSED);

        Long reserved = reserve(booked);
        QuoteRequestResponse opened = customers.get(id, customer);
        assertThat(opened.acceptingQuotes()).isTrue();
        assertThat(opened.quotes()).filteredOn(CustomerQuoteResponse::dayBooked)
                .extracting(CustomerQuoteResponse::partnerId).containsExactly(booked);
        assertThat(customers.getList(customer, null, PAGE).getContent())
                .filteredOn(request -> request.quoteRequestId().equals(id)).containsExactly(opened);
        assertThat(customers.get(reserved, customer).quotes()).noneMatch(CustomerQuoteResponse::dayBooked);
        assertThat(partners.getList(sixth, null, PAGE).getContent())
                .filteredOn(request -> request.quoteRequestId().equals(id)).allMatch(PartnerQuoteRequestResponse::canSendQuote);

        partners.send(id, sixth, new PartnerQuoteSendRequest(410_000L, null));
        assertThat(customers.get(id, customer).acceptingQuotes()).isFalse();

        // 예약이 취소되면 고를 수 있는 견적이 여섯 개가 되지만 새 견적은 더 받지 않는다.
        partners.cancelReservation(reserved, booked, new QuoteCancelRequest("차량 고장"));
        QuoteRequestResponse revived = customers.get(id, customer);
        assertThat(revived.quotes()).hasSize(6).noneMatch(CustomerQuoteResponse::dayBooked);
        assertThat(revived.acceptingQuotes()).isFalse();
        assertCode(() -> partners.send(id, seventh, new PartnerQuoteSendRequest(400_000L, null)), ResponseCode.QUOTE_CLOSED);
        customers.select(id, customer, select(revived, booked, 400_000L));
    }

    @DisplayName("기한이 지나면 견적을 보내거나 고칠 수 없지만 고객은 받은 견적을 고를 수 있다.")
    @Test
    void stopsQuotesAfterDeadline() {
        Long sent = createPartner("보낸 업체");
        Long late = createPartner("늦은 업체");
        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        partners.send(id, sent, new PartnerQuoteSendRequest(400_000L, null));
        jdbc.update("update quote_request set expires_at = ? where quote_request_id = ?", LocalDate.now().minusDays(1).atStartOfDay(), id);

        assertCode(() -> partners.send(id, late, new PartnerQuoteSendRequest(300_000L, null)), ResponseCode.QUOTE_CLOSED);
        assertCode(() -> partners.send(id, sent, new PartnerQuoteSendRequest(900_000L, null)), ResponseCode.QUOTE_CLOSED);
        QuoteRequestResponse closed = customers.get(id, customer);
        assertThat(customers.select(id, customer, select(closed, sent, 400_000L)).status()).isEqualTo(QuoteRequestStatus.RESERVED);
    }

    @DisplayName("고객이 본 금액과 다르거나 승인이 취소된 업체는 선택할 수 없다.")
    @Test
    void rejectsStalePriceAndRevokedPartner() {
        Long partner = createPartner("업체");
        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        partners.send(id, partner, new PartnerQuoteSendRequest(400_000L, null));
        QuoteRequestResponse seen = customers.get(id, customer);
        partners.send(id, partner, new PartnerQuoteSendRequest(600_000L, null));
        assertCode(() -> customers.select(id, customer, select(seen, partner, 400_000L)), ResponseCode.QUOTE_PRICE_CHANGED);

        Long profileId = profiles.findByUser_Id(partner).orElseThrow().getId();
        assertThat(admin.decide(profileId, new PartnerApprovalRequest(ApprovalStatus.REJECTED, "서류 만료")).movingScales()).isNotEmpty();
        assertThat(customers.get(id, customer).quotes()).isEmpty();
        assertCode(() -> customers.select(id, customer, select(seen, partner, 600_000L)), ResponseCode.FORBIDDEN);
        assertCode(() -> partners.getList(partner, null, PAGE), ResponseCode.FORBIDDEN);
    }

    @DisplayName("정확한 주소와 고객 이름은 예약된 동안만 업체에 보이고, 남의 요청은 볼 수 없다.")
    @Test
    void hidesPersonalInformationUntilReserved() {
        Long partner = createPartner("업체");
        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();

        var before = partners.get(id, partner);
        assertThat(before.customerName()).isNull();
        assertThat(before.request().customerId()).isNull();
        assertThat(before.estimate().startLocation().address()).isEqualTo("제주특별자치도 제주시 첨단로");
        assertThat(before.estimate().startLocation().detailAddress()).isNull();
        assertThat(before.estimate().endLocation().address()).isEqualTo("부산 해운대구 센텀로");
        assertThat(before.toString()).doesNotContain("242", "101호", "고객");

        partners.send(id, partner, new PartnerQuoteSendRequest(400_000L, null));
        assertThat(partners.get(id, partner).request().customerId()).isEqualTo(customer);
        customers.select(id, customer, select(customers.get(id, customer), partner, 400_000L));
        var after = partners.get(id, partner);
        assertThat(after.customerName()).isEqualTo("고객");
        assertThat(after.estimate().startLocation().address()).isEqualTo("제주특별자치도 제주시 첨단로 242");
        assertThat(after.estimate().startLocation().detailAddress()).isEqualTo("101호");

        partners.cancelReservation(id, partner, new QuoteCancelRequest("차량 고장"));
        assertThat(partners.get(id, partner).estimate()).isNull();
        assertThat(partners.get(id, partner).customerName()).isNull();
        assertThat(customers.get(id, customer).canceledBy()).isEqualTo(CanceledBy.PARTNER);

        Long stranger = createPartner("남의 업체");
        Long anotherCustomer = createUser("다른 고객");
        assertCode(() -> partners.get(id, stranger), ResponseCode.NOT_FOUND_QUOTE_REQUEST);
        assertCode(() -> customers.get(id, anotherCustomer), ResponseCode.NOT_FOUND_QUOTE_REQUEST);
        assertCode(() -> customers.cancel(id, anotherCustomer, new CustomerQuoteCancelRequest("x", null)), ResponseCode.NOT_FOUND_QUOTE_REQUEST);
    }

    @DisplayName("요청한 견적서는 고치거나 다시 요청할 수 없고, 취소하면 둘 다 할 수 있다.")
    @Test
    void locksEstimateUntilCanceled() {
        Long partner = createPartner("업체");
        Long estimateId = createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1);
        Long id = customers.create(estimateId, customer).quoteRequestId();
        var update = new EstimateItemUpdateRequest(List.of(
                new EstimateItemUpdateRequest.ItemDetail(ItemCategory.TRUCK, ItemType.TRUCK_1_TON, 2)));

        assertCode(() -> estimateUseCase.updateItems(estimateId, update, customer), ResponseCode.ESTIMATE_LOCKED);
        assertCode(() -> customers.create(estimateId, customer), ResponseCode.DUPLICATE_QUOTE_REQUEST);
        customers.cancel(id, customer, new CustomerQuoteCancelRequest("날짜 변경", null));
        assertThat(partners.get(id, partner).request().status()).isEqualTo(PartnerQuoteStatus.CLOSED);

        estimateUseCase.updateItems(estimateId, update, customer);
        customers.create(estimateId, customer);
        assertThat(customers.getList(customer, estimateId, PAGE).getContent()).extracting("status")
                .containsExactly(QuoteRequestStatus.OPEN, QuoteRequestStatus.CANCELED);
        assertThat(customers.getList(customer, estimateId + 1, PAGE)).isEmpty();
    }

    @DisplayName("고객이 화면에서 본 상태와 다르면 취소하지 않고, 같거나 보내지 않으면 취소한다.")
    @Test
    void cancelsOnlyInTheExpectedStatus() {
        Long partner = createPartner("업체");
        var expectsOpen = new CustomerQuoteCancelRequest("마음이 바뀜", QuoteRequestStatus.OPEN);

        Long reservedId = reserve(partner);
        assertCode(() -> customers.cancel(reservedId, customer, expectsOpen), ResponseCode.INVALID_QUOTE_STATUS);
        assertThat(customers.get(reservedId, customer).status()).isEqualTo(QuoteRequestStatus.RESERVED);
        assertThat(partners.get(reservedId, partner).request().status()).isEqualTo(PartnerQuoteStatus.SELECTED);
        assertThat(events.stream(QuoteNotificationEvent.class).map(QuoteNotificationEvent::type))
                .doesNotContain(QuoteNotificationType.CANCELED_BY_CUSTOMER);
        var expectsReserved = new CustomerQuoteCancelRequest("날짜 변경", QuoteRequestStatus.RESERVED);
        assertThat(customers.cancel(reservedId, customer, expectsReserved).status()).isEqualTo(QuoteRequestStatus.CANCELED);

        Long openId = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        assertCode(() -> customers.cancel(openId, customer, expectsReserved), ResponseCode.INVALID_QUOTE_STATUS);
        assertThat(customers.cancel(openId, customer, expectsOpen).status()).isEqualTo(QuoteRequestStatus.CANCELED);

        Long legacyId = reserve(partner);
        assertThat(customers.cancel(legacyId, customer, new CustomerQuoteCancelRequest("이전 앱", null)).status())
                .isEqualTo(QuoteRequestStatus.CANCELED);
    }

    @DisplayName("다른 기기의 업체 선택이 끝나기 전에 취소를 보내도 방금 확정된 예약은 취소하지 않는다.")
    @Test
    void keepsReservationMadeWhileCancelWaits() throws Exception {
        Long partner = createPartner("업체");
        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        partners.send(id, partner, new PartnerQuoteSendRequest(400_000L, null));
        QuoteSelectRequest selection = select(customers.get(id, customer), partner, 400_000L);

        var started = new CountDownLatch(1);
        CompletableFuture<QuoteRequestResponse> cancel = transactions.execute(status -> {
            customers.select(id, customer, selection);
            var waiting = CompletableFuture.supplyAsync(() -> {
                started.countDown();
                return customers.cancel(id, customer,
                        new CustomerQuoteCancelRequest("마음이 바뀜", QuoteRequestStatus.OPEN));
            });
            assertThatCode(() -> assertThat(started.await(10, TimeUnit.SECONDS)).isTrue()).doesNotThrowAnyException();
            // 선택을 저장하기 전까지 취소는 잠금을 기다린다.
            assertThatThrownBy(() -> waiting.get(300, TimeUnit.MILLISECONDS)).isInstanceOf(TimeoutException.class);
            return waiting;
        });

        assertThatThrownBy(() -> cancel.get(10, TimeUnit.SECONDS)).cause()
                .extracting("responseCode").isEqualTo(ResponseCode.INVALID_QUOTE_STATUS);
        assertThat(customers.get(id, customer).status()).isEqualTo(QuoteRequestStatus.RESERVED);
    }

    @DisplayName("필요한 정보가 없거나, 이사가 당일이거나, 하루 한도를 넘으면 요청할 수 없다.")
    @Test
    void rejectsIncompleteEstimates() {
        createPartner("업체");
        assertCode(() -> customers.create(createEstimate(customer, null, ItemType.TRUCK_1_TON, 1), customer), ResponseCode.INCOMPLETE_ESTIMATE);
        assertCode(() -> customers.create(createEstimate(customer, MOVING_DATE, ItemType.BOX_5, 1), customer), ResponseCode.INCOMPLETE_ESTIMATE);
        assertCode(() -> customers.create(createEstimate(customer, LocalDate.now(), ItemType.TRUCK_1_TON, 1), customer), ResponseCode.INVALID_MOVING_DATE);
        Long owned = createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1);
        assertCode(() -> customers.create(owned, createUser("남")), ResponseCode.FORBIDDEN);

        for (int i = 0; i < 10; i++) {
            Long id = customers.create(owned, customer).quoteRequestId();
            customers.cancel(id, customer, new CustomerQuoteCancelRequest("다시", null));
        }
        assertCode(() -> customers.create(owned, customer), ResponseCode.DAILY_QUOTE_REQUEST_LIMIT);
    }

    @DisplayName("예약이 있으면 고객도 업체도 탈퇴할 수 없고, 없으면 진행 중인 견적을 정리하고 탈퇴한다.")
    @Test
    void withdrawalClosesQuotesButKeepsReservations() {
        Long partner = createPartner("업체");
        Long reservedId = reserve(partner);
        assertCode(() -> withdrawal.withdraw(customer), ResponseCode.ACTIVE_RESERVATION);
        assertCode(() -> withdrawal.withdraw(partner), ResponseCode.ACTIVE_RESERVATION);
        moveTo(reservedId, LocalDate.now());
        customers.complete(reservedId, customer);

        Long openId = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        partners.send(openId, partner, new PartnerQuoteSendRequest(400_000L, null));
        withdrawal.withdraw(customer);
        assertThat(users.existsById(customer)).isFalse();
        assertThat(partners.get(openId, partner).request().status()).isEqualTo(PartnerQuoteStatus.CLOSED);
        assertThat(partners.get(reservedId, partner).estimate()).isNull();

        withdrawal.withdraw(partner);
        assertThat(users.existsById(partner)).isFalse();
        assertThat(quotes.findByQuoteRequest_IdOrderById(reservedId)).singleElement()
                .extracting("companyName", "status").containsExactly("업체", PartnerQuoteStatus.COMPLETED);
    }

    @DisplayName("이사를 당일에 마쳐도 그날 다른 이사는 예약되지 않는다.")
    @Test
    void keepsTheDayBookedAfterCompletion() {
        Long partner = createPartner("업체");
        Long waiting = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        partners.send(waiting, partner, new PartnerQuoteSendRequest(400_000L, null));
        Long done = reserve(partner);
        moveTo(waiting, LocalDate.now());
        moveTo(done, LocalDate.now());
        customers.complete(done, customer);

        QuoteRequestResponse request = customers.get(waiting, customer);
        assertThat(request.quotes()).singleElement().extracting("dayBooked").isEqualTo(true);
        assertCode(() -> customers.select(waiting, customer, select(request, partner, 400_000L)), ResponseCode.PARTNER_FULLY_BOOKED);
    }

    @DisplayName("예약한 견적을 다시 고르면 업체가 안 된다고 하지 않고 이미 처리된 요청이라고 답한다.")
    @Test
    void rejectsSelectingTheReservedQuoteAgain() {
        Long partner = createPartner("업체");
        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        partners.send(id, partner, new PartnerQuoteSendRequest(400_000L, null));
        QuoteSelectRequest selection = select(customers.get(id, customer), partner, 400_000L);
        customers.select(id, customer, selection);

        assertCode(() -> customers.select(id, customer, selection), ResponseCode.INVALID_QUOTE_STATUS);
    }

    @DisplayName("여러 고객이 같은 날 한 업체를 동시에 골라도 한 명만 예약된다.")
    @Test
    void doesNotBookTheSameDayTwice() throws Exception {
        Long partner = createPartner("트럭 아홉 대");
        List<Long> customerIds = List.of(customer, createUser("고객2"), createUser("고객3"));
        var barrier = new CyclicBarrier(customerIds.size());
        var pool = Executors.newFixedThreadPool(customerIds.size());
        List<ResponseCode> results = new ArrayList<>();
        try {
            List<Future<ResponseCode>> futures = new ArrayList<>();
            List<Callable<ResponseCode>> selections = new ArrayList<>();
            for (Long customerId : customerIds) {
                Long id = customers.create(createEstimate(customerId, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customerId).quoteRequestId();
                partners.send(id, partner, new PartnerQuoteSendRequest(400_000L, null));
                QuoteSelectRequest selection = select(customers.get(id, customerId), partner, 400_000L);
                selections.add(() -> {
                    barrier.await(5, TimeUnit.SECONDS);
                    try {
                        customers.select(id, customerId, selection);
                        return ResponseCode.OK;
                    } catch (BaseException e) {
                        return e.getResponseCode();
                    }
                });
            }
            selections.forEach(selection -> futures.add(pool.submit(selection)));
            for (var future : futures) {
                results.add(future.get(20, TimeUnit.SECONDS));
            }
        } finally {
            pool.shutdownNow();
        }
        assertThat(results).containsExactlyInAnyOrder(ResponseCode.OK,
                ResponseCode.PARTNER_FULLY_BOOKED, ResponseCode.PARTNER_FULLY_BOOKED);
    }

    @DisplayName("예약된 업체의 승인이 취소되면 예약도 취소되고 고객에게 알린다.")
    @Test
    void revokingPartnerCancelsReservations() {
        Long partner = createPartner("업체");
        Long id = reserve(partner);
        events.clear();
        admin.delete(profiles.findByUser_Id(partner).orElseThrow().getId());

        QuoteRequestResponse canceled = customers.get(id, customer);
        assertThat(canceled.status()).isEqualTo(QuoteRequestStatus.CANCELED);
        assertThat(canceled.quotes()).singleElement().extracting("companyName").isEqualTo("업체");
        assertThat(events.stream(QuoteNotificationEvent.class)).singleElement().satisfies(event -> {
            assertThat(event.type()).isEqualTo(QuoteNotificationType.CANCELED_BY_PARTNER);
            assertThat(event.recipientIds()).containsExactly(customer);
        });
        withdrawal.withdraw(partner);
        assertThat(users.existsById(partner)).isFalse();
    }

    @DisplayName("번지를 띄어 쓰지 않은 주소에서도 업체에 번지를 숨긴다.")
    @ParameterizedTest
    @CsvSource({
            "서울 강남구 테헤란로123, 서울 강남구 테헤란로",
            "서울 강남구 역삼동123-4번지, 서울 강남구 역삼동",
            "서울 강남구 테헤란로23길45, 서울 강남구 테헤란로23길",
            "서울 중구 을지로3가 12, 서울 중구 을지로3가",
            "세종특별자치시 한누리대로 2130, 세종특별자치시 한누리대로",
            "경기 성남시 분당구 판교역로 1, 경기 성남시 분당구"
    })
    void hidesAttachedStreetNumbers(String address, String expected) {
        createPartner("업체", scales(), EnumSet.allOf(ServiceRegion.class), 9, "제주", true);
        Long estimateId = createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1);
        jdbc.update("update location_detail set address = ? where location_detail_id = "
                + "(select start_location_id from estimate where estimate_id = ?)", address, estimateId);

        assertThat(customers.create(estimateId, customer).startArea()).isEqualTo(expected);
    }

    @DisplayName("업체는 견적을 보낸 고객에게만 먼저 채팅할 수 있고, 채팅방에는 업체명과 견적이 보인다.")
    @Test
    void partnerChatsWithQuotedCustomers() {
        Long partner = createPartner("대화 업체");
        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        assertCode(() -> chats.getOrCreateRoom(partner, customer), ResponseCode.CHAT_REQUIRES_QUOTE);

        partners.send(id, partner, new PartnerQuoteSendRequest(400_000L, null));
        ChatRoomResponse room = chats.getOrCreateRoom(partner, customer);
        assertThat(room.myRole()).isEqualTo(ChatRole.PARTNER);
        assertThat(room.target().name()).isEqualTo("고객");
        assertThat(room.quote().quoteRequestId()).isEqualTo(id);
        assertThat(room.quote().price()).isEqualTo(400_000L);

        customers.select(id, customer, select(customers.get(id, customer), partner, 400_000L));
        ChatRoomResponse seenByCustomer = chats.getChatRoom(room.roomId(), customer);
        assertThat(seenByCustomer.myRole()).isEqualTo(ChatRole.CUSTOMER);
        assertThat(seenByCustomer.target().name()).isEqualTo("대화 업체");
        assertThat(seenByCustomer.quote().status()).isEqualTo(PartnerQuoteStatus.SELECTED);
        Long outsider = createUser("남");
        assertCode(() -> chats.getChatRoom(room.roomId(), outsider), ResponseCode.NOT_FOUND_CHAT_ROOM);

        chatService.sendMessage(room.roomId(), partner, new ChatMessageRequest("안녕하세요", MessageType.TEXT));
        assertThat(events.stream(ChatMessageSent.class)).singleElement().satisfies(sent -> {
            assertThat(sent.senderView().myRole()).isEqualTo(ChatRole.PARTNER);
            assertThat(sent.recipientView().myRole()).isEqualTo(ChatRole.CUSTOMER);
        });
    }

    @DisplayName("고객과 업체를 겸하는 사람의 채팅방은 역할에 따라 나뉜다.")
    @Test
    void separatesRoomsByRole() {
        Long partner = createPartner("겸하는 업체");
        Long otherPartner = createPartner("문의받은 업체");
        Long inquiry = chats.getOrCreateRoom(partner, otherPartner).roomId();
        Long received = chats.getOrCreateRoom(customer, partner).roomId();

        assertThat(chats.getChatRooms(partner, ChatRole.CUSTOMER)).extracting("roomId").containsExactly(inquiry);
        assertThat(chats.getChatRooms(partner, ChatRole.PARTNER)).extracting("roomId").containsExactly(received);
        assertThat(chats.getChatRooms(partner, null)).extracting("roomId").containsExactlyInAnyOrder(inquiry, received);
        assertThat(chats.getChatRooms(customer, null)).singleElement().satisfies(room -> {
            assertThat(room.target().name()).isEqualTo("겸하는 업체");
            assertThat(room.quote()).isNull();
        });
    }

    @DisplayName("업체가 되기 전에 만든 채팅방도 견적을 보내면 업체 쪽 목록에 나온다.")
    @Test
    void quoteMovesOldRoomToPartnerList() {
        Long partner = createPartner("예전 대화 업체");
        Long room = chatService.getOrCreateRoom(customer, partner).getId();
        assertThat(chats.getChatRooms(partner, ChatRole.PARTNER)).isEmpty();

        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        partners.send(id, partner, new PartnerQuoteSendRequest(400_000L, null));

        assertThat(chats.getChatRooms(partner, ChatRole.PARTNER)).singleElement().satisfies(found -> {
            assertThat(found.roomId()).isEqualTo(room);
            assertThat(found.quote().quoteRequestId()).isEqualTo(id);
        });
    }

    @DisplayName("마감된 견적이 더 최근이어도 진행 중인 견적으로 채팅방을 연다.")
    @Test
    void closedQuoteDoesNotHideActiveQuote() {
        Long partner = createPartner("두 번 보낸 업체");
        Long other = createPartner("고른 업체");
        Long active = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        Long closed = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        partners.send(active, partner, new PartnerQuoteSendRequest(400_000L, null));
        partners.send(closed, partner, new PartnerQuoteSendRequest(410_000L, null));
        partners.send(closed, other, new PartnerQuoteSendRequest(300_000L, null));
        customers.select(closed, customer, select(customers.get(closed, customer), other, 300_000L));

        assertThat(chats.getOrCreateRoom(partner, customer).quote().quoteRequestId()).isEqualTo(active);
    }

    @DisplayName("채팅방을 여는 동안 온 메시지의 안읽음 수가 사라지지 않고, 승인이 취소되면 업체명을 보여주지 않는다.")
    @Test
    void openingRoomKeepsConcurrentMessage() {
        Long partner = createPartner("승인된 이름");
        Long room = chatService.getOrCreateRoom(customer, partner).getId();
        transactions.executeWithoutResult(status -> {
            // 방을 읽어 둔 뒤 다른 연결에서 메시지가 저장된 상황
            chatService.findRoom(customer, partner).orElseThrow();
            CompletableFuture.runAsync(() -> chatService.sendMessage(room, partner,
                    new ChatMessageRequest("안녕하세요", MessageType.TEXT))).join();
            chats.getOrCreateRoom(customer, partner);
        });
        assertThat(chats.getChatRoom(room, customer)).satisfies(view -> {
            assertThat(view.unreadCount()).isOne();
            assertThat(view.lastMessageContent()).isEqualTo("안녕하세요");
            assertThat(view.target().name()).isEqualTo("승인된 이름");
        });

        jdbc.update("update users set name = ? where user_id = ?", "계정 이름", partner);
        admin.decide(profiles.findByUser_Id(partner).orElseThrow().getId(),
                new PartnerApprovalRequest(ApprovalStatus.REJECTED, "서류 만료"));
        assertThat(chats.getChatRoom(room, customer).target().name()).isEqualTo("계정 이름");
    }

    @DisplayName("업체와 고객은 예약된 동안에만 채팅으로 연락처를 주고받을 수 있다.")
    @Test
    void hidesContactsUnlessReserved() {
        Long partner = createPartner("연락처 업체");
        Long room = chats.getOrCreateRoom(customer, partner).roomId();
        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        partners.send(id, partner, new PartnerQuoteSendRequest(400_000L, "010-1234-5678로 연락주세요"));
        assertThat(customers.get(id, customer).quotes().get(0).message()).isEqualTo("[가려짐]로 연락주세요");

        jdbc.update("update users set name = ? where user_id = ?", "010-8765-4321", customer);
        assertThat(chats.getChatRoom(room, partner).target().name()).isEqualTo("[가려짐]");

        say(room, partner, "010-1234-5678");
        assertThat(chats.getChatRoom(room, customer).lastMessageContent()).isEqualTo("[가려짐]");
        customers.select(id, customer, select(customers.get(id, customer), partner, 400_000L));
        say(room, partner, "010-1234-5678");
        say(room, customer, "010-8765-4321");
        partners.cancelReservation(id, partner, new QuoteCancelRequest("차량 고장"));
        say(room, customer, "010-8765-4321");

        assertThat(chats.getMessages(room, 0, 10, customer).messages()).extracting("content")
                .containsExactly("[가려짐]", "010-8765-4321", "010-1234-5678", "[가려짐]");
    }

    @DisplayName("한쪽이 차단하면 서로 메시지를 보낼 수 없고 견적 요청도 가지 않으며, 차단한 사람만 풀 수 있다.")
    @Test
    void blocksBothDirections() {
        Long partner = createPartner("차단된 업체");
        Long room = chats.getOrCreateRoom(customer, partner).roomId();
        Long outsider = createUser("남");
        assertCode(() -> chats.updateBlocked(room, outsider, true), ResponseCode.CHAT_ROOM_ACCESS_DENIED);

        chats.updateBlocked(room, customer, true);
        assertThat(chats.getChatRoom(room, customer).blockedByMe()).isTrue();
        assertThat(chats.getChatRoom(room, partner).blockedByMe()).isFalse();
        assertCode(() -> say(room, partner, "안녕하세요"), ResponseCode.CHAT_BLOCKED);
        assertCode(() -> say(room, customer, "안녕하세요"), ResponseCode.CHAT_BLOCKED);
        Long estimateId = createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1);
        assertCode(() -> customers.create(estimateId, customer), ResponseCode.NO_MATCHING_PARTNER);

        chats.updateBlocked(room, partner, false);
        assertCode(() -> say(room, partner, "안녕하세요"), ResponseCode.CHAT_BLOCKED);
        chats.updateBlocked(room, customer, false);
        say(room, partner, "안녕하세요");
        assertThat(customers.create(estimateId, customer).partnerCount()).isOne();
    }

    @DisplayName("신고는 처리되기 전까지 한 번만 접수되고, 관리자는 신고된 대화를 보고 처리한다.")
    @Test
    void reportsConversation() {
        Long partner = createPartner("신고된 업체");
        Long room = chats.getOrCreateRoom(customer, partner).roomId();
        say(room, partner, "현금으로 하시죠");
        ChatReportRequest body = new ChatReportRequest(ReportReason.OFF_APP_DEAL, "직거래 유도");
        Long outsider = createUser("남");
        assertCode(() -> reports.report(room, outsider, body), ResponseCode.CHAT_ROOM_ACCESS_DENIED);

        reports.report(room, customer, body);
        assertCode(() -> reports.report(room, customer, body), ResponseCode.DUPLICATE_CHAT_REPORT);
        var report = reports.getReports(ReportStatus.PENDING, PAGE).getContent().get(0);
        assertThat(report.reportedId()).isEqualTo(partner);
        assertThat(report.reportedRole()).isEqualTo(ChatRole.PARTNER);
        assertThat(reports.getMessages(report.reportId(), PAGE).messages()).extracting("content")
                .containsExactly("현금으로 하시죠");

        assertThat(reports.resolve(report.reportId(), "경고").status()).isEqualTo(ReportStatus.RESOLVED);
        assertCode(() -> reports.resolve(report.reportId(), "경고"), ResponseCode.ALREADY_RESOLVED_CHAT_REPORT);
        assertThat(reports.getReports(ReportStatus.PENDING, PAGE).getContent()).extracting("reportId")
                .doesNotContain(report.reportId());
        reports.report(room, customer, body);
    }

    private void say(Long room, Long sender, String text) {
        chatService.sendMessage(room, sender, new ChatMessageRequest(text, MessageType.TEXT));
    }

    private Long reserve(Long partner) {
        Long id = customers.create(createEstimate(customer, MOVING_DATE, ItemType.TRUCK_1_TON, 1), customer).quoteRequestId();
        partners.send(id, partner, new PartnerQuoteSendRequest(400_000L, null));
        customers.select(id, customer, select(customers.get(id, customer), partner, 400_000L));
        return id;
    }

    private void moveTo(Long requestId, LocalDate date) {
        jdbc.update("update quote_request set moving_date = ? where quote_request_id = ?", date, requestId);
    }

    private static QuoteSelectRequest select(QuoteRequestResponse response, Long partnerId, long price) {
        return new QuoteSelectRequest(response.quotes().stream()
                .filter(quote -> quote.partnerId().equals(partnerId)).findFirst().orElseThrow().quoteId(), price);
    }

    private static Set<MovingScale> scales() {
        return EnumSet.allOf(MovingScale.class);
    }

    private Long createUser(String name) {
        return users.save(UserEntity.socialSignup(name, "user@example.org", SocialProvider.NAVER,
                UUID.randomUUID().toString(), UserStatus.ACTIVE)).getId();
    }

    private Long createPartner(String companyName) {
        return createPartner(companyName, scales(), Set.of(ServiceRegion.JEJU), 9, "제주", true);
    }

    private Long createPartner(String companyName, Set<MovingScale> scales, Set<ServiceRegion> regions, int trucks,
                               String address, boolean approved) {
        Long userId = createUser(companyName);
        PartnerProfile profile = PartnerProfile.create(users.findById(userId).orElseThrow(), companyName, "대표",
                UUID.randomUUID().toString(), address, "02-1234-5678", "소개", "https://example.org/registration.jpg");
        profile.updateMovingScales(scales);
        profile.updateServiceInfo(regions, trucks, 0, 0, Set.of(), Set.of());
        if (approved) {
            profile.approve();
        }
        profiles.save(profile);
        return userId;
    }

    private Long createPartnerWithTrucks(String companyName, int oneTon, int twoPointFiveTon, int fiveTon) {
        Long userId = createPartner(companyName);
        changeTrucks(userId, oneTon, twoPointFiveTon, fiveTon);
        return userId;
    }

    private void changeTrucks(Long partnerId, int oneTon, int twoPointFiveTon, int fiveTon) {
        serviceInfo.update(partnerId, new PartnerServiceInfoRequest(
                Set.of(ServiceRegion.JEJU), oneTon, twoPointFiveTon, fiveTon, null, null));
    }

    private void close(Long partnerId, Set<DayOfWeek> availableDays, Set<LocalDate> closedDates) {
        transactions.executeWithoutResult(status -> profiles.findByUser_Id(partnerId).orElseThrow()
                .updateServiceInfo(Set.of(ServiceRegion.JEJU), 9, 0, 0, availableDays, closedDates));
    }

    private static PartnerServiceInfoRequest closedOn(Set<LocalDate> dates) {
        return new PartnerServiceInfoRequest(Set.of(ServiceRegion.JEJU), 9, 0, 0, null, dates);
    }

    private Long createEstimate(Long ownerId, LocalDate date, ItemType type, int quantity) {
        Estimate estimate = Estimate.builder()
                .user(users.findById(ownerId).orElseThrow())
                .preferredMovingDate(date)
                .aiStatus(AIStatus.COMPLETED)
                .startLocation(LocationDetail.builder().address("제주특별자치도 제주시 첨단로 242").detailAddress("101호").build())
                .endLocation(LocationDetail.builder().address("부산 해운대구 센텀로 7").detailAddress("202호").build())
                .build();
        estimate.addImage(Image.builder().imageUrl(PHOTO).build());
        estimate.addEstimateItem(EstimateItem.builder().estimate(estimate)
                .category(type.getCategory()).type(type).quantity(quantity).build());
        return estimates.save(estimate).getId();
    }

    private static void assertCode(ThrowingCallable call, ResponseCode code) {
        assertThatThrownBy(call).extracting("responseCode").isEqualTo(code);
    }
}
