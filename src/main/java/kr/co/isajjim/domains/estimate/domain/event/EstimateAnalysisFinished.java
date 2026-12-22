package kr.co.isajjim.domains.estimate.domain.event;

import kr.co.isajjim.domains.estimate.domain.constant.AIStatus;

public record EstimateAnalysisFinished(Long estimateId, AIStatus status) {
}
