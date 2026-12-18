package kr.co.isajjim.domains.estimate.application.scheduler;

import kr.co.isajjim.domains.estimate.domain.constant.AIStatus;
import kr.co.isajjim.domains.estimate.domain.service.EstimateAnalysisService;
import kr.co.isajjim.domains.estimate.persistence.repository.EstimateRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * AI 콜백이 오지 않은 견적을 FAILED로 끝낸다. 콜백 거부, AI 서버 재시작, 분석 요청 전 백엔드 재시작이 원인이다.
 * 상태 전이는 {@link EstimateAnalysisService#fail}이 행 잠금으로 직렬화하므로 여러 인스턴스가 동시에 돌아도 안전하다.
 */
@Slf4j
@Component
public class AnalysisTimeoutScheduler {

    private static final List<AIStatus> UNFINISHED = List.of(AIStatus.PENDING, AIStatus.PROCESSING);
    private static final int BATCH_SIZE = 100;

    private final EstimateRepository estimates;
    private final EstimateAnalysisService analysis;
    private final Duration timeout;

    public AnalysisTimeoutScheduler(
            EstimateRepository estimates,
            EstimateAnalysisService analysis,
            @Value("${limits.analysis-timeout:10m}") Duration timeout
    ) {
        if (timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("limits.analysis-timeout must be positive");
        }
        this.estimates = estimates;
        this.analysis = analysis;
        this.timeout = timeout;
    }

    @Scheduled(initialDelay = 1, fixedDelay = 1, timeUnit = TimeUnit.MINUTES)
    public void run() {
        expireStalled(LocalDateTime.now());
    }

    /** 한 번에 최대 {@value #BATCH_SIZE}건을 처리하고, 남은 건은 다음 실행에서 처리한다. */
    public void expireStalled(LocalDateTime now) {
        List<Long> stalled = estimates.findIdsByStatusCreatedBefore(
                UNFINISHED, now.minus(timeout), PageRequest.of(0, BATCH_SIZE));
        for (Long id : stalled) {
            try {
                analysis.fail(id);
                log.warn("AI 분석 시간 초과로 실패 처리. estimateId={}", id);
            } catch (RuntimeException e) {
                log.error("AI 분석 시간 초과 처리 실패. estimateId={}", id, e);
            }
        }
    }
}
