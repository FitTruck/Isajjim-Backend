package kr.co.isajjim.domains.user;

import jakarta.persistence.EntityManagerFactory;
import kr.co.isajjim.domains.chat.application.dto.request.ChatMessageRequest;
import kr.co.isajjim.domains.chat.application.usecase.ChatUseCase;
import kr.co.isajjim.domains.chat.domain.constant.DeviceType;
import kr.co.isajjim.domains.chat.domain.constant.MessageType;
import kr.co.isajjim.domains.chat.domain.service.ChatService;
import kr.co.isajjim.domains.chat.domain.service.DeviceTokenService;
import kr.co.isajjim.domains.chat.persistence.entity.DeviceToken;
import kr.co.isajjim.domains.chat.persistence.repository.DeviceTokenRepository;
import kr.co.isajjim.domains.credit.persistence.entity.CreditChargeOrder;
import kr.co.isajjim.domains.credit.persistence.repository.CreditChargeOrderRepository;
import kr.co.isajjim.domains.notification.domain.service.NotificationService;
import kr.co.isajjim.domains.refreshtoken.domain.service.RefreshTokenService;
import kr.co.isajjim.domains.payment.domain.service.FeePolicy;
import kr.co.isajjim.domains.payment.domain.service.MovingPaymentService;
import kr.co.isajjim.domains.payment.domain.service.SettlementService;
import kr.co.isajjim.domains.quote.domain.service.QuoteClosingService;
import kr.co.isajjim.domains.quote.domain.service.QuoteNotifier;
import kr.co.isajjim.domains.quote.domain.service.QuoteService;
import kr.co.isajjim.domains.user.application.request.PartnerApprovalRequest;
import kr.co.isajjim.domains.user.application.usecase.AdminPartnerUseCase;
import kr.co.isajjim.domains.user.application.usecase.PartnerApplicationUseCase;
import kr.co.isajjim.domains.user.application.usecase.UserWithdrawalUseCase;
import kr.co.isajjim.domains.user.domain.constant.ApprovalStatus;
import kr.co.isajjim.domains.user.domain.constant.Role;
import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.domain.service.PartnerProfileService;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.entity.PartnerProfile;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.domains.user.persistence.repository.PartnerProfileRepository;
import kr.co.isajjim.domains.user.persistence.repository.UserRepository;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.constant.SocialProvider;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import kr.co.isajjim.global.security.client.apple.AppleAuthClient;
import kr.co.isajjim.global.security.dto.AppleRefreshToken;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Limit;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestTemplate;

