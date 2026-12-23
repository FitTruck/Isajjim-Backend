package kr.co.isajjim.domains.chat.persistence.entity;

import jakarta.persistence.*;
import kr.co.isajjim.domains.chat.domain.constant.ChatRole;
import kr.co.isajjim.domains.chat.domain.constant.ReportReason;
import kr.co.isajjim.domains.chat.domain.constant.ReportStatus;
import kr.co.isajjim.global.base.entity.BaseEntity;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

// 탈퇴한 뒤에도 신고 기록이 남도록 사용자는 FK 없이 ID로 참조한다.
@Entity
@Getter
@Table(name = "chat_report", indexes = {
        @Index(name = "idx_chat_report_room", columnList = "chat_room_id"),
        @Index(name = "idx_chat_report_status", columnList = "status")
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ChatReport extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "chat_report_id")
    private Long id;

    @Column(name = "chat_room_id", nullable = false)
    private Long chatRoomId;

    @Column(nullable = false)
    private Long reporterId;

    @Column(nullable = false)
    private Long reportedId;

    // 신고당한 사람이 이 대화에서 고객이었는지 업체였는지
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ChatRole reportedRole;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReportReason reason;

    @Column(length = 1000)
    private String detail;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReportStatus status;

    // 관리자가 남긴 처리 내용
    @Column(length = 1000)
    private String resolution;

    private LocalDateTime resolvedAt;

    public static ChatReport create(ChatRoom room, Long reporterId, ReportReason reason, String detail) {
        ChatReport report = new ChatReport();
        report.chatRoomId = room.getId();
        report.reporterId = reporterId;
        report.reportedId = room.getRecipientId(reporterId);
        report.reportedRole = room.getRoleOf(report.reportedId);
        report.reason = reason;
        report.detail = detail;
        report.status = ReportStatus.PENDING;
        return report;
    }

    public boolean isPending() {
        return status == ReportStatus.PENDING;
    }

    public void resolve(String resolution) {
        this.status = ReportStatus.RESOLVED;
        this.resolution = resolution;
        this.resolvedAt = LocalDateTime.now();
    }
}
