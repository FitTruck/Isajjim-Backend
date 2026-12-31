package kr.co.isajjim.domains.estimate.application.response;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

public record EstimateDetailListResponse(
        @Schema(description = "견적서 목록")
        List<EstimateDetailResponse> items
) {
}
