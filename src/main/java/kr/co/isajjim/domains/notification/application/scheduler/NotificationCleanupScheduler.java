package kr.co.isajjim.domains.notification.application.scheduler;

import kr.co.isajjim.domains.notification.domain.service.NotificationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationCleanupScheduler {

    private final NotificationService notificationService;

    @Scheduled(cron = "0 10 4 * * *", zone = "Asia/Seoul")
    public void removeExpired() {
        int removed = notificationService.removeExpired(LocalDateTime.now());
        log.info("보관 기간이 지난 알림 {}건을 지웠습니다.", removed);
    }
}
