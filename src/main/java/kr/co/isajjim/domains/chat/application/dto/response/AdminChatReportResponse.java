package kr.co.isajjim.domains.chat.application.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import kr.co.isajjim.domains.chat.domain.constant.ChatRole;
import kr.co.isajjim.domains.chat.domain.constant.ReportReason;
import kr.co.isajjim.domains.chat.domain.constant.ReportStatus;
import kr.co.isajjim.domains.chat.persistence.entity.ChatReport;

import java.time.LocalDateTime;

public record AdminChatReportResponse(
        @Schema(description = "신고 ID", example = "1")
        Long reportId,

        @Schema(description = "채팅방 ID", example = "1")
        Long roomId,

        @Schema(description = "신고한 유저 ID", example = "3")
        Long reporterId,

        @Schema(description = "신고당한 유저 ID", example = "7")
        Long reportedId,

        @Schema(description = "신고당한 사람이 고객인지 업체인지", example = "PARTNER")
        ChatRole reportedRole,

        @Schema(description = "신고 이유", example = "OFF_APP_DEAL")
        ReportReason reason,

        @Schema(description = "자세한 설명")
        String detail,

        @Schema(description = "처리 상태", example = "PENDING")
        ReportStatus status,

        @Schema(description = "처리 내용")
        String resolution,

        @Schema(description = "처리한 시각")
        LocalDateTime resolvedAt,

        @Schema(description = "신고한 시각")
        LocalDateTime createdDate
) {
    public static AdminChatReportResponse from(ChatReport report) {
        return new AdminChatReportResponse(report.getId(), report.getChatRoomId(), report.getReporterId(),
                report.getReportedId(), report.getReportedRole(), report.getReason(), report.getDetail(),
                report.getStatus(), report.getResolution(), report.getResolvedAt(), report.getCreatedDate());
    }
}
