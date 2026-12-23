package kr.co.isajjim.domains.chat.domain.service;

import kr.co.isajjim.domains.chat.domain.constant.ReportReason;
import kr.co.isajjim.domains.chat.domain.constant.ReportStatus;
import kr.co.isajjim.domains.chat.persistence.entity.ChatReport;
import kr.co.isajjim.domains.chat.persistence.entity.ChatRoom;
import kr.co.isajjim.domains.chat.persistence.repository.ChatReportRepository;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class ChatReportService {

    private final ChatReportRepository chatReportRepository;

    // 채팅방을 잠근 상태에서 호출해야 같은 신고가 두 번 접수되지 않는다.
    public void create(ChatRoom room, Long reporterId, ReportReason reason, String detail) {
        if (chatReportRepository.existsByChatRoomIdAndReporterIdAndStatus(
                room.getId(), reporterId, ReportStatus.PENDING)) {
            throw new BaseException(ResponseCode.DUPLICATE_CHAT_REPORT);
        }
        chatReportRepository.save(ChatReport.create(room, reporterId, reason, detail));
    }

    // 정렬 순서는 쿼리에 고정돼 있어 요청의 sort 값은 쓰지 않는다.
    public Page<ChatReport> getAll(ReportStatus status, Pageable pageable) {
        return chatReportRepository.findAllByStatus(status,
                PageRequest.of(pageable.getPageNumber(), pageable.getPageSize()));
    }

    public ChatReport get(Long reportId) {
        return chatReportRepository.findById(reportId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_CHAT_REPORT));
    }

    public ChatReport resolve(Long reportId, String resolution) {
        ChatReport report = chatReportRepository.findByIdForUpdate(reportId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_CHAT_REPORT));
        if (!report.isPending()) {
            throw new BaseException(ResponseCode.ALREADY_RESOLVED_CHAT_REPORT);
        }
        report.resolve(resolution);
        return report;
    }
}
