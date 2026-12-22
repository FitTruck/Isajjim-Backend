package kr.co.isajjim.domains.user.persistence.repository;

import jakarta.persistence.LockModeType;
import kr.co.isajjim.domains.user.domain.constant.ApprovalStatus;
import kr.co.isajjim.domains.user.persistence.entity.PartnerProfile;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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


}
