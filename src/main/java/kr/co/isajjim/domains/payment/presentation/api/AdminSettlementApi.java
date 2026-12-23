package kr.co.isajjim.domains.payment.presentation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import kr.co.isajjim.domains.payment.application.response.AdminSettlementResponse;
import kr.co.isajjim.domains.payment.domain.constant.SettlementStatus;
import kr.co.isajjim.global.annotation.swagger.*;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Admin Settlement", description = "관리자 - 업체 정산 API")
public interface AdminSettlementApi {

    @Operation(
            summary = "정산 목록",
            description = "지급 예정일이 이른 순으로 조회합니다. sort는 지원하지 않습니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = AdminSettlementResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN)
            }
    )
    @PageableAsQueryParam
    ResponseEntity<ApiResponse<Page<AdminSettlementResponse>>> getSettlements(
            @RequestParam(required = false) SettlementStatus status,
            @Parameter(hidden = true) Pageable pageable
    );

    @Operation(
            summary = "지급 완료 표시",
            description = "업체에 돈을 보낸 뒤 호출합니다. 이 API가 돈을 보내지는 않습니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = AdminSettlementResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_SETTLEMENT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.ALREADY_PAID_SETTLEMENT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.SETTLEMENT_ACCOUNT_REQUIRED)
            }
    )
    ResponseEntity<ApiResponse<AdminSettlementResponse>> markPaid(
            @PathVariable Long settlementId
    );
}
