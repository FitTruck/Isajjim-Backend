package kr.co.isajjim.domains.chat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.google.api.client.http.LowLevelHttpRequest;
import com.google.api.client.http.LowLevelHttpResponse;
import com.google.api.client.testing.http.MockHttpTransport;
import com.google.api.client.testing.http.MockLowLevelHttpRequest;
import com.google.api.client.testing.http.MockLowLevelHttpResponse;
import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import kr.co.isajjim.domains.chat.application.dto.request.DeviceTokenRequest;
import kr.co.isajjim.domains.chat.application.dto.response.ChatMessageResponse;
import kr.co.isajjim.domains.chat.application.mapper.DeviceTokenMapper;
import kr.co.isajjim.domains.chat.domain.constant.ChatRole;
import kr.co.isajjim.domains.chat.domain.constant.DeviceType;
import kr.co.isajjim.domains.chat.domain.constant.MessageType;
import kr.co.isajjim.domains.chat.domain.constant.PushCategory;
import kr.co.isajjim.domains.chat.domain.service.DeviceTokenService;
import kr.co.isajjim.domains.chat.domain.service.FcmNotificationService;
import kr.co.isajjim.domains.chat.persistence.entity.DeviceToken;
import kr.co.isajjim.domains.chat.persistence.repository.DeviceTokenRepository;
import kr.co.isajjim.domains.user.domain.service.PartnerProfileService;
import kr.co.isajjim.domains.user.domain.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Limit;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class FcmNotificationServiceTest {

    @DisplayName("업체의 메시지는 채팅 알림을 켠 기기에만 업체명과 받는 역할을 담아 보내고, 실패한 기기 토큰 중 등록 해제된 토큰만 삭제한다.")
    @Test
    void firebaseMessagingWithLocalTransportRemovesOnlyUnregisteredTokens() {
        AtomicInteger requests = new AtomicInteger();
        List<String> bodies = new CopyOnWriteArrayList<>();
        var transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                return new MockLowLevelHttpRequest(url) {
                    @Override
                    public LowLevelHttpResponse execute() throws IOException {
                        requests.incrementAndGet();
                        bodies.add(getContentAsString());
                        var response = new MockLowLevelHttpResponse().setContentType("application/json");
                        if (getContentAsString().contains("expired-device")) {
                            return response.setStatusCode(404).setContent("""
                                    {"error":{"code":404,"message":"Removed","status":"NOT_FOUND",
                                    "details":[{"@type":"type.googleapis.com/google.firebase.fcm.v1.FcmError",
                                    "errorCode":"UNREGISTERED"}]}}
                                    """);
                        }
                        return response.setStatusCode(200).setContent("{\"name\":\"projects/demo/messages/1\"}");
                    }
                };
            }
        };
        var credentials = GoogleCredentials.create(
                new AccessToken("local-test-only", Date.from(Instant.now().plusSeconds(3600))));
        var options = FirebaseOptions.builder().setCredentials(credentials).setHttpTransport(transport)
                .setProjectId("demo").build();
        var app = FirebaseApp.initializeApp(options, UUID.randomUUID().toString());
        try {
            var repository = mock(DeviceTokenRepository.class);
            var service = mock(DeviceTokenService.class);
            var partners = mock(PartnerProfileService.class);
            when(partners.findCompanyName(2L)).thenReturn(Optional.of("이삿찜 이사"));
            when(repository.findByUserIdAndIdGreaterThanOrderById(eq(1L), eq(0L), any(Limit.class)))
                    .thenReturn(List.of(device("current-device"), device("expired-device"),
                            DeviceTokenMapper.toDeviceToken(1L,
                                    new DeviceTokenRequest("chat-off-device", DeviceType.IOS, false, true, true))));
            var notifications = new FcmNotificationService(app, repository, service, mock(UserService.class),
                    partners);
            notifications.sendMessageNotification(1L,
                    new ChatMessageResponse(9L, 3L, 2L, "안녕하세요", MessageType.TEXT, LocalDateTime.now()),
                    ChatRole.PARTNER, ChatRole.CUSTOMER);
            assertThat(requests.get()).isEqualTo(2);
            assertThat(bodies).allSatisfy(body -> assertThat(body)
                    .contains("\"title\":\"이삿찜 이사\"", "\"target\":\"CUSTOMER\"", "\"roomId\":\"3\"", "\"type\":\"CHAT_MESSAGE\""));
            // expo-notifications는 Android에서 data.title을 제목으로, iOS에서 payload의 body를 data로 읽는다.
            assertThat(bodies).allSatisfy(body -> {
                JsonNode sent = new ObjectMapper().readTree(body).path("message");
                assertThat(sent.path("data").path("title").asText()).isEqualTo("이삿찜 이사");
                JsonNode payload = sent.path("apns").path("payload");
                assertThat(payload.path("body").path("roomId").asText()).isEqualTo("3");
                assertThat(payload.path("body").path("type").asText()).isEqualTo("CHAT_MESSAGE");
                assertThat(payload.path("aps").path("sound").asText()).isEqualTo("default");
            });
            assertThat(bodies).noneMatch(body -> body.contains("chat-off-device"));
            verify(service).deleteInvalidTokens(1L, List.of("expired-device"));
        } finally {
            app.delete();
        }
    }

    @DisplayName("설정을 보내지 않으면 모든 알림을 받고, 끈 종류만 받지 않는다.")
    @Test
    void deviceAcceptsEverythingExceptDisabledCategories() {
        assertThat(PushCategory.values()).allMatch(device("default")::accepts);
        DeviceToken offerOff = DeviceTokenMapper.toDeviceToken(1L,
                new DeviceTokenRequest("offer-off", DeviceType.IOS, true, false, true));
        assertThat(PushCategory.values()).filteredOn(category -> !offerOff.accepts(category))
                .containsExactly(PushCategory.OFFER);
    }

    private DeviceToken device(String token) {
        return DeviceTokenMapper.toDeviceToken(1L,
                new DeviceTokenRequest(token, DeviceType.ANDROID, null, null, null));
    }
}
