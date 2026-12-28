package kr.co.isajjim.domains.notification.persistence.repository;

import kr.co.isajjim.domains.notification.domain.constant.NotificationTarget;
import kr.co.isajjim.domains.notification.persistence.entity.UserNotification;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;

public interface UserNotificationRepository extends JpaRepository<UserNotification, Long> {

    Slice<UserNotification> findByRecipientIdAndTargetOrderByIdDesc(
            Long recipientId, NotificationTarget target, Pageable pageable);

    long countByRecipientIdAndTargetAndReadFalse(Long recipientId, NotificationTarget target);

    @Modifying
    @Query("update UserNotification n set n.read = true where n.id = :id and n.recipientId = :recipientId")
    int updateRead(@Param("id") Long id, @Param("recipientId") Long recipientId);

    @Modifying
    @Query("delete from UserNotification n where n.recipientId = :recipientId")
    void deleteByRecipient(@Param("recipientId") Long recipientId);

    @Modifying
    @Query("delete from UserNotification n where n.createdDate < :cutoff")
    int deleteCreatedBefore(@Param("cutoff") LocalDateTime cutoff);
}
