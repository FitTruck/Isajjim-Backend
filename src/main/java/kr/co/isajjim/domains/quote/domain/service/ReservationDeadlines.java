package kr.co.isajjim.domains.quote.domain.service;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

// 예약 뒤 결제 기한과 이사 자동 완료 시각을 정하는 규칙
public final class ReservationDeadlines {

    public static final Duration PAYMENT_REMINDER = Duration.ofHours(3);
    public static final Duration COMPLETION_REMINDER_INTERVAL = Duration.ofDays(1);

    private static final Duration PAYMENT_PERIOD = Duration.ofHours(24);
    private static final Duration MIN_PAYMENT_PERIOD = Duration.ofHours(2);
    private static final LocalTime LAST_PAYMENT_TIME = LocalTime.of(18, 0);
    private static final Duration AUTO_COMPLETION = Duration.ofDays(3);

    private ReservationDeadlines() {
    }

    // 이사 당일로 넘어가는 기한은 두지 않는다. 이미 시작한 이사를 자동으로 취소하지 않기 위해서다.
    public static LocalDateTime paymentDueAt(LocalDateTime reservedAt, LocalDate movingDate) {
        LocalDateTime dueAt = earlier(reservedAt.plus(PAYMENT_PERIOD), movingDate.minusDays(1).atTime(LAST_PAYMENT_TIME));
        LocalDateTime earliest = reservedAt.plus(MIN_PAYMENT_PERIOD);
        LocalDateTime result = dueAt.isBefore(earliest) ? earliest : dueAt;
        return result.isBefore(movingDate.atStartOfDay()) ? result : null;
    }

    // 미리 알리지 못한 예약에는 알린 때부터 최소 시간을 새로 준다.
    public static LocalDateTime extendedPaymentDueAt(LocalDateTime now, LocalDate movingDate) {
        LocalDateTime dueAt = now.plus(MIN_PAYMENT_PERIOD);
        return dueAt.isBefore(movingDate.atStartOfDay()) ? dueAt : null;
    }

    public static LocalDateTime autoCompleteAt(LocalDateTime startedAt) {
        return startedAt.plus(AUTO_COMPLETION);
    }

    public static LocalDateTime nextCompletionReminderAt(LocalDateTime completeAt, LocalDateTime remindedAt) {
        LocalDateTime startedAt = completeAt.minus(AUTO_COMPLETION);
        return (remindedAt.isAfter(startedAt) ? remindedAt : startedAt).plus(COMPLETION_REMINDER_INTERVAL);
    }

    private static LocalDateTime earlier(LocalDateTime first, LocalDateTime second) {
        return first.isBefore(second) ? first : second;
    }
}
