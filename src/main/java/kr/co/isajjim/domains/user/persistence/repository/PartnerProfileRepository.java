package kr.co.isajjim.domains.user.persistence.repository;

import jakarta.persistence.LockModeType;
import kr.co.isajjim.domains.user.domain.constant.ApprovalStatus;
import kr.co.isajjim.domains.user.domain.constant.MovingScale;
import kr.co.isajjim.domains.user.domain.constant.ServiceRegion;
import kr.co.isajjim.domains.user.persistence.entity.PartnerProfile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface PartnerProfileRepository extends JpaRepository<PartnerProfile, Long> {

    Optional<PartnerProfile> findByUser_Id(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PartnerProfile p JOIN FETCH p.user WHERE p.id = :id")
    Optional<PartnerProfile> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PartnerProfile p WHERE p.user.id = :userId")
    Optional<PartnerProfile> findByUserIdForUpdate(@Param("userId") Long userId);

    boolean existsByUser_Id(Long userId);

    @Query("""
            SELECT p FROM PartnerProfile p
            WHERE (:approvalStatus IS NULL OR p.approvalStatus = :approvalStatus)
            AND (:keyword IS NULL
                OR p.companyName LIKE CONCAT('%', :keyword, '%')
                OR p.representativeName LIKE CONCAT('%', :keyword, '%'))
            """)
    Page<PartnerProfile> search(
            @Param("approvalStatus") ApprovalStatus approvalStatus,
            @Param("keyword") String keyword,
            Pageable pageable
    );

    @Query("select p from PartnerProfile p join fetch p.user where p.user.id in :userIds")
    List<PartnerProfile> findByUserIds(@Param("userIds") Collection<Long> userIds);

    @Query("""
            select p from PartnerProfile p join fetch p.user
            where p.approvalStatus = :approvalStatus and p.user.id <> :customerId
            and :movingScale member of p.movingScales
            and :startRegion member of p.serviceRegions
            and :dayOfWeek member of p.availableDays
            and :movingDate not member of p.closedDates
            """)
    List<PartnerProfile> findAvailable(
            @Param("approvalStatus") ApprovalStatus approvalStatus,
            @Param("customerId") Long customerId,
            @Param("movingScale") MovingScale movingScale,
            @Param("startRegion") ServiceRegion startRegion,
            @Param("dayOfWeek") DayOfWeek dayOfWeek,
            @Param("movingDate") LocalDate movingDate
    );
}
