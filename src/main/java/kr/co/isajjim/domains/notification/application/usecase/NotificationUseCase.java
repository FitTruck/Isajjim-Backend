package kr.co.isajjim.domains.notification.application.usecase;

import kr.co.isajjim.domains.notification.application.dto.response.NotificationPageResponse;
import kr.co.isajjim.domains.notification.application.dto.response.UnreadNotificationCountResponse;
import kr.co.isajjim.domains.notification.domain.constant.NotificationTarget;
import kr.co.isajjim.domains.notification.domain.service.NotificationService;
import kr.co.isajjim.global.annotation.UseCase;
import kr.co.isajjim.global.utils.PageRequests;
import lombok.RequiredArgsConstructor;

@UseCase
@RequiredArgsConstructor
public class NotificationUseCase {

    private final NotificationService notificationService;

    public NotificationPageResponse getNotifications(Long userId, NotificationTarget target, int page, int size) {
        return NotificationPageResponse.from(notificationService.getNotifications(
                userId, target, PageRequests.of(page, size)));
    }

    public UnreadNotificationCountResponse getUnreadCount(Long userId, NotificationTarget target) {
        return new UnreadNotificationCountResponse(notificationService.getUnreadCount(userId, target));
    }

    public void markAsRead(Long notificationId, Long userId) {
        notificationService.markAsRead(notificationId, userId);
    }
}
