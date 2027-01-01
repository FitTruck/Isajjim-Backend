package kr.co.isajjim.domains.quote.application.scheduler;

import kr.co.isajjim.domains.quote.domain.service.ReservationDeadlineService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

@Slf4j
@Component
@RequiredArgsConstructor
public class ReservationScheduler {

    private final ReservationDeadlineService deadlineService;

    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
    public void run() {
        run(LocalDateTime.now());
    }

    public void run(LocalDateTime now) {
        handle(deadlineService.getPaymentDueIds(now), now, deadlineService::handlePaymentDue);
        handle(deadlineService.getAwaitingCompletionIds(now), now, deadlineService::handleAwaitingCompletion);
    }

    private static void handle(List<Long> requestIds, LocalDateTime now, BiConsumer<Long, LocalDateTime> handler) {
        for (Long requestId : requestIds) {
            try {
                handler.accept(requestId, now);
            } catch (RuntimeException e) {
                log.error("예약 기한을 처리하지 못했습니다. quoteRequestId={}", requestId, e);
            }
        }
    }
}
