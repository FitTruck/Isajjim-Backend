package kr.co.isajjim.domains.chat.presentation.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import kr.co.isajjim.domains.chat.application.dto.request.ChatReportResolveRequest;
import kr.co.isajjim.domains.chat.application.dto.response.AdminChatReportResponse;
import kr.co.isajjim.domains.chat.application.dto.response.ChatMessagePageResponse;
import kr.co.isajjim.domains.chat.domain.constant.ReportStatus;
import kr.co.isajjim.global.annotation.swagger.*;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;

@Tag(name = "Admin Chat Report", description = "관리자 - 채팅 신고 API")
public interface AdminChatReportApi {

    @Operation(summary = "신고 목록", description = "최근 신고부터 조회합니다. sort는 지원하지 않습니다.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(responseClass = AdminChatReportResponse.class, description = "처리 성공"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN)
            }
    )
    @PageableAsQueryParam
    ResponseEntity<ApiResponse<Page<AdminChatReportResponse>>> getReports(
            @RequestParam(required = false) ReportStatus status,
            @Parameter(hidden = true) Pageable pageable
    );

    @Operation(summary = "신고된 대화 조회", description = "신고된 채팅방의 메시지를 최근 순으로 조회합니다. sort는 지원하지 않습니다.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(responseClass = ChatMessagePageResponse.class, description = "처리 성공"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_CHAT_REPORT)
            }
    )
    @PageableAsQueryParam
    ResponseEntity<ApiResponse<ChatMessagePageResponse>> getMessages(
            @PathVariable Long reportId,
            @Parameter(hidden = true) Pageable pageable
    );

    @Operation(summary = "신고 처리 완료", description = "처리 내용을 기록합니다. 업체 승인 취소 같은 조치는 해당 API로 따로 합니다.")
    @ApiResponseExplanations(
            success = @ApiSuccessResponseExplanation(responseClass = AdminChatReportResponse.class, description = "처리 성공"),
            errors = {
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.FORBIDDEN),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.NOT_FOUND_CHAT_REPORT),
                    @ApiErrorResponseExplanation(exceptionCode = ResponseCode.ALREADY_RESOLVED_CHAT_REPORT)
            }
    )
    ResponseEntity<ApiResponse<AdminChatReportResponse>> resolve(
            @PathVariable Long reportId,
            @RequestBody @Valid ChatReportResolveRequest request
    );
}
