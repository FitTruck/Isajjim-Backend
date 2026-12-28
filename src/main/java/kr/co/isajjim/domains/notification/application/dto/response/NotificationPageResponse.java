package kr.co.isajjim.domains.notification.application.dto.response;

import kr.co.isajjim.domains.notification.persistence.entity.UserNotification;
import org.springframework.data.domain.Slice;

import java.util.List;

public record NotificationPageResponse(
        List<NotificationResponse> notifications,
        boolean hasNext
) {
    public static NotificationPageResponse from(Slice<UserNotification> slice) {
        return new NotificationPageResponse(
                slice.getContent().stream().map(NotificationResponse::from).toList(), slice.hasNext());
    }
}