import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@DataJpaTest(showSql = false, properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@ActiveProfiles("test")
@Import({ChatUseCase.class, ChatService.class, UserService.class, PartnerProfileService.class,
        PartnerApplicationUseCase.class, AdminPartnerUseCase.class, QuoteService.class, QuoteClosingService.class,
        QuoteNotifier.class, MovingPaymentService.class, SettlementService.class, FeePolicy.class, DeviceTokenService.class, UserWithdrawalUseCase.class, NotificationService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AccountIntegrationTest {

    @Autowired private EntityManagerFactory emf;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private UserService userService;
    @Autowired private ChatUseCase chats;
    @Autowired private ChatService chatService;
    @Autowired private PartnerProfileRepository profiles;
    @Autowired private AdminPartnerUseCase admin;
    @Autowired private PartnerApplicationUseCase applications;
    @Autowired private UserWithdrawalUseCase withdrawal;
    @Autowired private DeviceTokenService devices;
    @Autowired private DeviceTokenRepository tokens;
    @Autowired private CreditChargeOrderRepository orders;
    @MockitoBean private S3Service s3;
    @MockitoBean private AppleAuthClient apple;
    @MockitoBean private RefreshTokenService sessions;
    @MockitoBean private RestTemplate http;

    @DisplayName("두 사용자가 동시에 서로에게 채팅방을 요청하면 채팅방은 하나만 생기고, 동시에 갱신해도 안 읽은 메시지 수가 유지된다.")
    @Test
    void oppositeRoomRequestsShareOneRoomAndCountsSurviveConcurrentWrites() throws Exception {
        Long a = createUser("Alice").getId();
        Long b = createUser("Bob").getId();
        var pool = Executors.newFixedThreadPool(4);
        var barrier = new CyclicBarrier(2);
        try {
            var first = pool.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return chats.getOrCreateRoom(a, b);
            });
            var second = pool.submit(() -> {
                barrier.await(5, TimeUnit.SECONDS);
                return chats.getOrCreateRoom(b, a);
            });
            var room = first.get(10, TimeUnit.SECONDS);
            var reverse = second.get(10, TimeUnit.SECONDS);
            assertThat(room.roomId()).isEqualTo(reverse.roomId());
            assertThat(room.target().name()).isEqualTo("Bob");
            assertThat(reverse.target().name()).isEqualTo("Alice");
            var messages = IntStream.range(0, 8).mapToObj(i -> pool.submit(() ->
                    chatService.sendMessage(room.roomId(), a, new ChatMessageRequest("hello " + i, MessageType.TEXT))))
                    .toList();
            for (var message : messages) message.get(10, TimeUnit.SECONDS);

            var stats = emf.unwrap(SessionFactory.class).getStatistics();
            stats.clear();
            var list = chats.getChatRooms(b, null);
            // 방 목록 한 번, 견적 한 번
            assertThat(stats.getPrepareStatementCount()).isEqualTo(2);
            assertThat(list).singleElement().satisfies(view -> {
                assertThat(view.unreadCount()).isEqualTo(8);
                assertThat(view.target().name()).isEqualTo("Alice");
            });
            assertThat(chats.getChatRooms(a, null).get(0).unreadCount()).isZero();
            assertThat(chats.getMessages(room.roomId(), 0, 3, b).hasNext()).isTrue();
            chats.markAsRead(room.roomId(), b);
            assertThat(chats.getChatRooms(b, null).get(0).unreadCount()).isZero();
            assertThatThrownBy(() -> chats.getMessages(room.roomId(), 0, 3, -1L))
                    .extracting("responseCode").isEqualTo(ResponseCode.CHAT_ROOM_ACCESS_DENIED);
            assertThatThrownBy(() -> chats.getOrCreateRoom(a, a))
                    .extracting("responseCode").isEqualTo(ResponseCode.INVALID_METHOD_ARGUMENT);
        } finally {
            pool.shutdownNow();
        }
    }

    @DisplayName("승인된 파트너 신청은 취소할 수 없고, 승인이 거절로 바뀌면 파트너 권한을 잃는다.")
    @Test
    void revokedPartnerLosesRoleAndCannotCancelAnApprovedProfile() {
        UserEntity user = createUser("partner");
        var profile = profiles.save(PartnerProfile.create(user, "company", "name", user.getSocialId(),
                "address", "phone", "intro", "photo"));
        admin.decide(profile.getId(), new PartnerApprovalRequest(ApprovalStatus.APPROVED, null));
        assertThat(users.findAccessById(user.getId()).orElseThrow().role()).isEqualTo(Role.PARTNER);
        assertThatThrownBy(() -> applications.cancel(user.getId()))
                .extracting("responseCode").isEqualTo(ResponseCode.FORBIDDEN);
        admin.decide(profile.getId(), new PartnerApprovalRequest(ApprovalStatus.REJECTED, "서류 만료"));
        assertThat(users.findAccessById(user.getId()).orElseThrow().role()).isEqualTo(Role.USER);
        applications.cancel(user.getId());
        assertThat(profiles.existsByUser_Id(user.getId())).isFalse();
    }

    @DisplayName("기기 토큰이 다른 사용자에게 다시 등록되면 이전 사용자는 그 토큰을 삭제할 수 없다.")
    @Test
    void deviceReassignmentDoesNotLetPreviousOwnerDeleteIt() {
        Long first = createUser("first").getId();
        Long second = createUser("second").getId();
        String token = UUID.randomUUID().toString();
        devices.registerDeviceToken(device(first, token));
        devices.registerDeviceToken(device(second, token));
        devices.unregisterDeviceToken(first, token, DeviceType.ANDROID);
        assertThat(tokens.findByUserIdAndIdGreaterThanOrderById(first, 0L, Limit.of(2))).isEmpty();
        assertThat(tokens.findByUserIdAndIdGreaterThanOrderById(second, 0L, Limit.of(2))).hasSize(1);
    }

    @DisplayName("내 정보 조회와 사용자 참조는 암호화된 소셜 토큰을 불러오지 않는다.")
    @Test
    void profileAndOrderReferenceAvoidLoadingEncryptedCredentials() {
        Long id = createUser("reader").getId();
        userService.updateSocialRefreshToken(id, UUID.randomUUID().toString());
        var stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        assertThat(userService.getMyInfo(id).name()).isEqualTo("reader");
        assertThat(userService.getReference(id).getId()).isEqualTo(id);
        assertThat(stats.getPrepareStatementCount()).isOne();
        assertThat(stats.getEntityLoadCount()).isZero();
    }

    @DisplayName("긴 소셜 토큰도 암호화해 저장하고, 회원 탈퇴가 끝난 뒤에만 소셜 연동을 해제한다.")
    @Test
    void encryptsLongSocialTokenAndOnlyRevokesItAfterAccountDeletion() {
        Long id = createUser("test").getId();
        String secret = UUID.randomUUID().toString().repeat(16);
        userService.updateSocialRefreshToken(id, secret);
        String stored = jdbc.queryForObject("select social_refresh_token from users where user_id=?", String.class, id);
        assertThat(stored).doesNotContain(secret);
        assertThat(users.findById(id).orElseThrow().getSocialRefreshToken()).isEqualTo(secret);
        devices.registerDeviceToken(device(id, UUID.randomUUID().toString()));
        when(http.postForLocation(eq("https://oauth2.googleapis.com/revoke"), any())).thenAnswer(request -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(users.existsById(id)).isFalse();
            return null;
        });

        withdrawal.withdraw(id);
        verify(sessions).deleteAllRefreshToken(id);
        verify(http).postForLocation(eq("https://oauth2.googleapis.com/revoke"), any());
        assertThat(tokens.findByUserIdAndIdGreaterThanOrderById(id, 0L, Limit.of(1))).isEmpty();
    }

    @DisplayName("Apple로 가입한 회원이 탈퇴하면, 토큰을 받은 앱 이름으로 Apple 연결을 끊는다.")
    @Test
    void withdrawalRevokesAppleTokenForTheAppThatIssuedIt() {
        Long id = users.save(UserEntity.socialSignup("test", null, SocialProvider.APPLE,
                UUID.randomUUID().toString(), UserStatus.ACTIVE)).getId();
        userService.updateSocialRefreshToken(id, new AppleRefreshToken("com.isajjim.partner", "a:b").serialize());
        when(apple.isConfigured()).thenReturn(true);

        withdrawal.withdraw(id);

        assertThat(users.existsById(id)).isFalse();
        verify(apple).revokeToken("com.isajjim.partner", "a:b");
    }

    @DisplayName("회원 탈퇴에 실패하면 소셜 연동이 해제되지 않고 결제 기록도 지워지지 않는다.")
    @Test
    void failedDeletionDoesNotRevokeExternalIdentityOrEraseFinancialRecords() {
        UserEntity user = createUser("test");
        userService.updateSocialRefreshToken(user.getId(), "test-refresh");
        var order = orders.save(CreditChargeOrder.create(user, UUID.randomUUID().toString(), "test", 100L, 1L));
        assertThatThrownBy(() -> withdrawal.withdraw(user.getId())).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(users.existsById(user.getId())).isTrue();
        assertThat(orders.existsById(order.getId())).isTrue();
        verifyNoInteractions(sessions, http);
    }

    private UserEntity createUser(String name) {
        return users.save(UserEntity.socialSignup(name, name + "@example.org", SocialProvider.GOOGLE,
                UUID.randomUUID().toString(), UserStatus.ACTIVE));
    }

    private DeviceToken device(Long userId, String token) {
        return DeviceToken.builder().userId(userId).token(token).deviceType(DeviceType.ANDROID)
                .chatEnabled(true).offerEnabled(true).estimateEnabled(true).build();
    }
}
