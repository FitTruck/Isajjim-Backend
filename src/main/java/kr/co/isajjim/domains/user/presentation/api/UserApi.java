package kr.co.isajjim.domains.user.presentation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kr.co.isajjim.domains.chat.application.dto.request.DeviceTokenRequest;
import kr.co.isajjim.domains.user.application.dto.request.ProfileImageRequest;
import kr.co.isajjim.domains.user.application.dto.request.UpdateNameRequest;
import kr.co.isajjim.domains.user.application.dto.response.RoleResponse;
import kr.co.isajjim.domains.user.application.dto.response.UserInfoResponse;
import kr.co.isajjim.global.annotation.swagger.ApiErrorResponseExplanation;
import kr.co.isajjim.global.annotation.swagger.ApiResponseExplanations;
import kr.co.isajjim.global.annotation.swagger.ApiSuccessResponseExplanation;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import kr.co.isajjim.global.security.dto.ReissueRequest;
import kr.co.isajjim.global.security.token.TokenResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.RequestBody;

@Tag(name = "User", description = "유저 API")
public interface UserApi {

    @Operation(summary = "토큰 재발급", description = "refreshToken을 이용해 accessToken과 refreshToken을 재발급합니다.<br>" +
            "재발급할 때마다 refreshToken도 새로 발급되며, 이전 accessToken과 refreshToken은 즉시 사용할 수 없습니다. (프론트에서 두 토큰 모두 교체 요망)<br>" +
            "새 refreshToken의 만료일은 남은 기간이 연장 기준 이하일 때만 늘어나고, 그 외에는 기존 만료일을 유지합니다.<br>" +
            "같은 refreshToken으로 동시에 요청하면 하나만 성공하고 나머지는 INVALID_JWT_TOKEN을 받으므로, 재발급 요청은 한 번에 하나만 보내야 합니다."
    )
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    responseClass = TokenResponse.class,
                    description = "재발급 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.EXPIRED_JWT_TOKEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_JWT_TOKEN)
            }
    )
    ResponseEntity<ApiResponse<TokenResponse>> tokenReissue(
            @RequestBody @Valid ReissueRequest request);

    @Operation(summary = "내 정보 조회", description = "이름, 프로필 이미지 URL을 반환합니다.")
    @ApiResponseExplanations(success = @ApiSuccessResponseExplanation(responseClass = UserInfoResponse.class, description = "조회 성공"))
    ResponseEntity<ApiResponse<UserInfoResponse>> getMyInfo(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user);

    @Operation(summary = "내 역할 조회", description = "현재 로그인한 유저의 role(USER/PARTNER/ADMIN)을 반환합니다.")
    @ApiResponseExplanations(success = @ApiSuccessResponseExplanation(responseClass = RoleResponse.class, description = "조회 성공"))
    ResponseEntity<ApiResponse<RoleResponse>> getMyRole(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user);

    @Operation(summary = "이름 수정")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    description = "수정 성공"
            )
    )
    ResponseEntity<ApiResponse<Void>> updateName(
            @RequestBody @Valid UpdateNameRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user);

    @Operation(summary = "프로필 이미지 저장", description = "POST /api/v1/presigned-url로 발급받은 fileUrl을 전달해 프로필 이미지를 저장합니다.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    description = "저장 성공"
            ),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_FILE_URL)
            }
    )
    ResponseEntity<ApiResponse<Void>> updateProfileImage(
            @RequestBody @Valid ProfileImageRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user);

    @Operation(summary = "프로필 이미지 삭제", description = "프로필 이미지를 S3에서 삭제하고 초기화합니다.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    description = "삭제 성공"
            )
    )
    ResponseEntity<ApiResponse<Void>> deleteProfileImage(
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user);

    @Operation(summary = "FCM 토큰 등록", description = "푸시 알림을 위한 FCM 디바이스 토큰과 알림 종류별 수신 설정을 등록합니다. 앱 시작 시와 알림 설정을 바꿀 때 호출하세요.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    description = "등록 성공"
            )
    )
    ResponseEntity<ApiResponse<Void>> registerDeviceToken(
            @RequestBody @Valid DeviceTokenRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user);

    @Operation(summary = "FCM 토큰 해제", description = "푸시 알림을 위한 FCM 디바이스 토큰을 해제합니다. 로그아웃 시 호출하세요.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(
                    description = "해제 성공"
            )
    )
    ResponseEntity<ApiResponse<Void>> unregisterDeviceToken(
            @RequestBody @Valid DeviceTokenRequest request,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user);
}
