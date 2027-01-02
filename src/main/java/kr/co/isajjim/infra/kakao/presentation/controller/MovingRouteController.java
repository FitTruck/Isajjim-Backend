package kr.co.isajjim.infra.kakao.presentation.controller;

import jakarta.validation.Valid;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.ResourceRateLimiter;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import kr.co.isajjim.infra.kakao.application.request.MovingRouteRequest;
import kr.co.isajjim.infra.kakao.application.response.MovingRouteResponse;
import kr.co.isajjim.infra.kakao.application.usecase.MovingRouteUseCase;
import kr.co.isajjim.infra.kakao.presentation.api.MovingRouteApi;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class MovingRouteController implements MovingRouteApi {

    private final ResourceRateLimiter limits;
    private final MovingRouteUseCase routes;

    @Override
    @PostMapping("/api/v1/moving-routes")
    public ResponseEntity<ApiResponse<MovingRouteResponse>> getMovingRoute(
            @RequestBody @Valid MovingRouteRequest request,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        limits.movingRoute(user.getUserId());
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(ApiResponse.ofSuccess(ResponseCode.OK, routes.getMovingRoute(request)));
    }
}
