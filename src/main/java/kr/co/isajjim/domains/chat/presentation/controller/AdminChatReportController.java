package kr.co.isajjim.domains.chat.presentation.controller;

import jakarta.validation.Valid;
import kr.co.isajjim.domains.chat.application.dto.request.ChatReportResolveRequest;
import kr.co.isajjim.domains.chat.application.dto.response.AdminChatReportResponse;
import kr.co.isajjim.domains.chat.application.dto.response.ChatMessagePageResponse;
import kr.co.isajjim.domains.chat.application.usecase.ChatReportUseCase;
import kr.co.isajjim.domains.chat.domain.constant.ReportStatus;
import kr.co.isajjim.domains.chat.presentation.api.AdminChatReportApi;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin/chat-reports")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
public class AdminChatReportController implements AdminChatReportApi {

    private final ChatReportUseCase chatReportUseCase;

    @Override
    @GetMapping
    public ResponseEntity<ApiResponse<Page<AdminChatReportResponse>>> getReports(
            @RequestParam(required = false) ReportStatus status,
            Pageable pageable
    ) {
        Page<AdminChatReportResponse> response = chatReportUseCase.getReports(status, pageable);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @GetMapping("/{reportId}/messages")
    public ResponseEntity<ApiResponse<ChatMessagePageResponse>> getMessages(
            @PathVariable Long reportId,
            Pageable pageable
    ) {
        ChatMessagePageResponse response = chatReportUseCase.getMessages(reportId, pageable);
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }

    @Override
    @PostMapping("/{reportId}/resolve")
    public ResponseEntity<ApiResponse<AdminChatReportResponse>> resolve(
            @PathVariable Long reportId,
            @RequestBody @Valid ChatReportResolveRequest request
    ) {
        AdminChatReportResponse response = chatReportUseCase.resolve(reportId, request.resolution());
        return ResponseEntity.ok(ApiResponse.ofSuccess(ResponseCode.OK, response));
    }
}
