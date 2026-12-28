package kr.co.isajjim.domains.notification.application.usecase;

import kr.co.isajjim.domains.notification.application.dto.response.NotificationPageResponse;
import kr.co.isajjim.domains.notification.application.dto.response.UnreadNotificationCountResponse;
import kr.co.isajjim.domains.notification.domain.constant.NotificationTarget;
import kr.co.isajjim.domains.notification.domain.service.NotificationService;
import kr.co.isajjim.global.annotation.UseCase;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;

@UseCase
@RequiredArgsConstructor
public class NotificationUseCase {

    private static final int MAX_PAGE_SIZE = 100;

    private final NotificationService notificationService;

    public NotificationPageResponse getNotifications(Long userId, NotificationTarget target, int page, int size) {
        if (page < 0 || size <= 0 || (long) page * Math.min(size, MAX_PAGE_SIZE) > Integer.MAX_VALUE) {
            throw new BaseException(ResponseCode.INVALID_METHOD_ARGUMENT);
        }
        return NotificationPageResponse.from(notificationService.getNotifications(
                userId, target, PageRequest.of(page, Math.min(size, MAX_PAGE_SIZE))));
    }

    public UnreadNotificationCountResponse getUnreadCount(Long userId, NotificationTarget target) {
        return new UnreadNotificationCountResponse(notificationService.getUnreadCount(userId, target));
    }

    public void markAsRead(Long notificationId, Long userId) {
        notificationService.markAsRead(notificationId, userId);
    }
}
