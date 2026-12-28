package kr.co.isajjim.domains.notification.presentation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import kr.co.isajjim.domains.notification.application.dto.response.NotificationPageResponse;
import kr.co.isajjim.domains.notification.application.dto.response.UnreadNotificationCountResponse;
import kr.co.isajjim.domains.notification.domain.constant.NotificationTarget;
import kr.co.isajjim.global.annotation.swagger.ApiErrorResponseExplanation;
import kr.co.isajjim.global.annotation.swagger.ApiResponseExplanations;
import kr.co.isajjim.global.annotation.swagger.ApiSuccessResponseExplanation;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Notification", description = "받은 알림 목록 API")
public interface NotificationApi {

    @Operation(summary = "알림 목록 조회", description = "최근 90일 동안 받은 알림을 최신순으로 조회합니다. 채팅 메시지는 포함하지 않습니다. 업체 앱은 target=PARTNER로 조회합니다.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(responseClass = NotificationPageResponse.class, description = "목록 조회 성공"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.INVALID_METHOD_ARGUMENT)
            }
    )
    ResponseEntity<ApiResponse<NotificationPageResponse>> getNotifications(
            @Parameter(description = "알림을 볼 앱") @RequestParam(defaultValue = "CUSTOMER") NotificationTarget target,
            @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "한 번에 가져올 개수. 최대 100") @RequestParam(defaultValue = "30") int size,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(summary = "안 읽은 알림 개수 조회", description = "종 버튼에 표시할 개수입니다. 채팅 메시지는 세지 않습니다.")
    @ApiResponseExplanations(success = @ApiSuccessResponseExplanation(responseClass = UnreadNotificationCountResponse.class, description = "개수 조회 성공"))
    ResponseEntity<ApiResponse<UnreadNotificationCountResponse>> getUnreadCount(
            @Parameter(description = "알림을 볼 앱") @RequestParam(defaultValue = "CUSTOMER") NotificationTarget target,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );

    @Operation(summary = "알림 읽음 처리", description = "내 알림 하나를 읽음으로 바꿉니다. 이미 읽은 알림에 다시 요청해도 됩니다.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(description = "읽음 처리 성공"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_NOTIFICATION)
            }
    )
    ResponseEntity<ApiResponse<Void>> markAsRead(
            @PathVariable Long notificationId,
            @Parameter(hidden = true) @AuthenticationPrincipal CustomUserDetails user
    );
}
