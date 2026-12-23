package kr.co.isajjim.domains.payment.presentation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kr.co.isajjim.domains.payment.application.request.SettlementAccountRequest;
import kr.co.isajjim.domains.payment.application.response.SettlementAccountResponse;
import kr.co.isajjim.domains.payment.application.response.SettlementResponse;
import kr.co.isajjim.domains.payment.domain.constant.SettlementStatus;
import kr.co.isajjim.global.annotation.swagger.*;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Partner Settlement", description = "파트너 - 정산 내역과 계좌 API")
public interface PartnerSettlementApi {

    @Operation(
            summary = "정산 내역",
            description = "최신순으로 조회합니다. sort는 지원하지 않습니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = SettlementResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN)
            }
    )
    @PageableAsQueryParam
    ResponseEntity<ApiResponse<Page<SettlementResponse>>> getSettlements(
            @RequestParam(required = false) SettlementStatus status,
            @Parameter(hidden = true) Pageable pageable,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "정산 계좌 조회",
            description = "계좌번호는 뒤 네 자리만 보입니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = SettlementAccountResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN)
            }
    )
    ResponseEntity<ApiResponse<SettlementAccountResponse>> getAccount(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "정산 계좌 등록과 수정",
            description = "정산받을 계좌를 저장합니다. 계좌번호는 암호화해 저장합니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = SettlementAccountResponse.class,
                    description = "처리 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_METHOD_ARGUMENT)
            }
    )
    ResponseEntity<ApiResponse<SettlementAccountResponse>> updateAccount(
            @RequestBody @Valid SettlementAccountRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );
}
