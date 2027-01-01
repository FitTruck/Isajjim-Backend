package kr.co.isajjim.domains.quote.persistence.repository;

import jakarta.persistence.LockModeType;
import kr.co.isajjim.domains.quote.domain.constant.QuoteRequestStatus;
import kr.co.isajjim.domains.quote.persistence.entity.QuoteRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface QuoteRequestRepository extends JpaRepository<QuoteRequest, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from QuoteRequest r where r.id = :id")
    Optional<QuoteRequest> findByIdForUpdate(@Param("id") Long id);

    Optional<QuoteRequest> findByIdAndCustomerId(Long id, Long customerId);

    boolean existsByEstimateIdAndStatusNot(Long estimateId, QuoteRequestStatus status);

    boolean existsByCustomerIdAndStatus(Long customerId, QuoteRequestStatus status);

    long countByCustomerIdAndCreatedDateAfter(Long customerId, LocalDateTime after);

    @Query("select r.id from QuoteRequest r where r.customerId = :customerId and r.status = :status order by r.id")
    List<Long> findIdsByCustomerIdAndStatus(@Param("customerId") Long customerId,
                                            @Param("status") QuoteRequestStatus status);

    @Query("""
            select r.id from QuoteRequest r
            where r.status = kr.co.isajjim.domains.quote.domain.constant.QuoteRequestStatus.RESERVED
            and r.paymentDueAt <= :before order by r.paymentDueAt
            """)
    List<Long> findIdsByPaymentDueBefore(@Param("before") LocalDateTime before);

    // 완료 확인을 요청받고 하루가 지나도록 답이 없는 예약
    @Query("""
            select r.id from QuoteRequest r
            where r.status = kr.co.isajjim.domains.quote.domain.constant.QuoteRequestStatus.RESERVED
            and r.completionRequestedAt <= :before and r.issueReportedAt is null order by r.completionRequestedAt
            """)
    List<Long> findIdsAwaitingCompletion(@Param("before") LocalDateTime before);

    @Query("""
            select r from QuoteRequest r
            where r.status = kr.co.isajjim.domains.quote.domain.constant.QuoteRequestStatus.RESERVED
            and r.issueReportedAt is not null order by r.issueReportedAt, r.id
            """)
    Page<QuoteRequest> findWithOpenIssue(Pageable pageable);

    @Query("""
            select r from QuoteRequest r
            where r.customerId = :customerId and (:estimateId is null or r.estimateId = :estimateId)
            order by r.id desc
            """)
    Page<QuoteRequest> findByCustomer(@Param("customerId") Long customerId, @Param("estimateId") Long estimateId,
                                      Pageable pageable);
}
