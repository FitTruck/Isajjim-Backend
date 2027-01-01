package kr.co.isajjim.domains.user.presentation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kr.co.isajjim.domains.user.application.request.MovingScalesRequest;
import kr.co.isajjim.domains.user.application.request.PartnerServiceInfoRequest;
import kr.co.isajjim.domains.user.application.response.PartnerProfileResponse;
import kr.co.isajjim.global.annotation.swagger.ApiErrorResponseExplanation;
import kr.co.isajjim.global.annotation.swagger.ApiResponseExplanations;
import kr.co.isajjim.global.annotation.swagger.ApiSuccessResponseExplanation;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestBody;

@Tag(name = "Partner Service Info", description = "파트너 - 영업 정보 API")
public interface PartnerServiceInfoApi {

    @Operation(
            summary = "영업 정보 수정",
            description = "승인된 파트너가 활동 지역, 보유 트럭, 쉬는 요일과 임시 휴무일을 바꿉니다. 재심사는 없습니다. 쉬는 날에는 견적 요청을 받지 않고 이미 보낸 견적도 고객이 고를 수 없습니다. 예약은 그대로 유지하며, 예약된 날은 임시 휴무일로 지정할 수 없습니다. 이사 규모는 이사 규모 수정 API로 바꿉니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = PartnerProfileResponse.class,
                    description = "수정 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_METHOD_ARGUMENT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.RESERVED_CLOSED_DATE),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_PARTNER_PROFILE)
            }
    )
    ResponseEntity<ApiResponse<PartnerProfileResponse>> updateServiceInfo(
            @RequestBody @Valid PartnerServiceInfoRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(
            summary = "이사 규모 수정",
            description = "승인된 파트너가 진행 가능한 이사 규모를 바꿉니다. 보낸 값으로 전체를 교체하며 재심사는 없습니다. 가정 이사(FAMILY)는 허가 확인이 필요해 이미 등록된 경우에만 유지할 수 있고, 새로 추가하는 것은 관리자만 할 수 있습니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = PartnerProfileResponse.class,
                    description = "수정 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_METHOD_ARGUMENT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FAMILY_MOVING_REQUIRES_REVIEW),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_PARTNER_PROFILE)
            }
    )
    ResponseEntity<ApiResponse<PartnerProfileResponse>> updateMovingScales(
            @RequestBody @Valid MovingScalesRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );
}
