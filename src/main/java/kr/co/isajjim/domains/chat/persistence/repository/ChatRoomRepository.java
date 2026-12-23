package kr.co.isajjim.domains.chat.persistence.repository;

import jakarta.persistence.LockModeType;
import kr.co.isajjim.domains.chat.application.dto.response.ChatRoomResponse;
import kr.co.isajjim.domains.chat.persistence.entity.ChatRoom;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ChatRoomRepository extends JpaRepository<ChatRoom, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from ChatRoom r where r.id = :roomId")
    Optional<ChatRoom> findForUpdate(@Param("roomId") Long roomId);

    @Query("SELECT r FROM ChatRoom r WHERE (r.creatorId = :id1 AND r.targetId = :id2) OR (r.creatorId = :id2 AND r.targetId = :id1)")
    Optional<ChatRoom> findByParticipants(@Param("id1") Long id1, @Param("id2") Long id2);

    @Modifying(flushAutomatically = true)
    @Query("""
            update ChatRoom r set r.partnerId = :partnerId
            where (r.creatorId = :partnerId and r.targetId = :customerId)
                or (r.creatorId = :customerId and r.targetId = :partnerId)
            """)
    void assignPartner(@Param("partnerId") Long partnerId, @Param("customerId") Long customerId);

    // 어느 한쪽이라도 차단한 상대의 유저 ID
    @Query("""
            select case when r.creatorId = :userId then r.targetId else r.creatorId end from ChatRoom r
            where (r.creatorId = :userId or r.targetId = :userId)
            and (r.blockedByCreator = true or r.blockedByTarget = true)
            """)
    List<Long> findBlockedCounterparts(@Param("userId") Long userId);

    @Query("""
            SELECT COUNT(r) > 0 FROM ChatRoom r
            WHERE r.id = :roomId AND (r.creatorId = :userId OR r.targetId = :userId)
            """)
    boolean existsParticipant(@Param("roomId") Long roomId, @Param("userId") Long userId);

    @Query("""
            SELECT new kr.co.isajjim.domains.chat.application.dto.response.ChatRoomResponse(
                r.id, r.creatorId, r.targetId,
                CASE WHEN u.id IS NULL THEN '탈퇴한 사용자' WHEN p.companyName IS NOT NULL THEN p.companyName ELSE u.name END,
                u.profileImageUrl, r.lastMessageContent, r.lastMessageAt,
                CASE WHEN r.creatorId = :id THEN r.creatorUnreadCount ELSE r.targetUnreadCount END,
                CASE WHEN r.partnerId = :id THEN kr.co.isajjim.domains.chat.domain.constant.ChatRole.PARTNER
                    ELSE kr.co.isajjim.domains.chat.domain.constant.ChatRole.CUSTOMER END,
                CASE WHEN r.creatorId = :id THEN r.blockedByCreator ELSE r.blockedByTarget END)
            FROM ChatRoom r LEFT JOIN UserEntity u ON u.id =
                CASE WHEN r.creatorId = :id THEN r.targetId ELSE r.creatorId END
                LEFT JOIN PartnerProfile p ON p.user.id = u.id AND p.user.id = r.partnerId
                    AND p.approvalStatus = kr.co.isajjim.domains.user.domain.constant.ApprovalStatus.APPROVED
            WHERE (r.creatorId = :id OR r.targetId = :id) AND (:roomId IS NULL OR r.id = :roomId)
            ORDER BY r.lastMessageAt DESC, r.id DESC
            """)
    List<ChatRoomResponse> findViewsByParticipant(@Param("id") Long id, @Param("roomId") Long roomId);
}
