package kr.co.isajjim.domains.notification.application.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.co.isajjim.domains.notification.persistence.entity.UserNotification;

import java.time.LocalDateTime;

public record NotificationResponse(
        Long notificationId,

        @Schema(description = "알림 종류. 푸시의 type과 같고, 업체 심사 결과는 PARTNER_APPROVED 또는 PARTNER_REJECTED", example = "QUOTE_SENT")
        String type,

        @Schema(example = "견적 도착")
        String title,

        @Schema(example = "이삿찜 이사에서 견적을 보냈습니다.")
        String body,

        @Schema(description = "눌렀을 때 열 견적 요청 ID. 견적 알림이 아니면 null", example = "1")
        Long quoteRequestId,

        boolean read,

        LocalDateTime createdDate
) {
    public static NotificationResponse from(UserNotification notification) {
        return new NotificationResponse(notification.getId(), notification.getType(), notification.getTitle(),
                notification.getBody(), notification.getQuoteRequestId(), notification.isRead(),
                notification.getCreatedDate());
    }
}
