package kr.co.isajjim.domains.chat.persistence.repository;

import jakarta.persistence.LockModeType;
import kr.co.isajjim.domains.chat.domain.constant.ReportStatus;
import kr.co.isajjim.domains.chat.persistence.entity.ChatReport;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface ChatReportRepository extends JpaRepository<ChatReport, Long> {

    boolean existsByChatRoomIdAndReporterIdAndStatus(Long chatRoomId, Long reporterId, ReportStatus status);

    @Query("select r from ChatReport r where :status is null or r.status = :status order by r.id desc")
    Page<ChatReport> findAllByStatus(@Param("status") ReportStatus status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ChatReport r where r.id = :id")
    Optional<ChatReport> findByIdForUpdate(@Param("id") Long id);
}
