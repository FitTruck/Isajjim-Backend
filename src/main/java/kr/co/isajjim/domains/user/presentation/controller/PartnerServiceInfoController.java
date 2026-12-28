package kr.co.isajjim.domains.user.presentation.controller;

import jakarta.validation.Valid;
import kr.co.isajjim.domains.user.application.request.MovingScalesRequest;
import kr.co.isajjim.domains.user.application.request.PartnerServiceInfoRequest;
import kr.co.isajjim.domains.user.application.response.PartnerProfileResponse;
import kr.co.isajjim.domains.user.application.usecase.PartnerServiceInfoUseCase;
import kr.co.isajjim.domains.user.presentation.api.PartnerServiceInfoApi;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/partner/service-info")
@RequiredArgsConstructor
public class PartnerServiceInfoController implements PartnerServiceInfoApi {

    private final PartnerServiceInfoUseCase partnerServiceInfoUseCase;

    @Override
    @PutMapping
    public ResponseEntity<ApiResponse<PartnerProfileResponse>> updateServiceInfo(
            @RequestBody @Valid PartnerServiceInfoRequest request,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        PartnerProfileResponse response = partnerServiceInfoUseCase.update(user.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @PutMapping("/moving-scales")
    public ResponseEntity<ApiResponse<PartnerProfileResponse>> updateMovingScales(
            @RequestBody @Valid MovingScalesRequest request,
            @AuthenticationPrincipal CustomUserDetails user
    ) {
        PartnerProfileResponse response = partnerServiceInfoUseCase.updateMovingScales(user.getUserId(), request);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }
}
