package kr.co.isajjim.domains.chat;

import com.google.api.client.http.LowLevelHttpRequest;
import com.google.api.client.http.LowLevelHttpResponse;
import com.google.api.client.testing.http.MockHttpTransport;
import com.google.api.client.testing.http.MockLowLevelHttpRequest;
import com.google.api.client.testing.http.MockLowLevelHttpResponse;
import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import kr.co.isajjim.domains.chat.domain.constant.DeviceType;
import kr.co.isajjim.domains.chat.domain.service.DeviceTokenService;
import kr.co.isajjim.domains.chat.domain.service.FcmNotificationService;
import kr.co.isajjim.domains.chat.persistence.entity.DeviceToken;
import kr.co.isajjim.domains.chat.persistence.repository.DeviceTokenRepository;
import kr.co.isajjim.domains.user.domain.service.UserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Limit;

import java.io.IOException;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class FcmNotificationServiceTest {

    @DisplayName("푸시 전송에 실패한 기기 토큰 중 등록 해제된 토큰만 삭제한다.")
    @Test
    void firebaseMessagingWithLocalTransportRemovesOnlyUnregisteredTokens() {
        AtomicInteger requests = new AtomicInteger();
        var transport = new MockHttpTransport() {
            @Override
            public LowLevelHttpRequest buildRequest(String method, String url) {
                return new MockLowLevelHttpRequest(url) {
                    @Override
                    public LowLevelHttpResponse execute() throws IOException {
                        requests.incrementAndGet();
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
            when(repository.findByUserIdAndIdGreaterThanOrderById(eq(1L), eq(0L), any(Limit.class)))
                    .thenReturn(List.of(device("current-device"), device("expired-device")));
            var notifications = new FcmNotificationService(app, repository, service, mock(UserService.class));
            notifications.sendNotification(1L, "test", "message", Map.of("roomId", "3"));
            assertThat(requests.get()).isEqualTo(2);
            verify(service).deleteInvalidTokens(1L, List.of("expired-device"));
        } finally {
            app.delete();
        }
    }

    private DeviceToken device(String token) {
        return DeviceToken.builder().userId(1L).token(token).deviceType(DeviceType.ANDROID).build();
    }
}
