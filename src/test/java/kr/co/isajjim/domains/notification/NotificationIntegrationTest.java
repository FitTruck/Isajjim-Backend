package kr.co.isajjim.domains.notification;

import com.google.firebase.FirebaseApp;
import com.google.genai.Client;
import kr.co.isajjim.domains.chat.application.dto.request.ChatMessageRequest;
import kr.co.isajjim.domains.chat.application.usecase.ChatUseCase;
import kr.co.isajjim.domains.chat.domain.constant.MessageType;
import kr.co.isajjim.domains.chat.domain.service.ChatService;
import kr.co.isajjim.domains.notification.domain.service.NotificationService;
import kr.co.isajjim.domains.notification.persistence.repository.UserNotificationRepository;
import kr.co.isajjim.domains.quote.domain.constant.QuoteNotificationType;
import kr.co.isajjim.domains.quote.domain.event.QuoteNotificationEvent;
import kr.co.isajjim.domains.refreshtoken.domain.service.RefreshTokenService;
import kr.co.isajjim.domains.user.application.usecase.UserWithdrawalUseCase;
import kr.co.isajjim.domains.user.domain.constant.ApprovalStatus;
import kr.co.isajjim.domains.user.domain.constant.Role;
import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.domain.event.PartnerApprovalDecidedEvent;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.domains.user.persistence.repository.UserRepository;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import kr.co.isajjim.global.security.constant.SocialProvider;
import kr.co.isajjim.global.security.client.apple.AppleAuthClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NotificationIntegrationTest {

    private static final String URL = "/api/v1/notifications";

    @Autowired private MockMvc mvc;
    @Autowired private ApplicationEventPublisher events;
    @Autowired private TransactionTemplate transactions;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private UserNotificationRepository notifications;
    @Autowired private NotificationService notificationService;
    @Autowired private UserWithdrawalUseCase withdrawal;
    @Autowired private ChatUseCase chats;
    @Autowired private ChatService chatService;
    @MockitoBean private RefreshTokenService sessions;
    @MockitoBean private AppleAuthClient apple;
    @MockitoBean private FirebaseApp firebase;
    @MockitoBean private Client gemini;

    private Long me;
    private Long other;

    @BeforeEach
    void setUp() {
        notifications.deleteAll();
        me = createUser();
        other = createUser();
    }

    @DisplayName("푸시를 받을 기기가 없어도 알림이 저장되고, 최신순으로 나눠서 조회된다.")
    @Test
    void storesWithoutDeviceAndPagesNewestFirst() throws Exception {
        publish(QuoteNotificationType.QUOTE_SENT, "첫 견적", me);
        publish(QuoteNotificationType.CANCELED_BY_PARTNER, "예약 취소", me);
        publish(QuoteNotificationType.REFUND_COMPLETED, "환불", me);

        list(me, "?size=2").andExpect(status().isOk())
                .andExpect(jsonPath("$.data.hasNext").value(true))
                .andExpect(jsonPath("$.data.notifications.length()").value(2))
                .andExpect(jsonPath("$.data.notifications[0].type").value("REFUND_COMPLETED"))
                .andExpect(jsonPath("$.data.notifications[0].title").value("환불 완료"))
                .andExpect(jsonPath("$.data.notifications[0].body").value("환불"))
                .andExpect(jsonPath("$.data.notifications[0].quoteRequestId").value(7))
                .andExpect(jsonPath("$.data.notifications[0].read").value(false))
                .andExpect(jsonPath("$.data.notifications[0].createdDate").isNotEmpty());
        list(me, "?size=2&page=1")
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(jsonPath("$.data.notifications[0].body").value("첫 견적"));
    }

    @DisplayName("고객 앱과 업체 앱의 알림은 섞이지 않는다.")
    @Test
    void separatesCustomerAndPartnerApps() throws Exception {
        publish(QuoteNotificationType.QUOTE_SENT, "고객용", me);
        publish(QuoteNotificationType.REQUEST_RECEIVED, "업체용", me, other);

        list(me, "").andExpect(jsonPath("$.data.notifications.length()").value(1))
                .andExpect(jsonPath("$.data.notifications[0].body").value("고객용"));
        list(me, "?target=PARTNER").andExpect(jsonPath("$.data.notifications.length()").value(1))
                .andExpect(jsonPath("$.data.notifications[0].body").value("업체용"));
        expectUnread(other, "PARTNER", 1);
        expectUnread(other, "CUSTOMER", 0);
    }

    @DisplayName("알림을 읽으면 안 읽은 개수가 줄고, 남의 알림은 읽음으로 바꿀 수 없다.")
    @Test
    void readsOnlyOwnNotification() throws Exception {
        publish(QuoteNotificationType.QUOTE_SENT, "하나", me);
        publish(QuoteNotificationType.QUOTE_SENT, "둘", me);
        Long id = notifications.findAll().get(0).getId();
        expectUnread(me, "CUSTOMER", 2);

        mvc.perform(put(URL + "/" + id + "/read").with(user(details(other))))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOTIFICATION-001"));
        expectUnread(me, "CUSTOMER", 2);

        for (int i = 0; i < 2; i++) {
            mvc.perform(put(URL + "/" + id + "/read").with(user(details(me)))).andExpect(status().isOk());
        }
        expectUnread(me, "CUSTOMER", 1);
    }

    @DisplayName("업체 심사 결과는 긴 반려 사유까지 고객 앱 알림에 저장된다.")
    @Test
    void storesPartnerApprovalResult() throws Exception {
        String reason = "서류 확인 필요 ".repeat(300);
        transactions.executeWithoutResult(status ->
                events.publishEvent(new PartnerApprovalDecidedEvent(me, ApprovalStatus.REJECTED, reason)));

        list(me, "").andExpect(jsonPath("$.data.notifications[0].type").value("PARTNER_REJECTED"))
                .andExpect(jsonPath("$.data.notifications[0].body").value("파트너 신청이 반려되었습니다. 사유: " + reason))
                .andExpect(jsonPath("$.data.notifications[0].quoteRequestId").doesNotExist());
    }

    @DisplayName("원래 작업이 취소되면 알림도 저장되지 않는다.")
    @Test
    void rollsBackWithOriginalWork() {
        transactions.executeWithoutResult(status -> {
            events.publishEvent(new QuoteNotificationEvent(List.of(me), QuoteNotificationType.QUOTE_SENT, 7L, "취소됨"));
            status.setRollbackOnly();
        });
        assertThat(notifications.count()).isZero();
    }

    @DisplayName("채팅 메시지는 알림 목록에 저장되지 않는다.")
    @Test
    void doesNotStoreChatMessages() {
        Long room = chats.getOrCreateRoom(me, other).roomId();
        chatService.sendMessage(room, me, new ChatMessageRequest("안녕하세요", MessageType.TEXT));
        assertThat(notifications.count()).isZero();
    }

    @DisplayName("90일이 지난 알림만 지워진다.")
    @Test
    void removesOnlyExpiredNotifications() {
        LocalDateTime now = LocalDateTime.now();
        publish(QuoteNotificationType.QUOTE_SENT, "지울 알림", me);
        jdbc.update("update user_notification set created_date = ?", now.minusDays(90).minusMinutes(1));
        publish(QuoteNotificationType.QUOTE_SENT, "남길 알림", me);
        jdbc.update("update user_notification set created_date = ? where body = '남길 알림'", now.minusDays(90).plusMinutes(1));

        assertThat(notificationService.removeExpired(now)).isEqualTo(1);
        assertThat(notifications.findAll()).singleElement().extracting("body").isEqualTo("남길 알림");
    }

    @DisplayName("회원 탈퇴하면 내 알림만 지워진다.")
    @Test
    void withdrawalRemovesOwnNotifications() {
        publish(QuoteNotificationType.REQUEST_RECEIVED, "새 요청", me, other);
        withdrawal.withdraw(me);
        assertThat(notifications.findAll()).singleElement().extracting("recipientId").isEqualTo(other);
    }

    @DisplayName("로그인하지 않았거나 잘못된 값을 보내면 알림을 조회할 수 없다.")
    @Test
    void rejectsAnonymousAndInvalidRequests() throws Exception {
        mvc.perform(get(URL)).andExpect(status().isUnauthorized());
        list(me, "?page=-1").andExpect(status().isBadRequest());
        list(me, "?size=0").andExpect(status().isBadRequest());
        list(me, "?target=UNKNOWN").andExpect(status().isBadRequest());
    }

    private void publish(QuoteNotificationType type, String body, Long... recipients) {
        transactions.executeWithoutResult(status ->
                events.publishEvent(new QuoteNotificationEvent(List.of(recipients), type, 7L, body)));
    }

    private static CustomUserDetails details(Long userId) {
        return CustomUserDetails.from(userId, Role.USER, UserStatus.ACTIVE, null);
    }

    private ResultActions list(Long userId, String query) throws Exception {
        return mvc.perform(get(URL + query).with(user(details(userId))));
    }

    private void expectUnread(Long userId, String target, int count) throws Exception {
        mvc.perform(get(URL + "/unread-count").param("target", target).with(user(details(userId))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.unreadCount").value(count));
    }

    private Long createUser() {
        return users.save(UserEntity.socialSignup("tester", "tester@example.org", SocialProvider.NAVER,
                UUID.randomUUID().toString(), UserStatus.ACTIVE)).getId();
    }
}
