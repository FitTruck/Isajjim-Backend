package kr.co.isajjim.domains.chat.domain.service;

import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.*;
import kr.co.isajjim.domains.chat.application.dto.response.ChatMessageResponse;
import kr.co.isajjim.domains.chat.domain.constant.ChatRole;
import kr.co.isajjim.domains.chat.domain.constant.MessageType;
import kr.co.isajjim.domains.chat.domain.constant.PushCategory;
import kr.co.isajjim.domains.chat.persistence.repository.DeviceTokenRepository;
import kr.co.isajjim.domains.user.domain.service.PartnerProfileService;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.global.utils.ContactMasker;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class FcmNotificationService {

    private static final int MAX_BATCH = 500;
    private final FirebaseApp firebaseApp;
    private final DeviceTokenRepository deviceTokenRepository;
    private final DeviceTokenService deviceTokenService;
    private final UserService userService;
    private final PartnerProfileService partnerProfileService;

    public void sendMessageNotification(Long recipientId, ChatMessageResponse message,
                                        ChatRole senderRole, ChatRole recipientRole) {
        String body = message.type() == MessageType.IMAGE ? MessageType.IMAGE.label : message.content();
        if (body.codePointCount(0, body.length()) > 200) {
            body = body.substring(0, body.offsetByCodePoints(0, 200)) + "…";
        }
        String sender = senderRole == ChatRole.PARTNER
                ? partnerProfileService.findCompanyName(message.senderId())
                        .orElseGet(() -> userService.getDisplayName(message.senderId()))
                : userService.getDisplayName(message.senderId());
        sendNotification(recipientId, ContactMasker.mask(sender), body, PushCategory.CHAT, Map.of(
                "type", "CHAT_MESSAGE",
                "target", recipientRole.name(),
                "roomId", String.valueOf(message.roomId())));
    }

    public void sendNotification(Long recipientId, String title, String body, PushCategory category,
                                 Map<String, String> data) {
        long lastId = 0L;
        while (true) {
            var devices = deviceTokenRepository.findByUserIdAndIdGreaterThanOrderById(
                    recipientId, lastId, Limit.of(MAX_BATCH));
            if (devices.isEmpty()) {
                return;
            }
            List<String> tokens = devices.stream().filter(device -> device.accepts(category))
                    .map(device -> device.getToken()).toList();
            if (!tokens.isEmpty()) {
                sendBatch(recipientId, title, body, data, tokens);
            }
            if (devices.size() < MAX_BATCH) {
                return;
            }
            lastId = devices.get(devices.size() - 1).getId();
        }
    }

    // 기존 앱의 등록 토큰은 Firebase Installation ID와 호환되지 않는다.
    @SuppressWarnings("deprecation")
    private void sendBatch(Long recipientId, String title, String body, Map<String, String> data, List<String> tokens) {
        MulticastMessage message = MulticastMessage.builder()
                .addAllTokens(tokens)
                .setNotification(Notification.builder().setTitle(title).setBody(body).build())
                .putAllData(data)
                // expo-notifications는 Android에서 누른 알림의 제목을 data.title에서 읽는다.
                .putData("title", title)
                // iOS에서는 payload의 body만 앱에 data로 넘긴다.
                .setApnsConfig(ApnsConfig.builder()
                        .setAps(Aps.builder().setSound("default").build())
                        .putCustomData("body", data)
                        .build())
                .build();
        try {
            BatchResponse response = FirebaseMessaging.getInstance(firebaseApp).sendEachForMulticast(message);
            if (response.getFailureCount() > 0) {
                List<String> invalid = new ArrayList<>();
                List<SendResponse> responses = response.getResponses();
                for (int i = 0; i < responses.size(); i++) {
                    FirebaseMessagingException failure = responses.get(i).getException();
                    if (failure != null && failure.getMessagingErrorCode() == MessagingErrorCode.UNREGISTERED) {
                        invalid.add(tokens.get(i));
                    }
                }
                deviceTokenService.deleteInvalidTokens(recipientId, invalid);
                log.warn("FCM 전송 실패 {}건, 등록 해제 {}건", response.getFailureCount(), invalid.size());
            }
        } catch (FirebaseMessagingException e) {
            log.warn("FCM 전송 실패. code={}", e.getMessagingErrorCode());
        }
    }
}
