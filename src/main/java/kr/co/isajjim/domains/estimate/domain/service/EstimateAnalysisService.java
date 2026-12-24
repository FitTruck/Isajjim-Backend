package kr.co.isajjim.domains.estimate.domain.service;

import kr.co.isajjim.domains.estimate.domain.constant.AIStatus;
import kr.co.isajjim.domains.estimate.domain.event.EstimateAnalysisFinished;
import kr.co.isajjim.domains.estimate.persistence.entity.Estimate;
import kr.co.isajjim.domains.estimate.persistence.repository.EstimateRepository;
import kr.co.isajjim.domains.furniture.domain.service.FurnitureService;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EstimateAnalysisService {

    private final EstimateRepository estimateRepository;
    private final FurnitureService furnitureService;
    private final ApplicationEventPublisher events;

    @Transactional
    public boolean start(Long estimateId) {
        Estimate estimate = lock(estimateId);
        if (estimate.getAiStatus() != AIStatus.PENDING) {
            return false;
        }
        estimate.updateAIStatus(AIStatus.PROCESSING);
        return true;
    }

    public boolean isProcessing(Long estimateId) {
        return estimateRepository.existsByIdAndAiStatus(estimateId, AIStatus.PROCESSING);
    }

    // 재시도와 동시 콜백을 직렬화한다. 이미 확정한 결과를 덮어쓰거나 다시 적재하지 않는다.
    @Transactional
    public void finish(Long estimateId, AIAnalysisResponse response) {
        Estimate estimate = lock(estimateId);
        if (estimate.getAiStatus() != AIStatus.PROCESSING) {
            return;
        }
        if (response.error() != null) {
            finish(estimate, AIStatus.FAILED);
            return;
        }
        furnitureService.saveFurnitureList(estimateId, response.results());
        finish(estimate, AIStatus.COMPLETED);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void fail(Long estimateId) {
        Estimate estimate = lock(estimateId);
        if (estimate.getAiStatus() == AIStatus.PROCESSING || estimate.getAiStatus() == AIStatus.PENDING) {
            finish(estimate, AIStatus.FAILED);
        }
    }

    private Estimate lock(Long estimateId) {
        return estimateRepository.findByIdForUpdate(estimateId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_ESTIMATE));
    }

    private void finish(Estimate estimate, AIStatus status) {
        estimate.updateAIStatus(status);
        events.publishEvent(new EstimateAnalysisFinished(estimate.getId(), status));
    }
}
