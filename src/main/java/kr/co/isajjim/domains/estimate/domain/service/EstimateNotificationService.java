package kr.co.isajjim.domains.estimate.domain.service;

import kr.co.isajjim.domains.estimate.domain.constant.AIStatus;
import kr.co.isajjim.domains.estimate.domain.event.EstimateAnalysisFinished;
import kr.co.isajjim.domains.estimate.persistence.repository.EstimateRepository;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.sse.SseProvider;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@Service
@RequiredArgsConstructor
public class EstimateNotificationService {

    private final SseProvider sseProvider;
    private final EstimateRepository estimateRepository;

    public SseEmitter subscribe(Long estimateId, Long userId) {
        Long owner = estimateRepository.findOwnerId(estimateId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_ESTIMATE));
        if (!owner.equals(userId)) {
            throw new BaseException(ResponseCode.FORBIDDEN);
        }

        SseEmitter emitter = sseProvider.createEmitter(estimateId);
        try {
            // 소유권 확인과 등록 사이에 커밋된 결과까지 읽는다. 이전 트랜잭션의 스냅샷을 재사용하지 않는다.
            AIStatus status = estimateRepository.findStatusByIdAndUserId(estimateId, userId)
                    .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_ESTIMATE));
            if (status == AIStatus.COMPLETED || status == AIStatus.FAILED) {
                sseProvider.complete(estimateId, status.name());
            }
            return emitter;
        } catch (RuntimeException ex) {
            sseProvider.discard(estimateId, emitter);
            throw ex;
        }
    }

    @TransactionalEventListener
    public void onFinished(EstimateAnalysisFinished event) {
        sseProvider.complete(event.estimateId(), event.status().name());
    }
}
