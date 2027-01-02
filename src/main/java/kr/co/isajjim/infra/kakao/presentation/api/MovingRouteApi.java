package kr.co.isajjim.infra.kakao.presentation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kr.co.isajjim.global.annotation.swagger.ApiErrorResponseExplanation;
import kr.co.isajjim.global.annotation.swagger.ApiResponseExplanations;
import kr.co.isajjim.global.annotation.swagger.ApiSuccessResponseExplanation;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import kr.co.isajjim.infra.kakao.application.request.MovingRouteRequest;
import kr.co.isajjim.infra.kakao.application.response.MovingRouteResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestBody;

@Tag(name = "MovingRoute", description = "이사 경로")
public interface MovingRouteApi {

    @Operation(summary = "이사 경로 조회", description = "출발지와 도착지의 기본 주소로 자동차 추천 경로를 조회합니다. 상세 주소는 제외합니다.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(responseClass = MovingRouteResponse.class, description = "추천 경로"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_METHOD_ARGUMENT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.TOO_MANY_REQUESTS),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.SERVICE_UNAVAILABLE)
            }
    )
    ResponseEntity<ApiResponse<MovingRouteResponse>> getMovingRoute(
            @RequestBody @Valid MovingRouteRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );
}
