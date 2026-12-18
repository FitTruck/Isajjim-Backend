package kr.co.isajjim.domains.estimate.persistence.repository;

import jakarta.persistence.LockModeType;
import kr.co.isajjim.domains.estimate.domain.constant.AIStatus;
import kr.co.isajjim.domains.estimate.persistence.entity.Estimate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface EstimateRepository extends JpaRepository<Estimate, Long> {

    @Query("select e.user.id from Estimate e where e.id = :id")
    Optional<Long> findOwnerId(@Param("id") Long id);

    @Query("select e.aiStatus from Estimate e where e.id = :id and e.user.id = :userId")
    Optional<AIStatus> findStatusByIdAndUserId(@Param("id") Long id, @Param("userId") Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from Estimate e where e.id = :id")
    Optional<Estimate> findByIdForUpdate(@Param("id") Long id);

    @Query("select e.id from Estimate e where e.aiStatus in :statuses and e.createdDate < :cutoff order by e.id")
    List<Long> findIdsByStatusCreatedBefore(
            @Param("statuses") Collection<AIStatus> statuses,
            @Param("cutoff") LocalDateTime cutoff,
            Pageable pageable
    );

    @EntityGraph(attributePaths = {"startLocation", "endLocation"})
    @Query("select e from Estimate e where e.id = :id")
    Optional<Estimate> findDetailById(@Param("id") Long id);

    List<Estimate> findAllByUserId(Long userId);

    @Query("""
            SELECT e FROM Estimate e
            JOIN e.user u
            WHERE (:aiStatus IS NULL OR e.aiStatus = :aiStatus)
            AND (:keyword IS NULL
                OR u.name LIKE CONCAT('%', :keyword, '%')
                OR u.email LIKE CONCAT('%', :keyword, '%'))
            """)
    Page<Estimate> search(
            @Param("aiStatus") AIStatus aiStatus,
            @Param("keyword") String keyword,
            Pageable pageable
    );
}
