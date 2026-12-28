package kr.co.isajjim.domains.notification.domain.service;

import kr.co.isajjim.domains.notification.domain.constant.NotificationTarget;
import kr.co.isajjim.domains.notification.persistence.entity.UserNotification;
import kr.co.isajjim.domains.notification.persistence.repository.UserNotificationRepository;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NotificationService {

    private static final int RETENTION_DAYS = 90;

    private final UserNotificationRepository notificationRepository;

    @Transactional
    public void createAll(List<UserNotification> notifications) {
        notificationRepository.saveAll(notifications);
    }

    public Slice<UserNotification> getNotifications(Long userId, NotificationTarget target, Pageable pageable) {
        return notificationRepository.findByRecipientIdAndTargetOrderByIdDesc(userId, target, pageable);
    }

    public long getUnreadCount(Long userId, NotificationTarget target) {
        return notificationRepository.countByRecipientIdAndTargetAndReadFalse(userId, target);
    }

    @Transactional
    public void markAsRead(Long notificationId, Long userId) {
        if (notificationRepository.updateRead(notificationId, userId) == 0) {
            throw new BaseException(ResponseCode.NOT_FOUND_NOTIFICATION);
        }
    }

    @Transactional
    public void removeAll(Long userId) {
        notificationRepository.deleteByRecipient(userId);
    }

    @Transactional
    public int removeExpired(LocalDateTime now) {
        return notificationRepository.deleteCreatedBefore(now.minusDays(RETENTION_DAYS));
    }
}
