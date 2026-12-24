package kr.co.isajjim.domains.estimate.persistence.repository;

import jakarta.persistence.LockModeType;
import kr.co.isajjim.domains.estimate.application.response.AdminEstimateResponse;
import kr.co.isajjim.domains.estimate.application.response.EstimateItemResponse;
import kr.co.isajjim.domains.estimate.domain.constant.AIStatus;
import kr.co.isajjim.domains.estimate.persistence.entity.Estimate;
import kr.co.isajjim.domains.furniture.application.dto.FurnitureResponse;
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

    boolean existsByIdAndAiStatus(Long id, AIStatus aiStatus);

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
    List<Estimate> findAllByUserId(Long userId);

    // 목록에서는 사진·가구·품목을 영속성 컨텍스트에 등록하지 않는다.
    record ImageRow(Long estimateId, Long imageId, String url) {}
    record FurnitureRow(Long imageId, FurnitureResponse value) {}
    record ItemRow(Long estimateId, EstimateItemResponse value) {}

    @Query("""
            select i.estimate.id, i.id, i.imageUrl
            from Image i where i.estimate.user.id = :userId order by i.id
            """)
    List<ImageRow> findImages(@Param("userId") Long userId);

    @Query("""
            select new kr.co.isajjim.domains.estimate.persistence.repository.EstimateRepository$FurnitureRow(
                f.image.id, new kr.co.isajjim.domains.furniture.application.dto.FurnitureResponse(
                    f.id, f.label, f.type, f.quantity, f.centerX, f.centerY, f.width, f.height, f.depth, f.evidence))
            from Furniture f where f.image.estimate.user.id = :userId order by f.id
            """)
    List<FurnitureRow> findFurniture(@Param("userId") Long userId);

    @Query("""
            select new kr.co.isajjim.domains.estimate.persistence.repository.EstimateRepository$ItemRow(
                i.estimate.id, new kr.co.isajjim.domains.estimate.application.response.EstimateItemResponse(
                    i.category, i.type, i.quantity))
            from EstimateItem i where i.estimate.user.id = :userId order by i.id
            """)
    List<ItemRow> findItems(@Param("userId") Long userId);

    @EntityGraph(attributePaths = {"startLocation", "endLocation"})
    @Query("select e from Estimate e where e.id = :id")
    Optional<Estimate> findDetailById(@Param("id") Long id);

    @Query("""
            SELECT new kr.co.isajjim.domains.estimate.application.response.AdminEstimateResponse(
                e.id, u.id, u.name, u.email, e.aiStatus, e.preferredMovingDate, e.createdDate, e.updatedAt)
            FROM Estimate e JOIN e.user u
            WHERE (:aiStatus IS NULL OR e.aiStatus = :aiStatus)
            AND (:keyword IS NULL
                OR u.name LIKE CONCAT('%', :keyword, '%')
                OR u.email LIKE CONCAT('%', :keyword, '%'))
            """)
    Page<AdminEstimateResponse> search(
            @Param("aiStatus") AIStatus aiStatus,
            @Param("keyword") String keyword,
            Pageable pageable
    );
}
