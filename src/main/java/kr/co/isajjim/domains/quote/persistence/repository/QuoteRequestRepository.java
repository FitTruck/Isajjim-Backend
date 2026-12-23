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
            select r from QuoteRequest r
            where r.customerId = :customerId and (:estimateId is null or r.estimateId = :estimateId)
            order by r.id desc
            """)
    Page<QuoteRequest> findByCustomer(@Param("customerId") Long customerId, @Param("estimateId") Long estimateId,
                                      Pageable pageable);
}
