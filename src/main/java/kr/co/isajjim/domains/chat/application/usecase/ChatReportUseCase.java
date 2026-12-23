package kr.co.isajjim.domains.chat.application.usecase;

import kr.co.isajjim.domains.chat.application.dto.request.ChatReportRequest;
import kr.co.isajjim.domains.chat.application.dto.response.AdminChatReportResponse;
import kr.co.isajjim.domains.chat.application.dto.response.ChatMessagePageResponse;
import kr.co.isajjim.domains.chat.domain.constant.ReportStatus;
import kr.co.isajjim.domains.chat.domain.service.ChatReportService;
import kr.co.isajjim.domains.chat.domain.service.ChatService;
import kr.co.isajjim.domains.chat.persistence.entity.ChatReport;
import kr.co.isajjim.global.annotation.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

@UseCase
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ChatReportUseCase {

    private final ChatReportService chatReportService;
    private final ChatService chatService;

    @Transactional
    public void report(Long roomId, Long reporterId, ChatReportRequest request) {
        chatReportService.create(chatService.getRoomForUpdate(roomId, reporterId), reporterId,
                request.reason(), request.detail());
    }

    public Page<AdminChatReportResponse> getReports(ReportStatus status, Pageable pageable) {
        return chatReportService.getAll(status, pageable).map(AdminChatReportResponse::from);
    }

    // 관리자는 신고된 대화만 볼 수 있다.
    public ChatMessagePageResponse getMessages(Long reportId, Pageable pageable) {
        ChatReport report = chatReportService.get(reportId);
        return ChatMessagePageResponse.from(chatService.getMessages(report.getChatRoomId(), report.getReporterId(),
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize())));
    }

    @Transactional
    public AdminChatReportResponse resolve(Long reportId, String resolution) {
        return AdminChatReportResponse.from(chatReportService.resolve(reportId, resolution));
    }
}
