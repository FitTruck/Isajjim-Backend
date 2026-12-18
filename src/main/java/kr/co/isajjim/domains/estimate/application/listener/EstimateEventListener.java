package kr.co.isajjim.domains.estimate.application.listener;

import kr.co.isajjim.domains.estimate.domain.event.EstimateCreatedEvent;
import kr.co.isajjim.domains.estimate.domain.service.EstimateAnalysisService;
import kr.co.isajjim.infra.ai.domain.service.AIService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class EstimateEventListener {

    private final AIService aiService;
    private final EstimateAnalysisService analysis;
    private final ThreadPoolTaskExecutor analysisExecutor;

    @TransactionalEventListener
    public void handleEstimateCreated(EstimateCreatedEvent event) {
        try {
            analysisExecutor.execute(() -> aiService.analyzeFurniture(event.estimateId(), event.imageDtos()));
        } catch (TaskRejectedException rejected) {
            log.warn("AI 분석 대기열 포화. estimateId={}", event.estimateId());
            analysis.fail(event.estimateId());
        }
    }
}
