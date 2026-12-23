package kr.co.isajjim.domains.payment.persistence.repository;

import jakarta.persistence.LockModeType;
import kr.co.isajjim.domains.payment.domain.constant.SettlementStatus;
import kr.co.isajjim.domains.payment.persistence.entity.Settlement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface SettlementRepository extends JpaRepository<Settlement, Long> {

    @Query("select s from Settlement s where s.partnerId = :partnerId and (:status is null or s.status = :status) "
            + "order by s.id desc")
    Page<Settlement> findByPartner(@Param("partnerId") Long partnerId, @Param("status") SettlementStatus status,
                                   Pageable pageable);

    @Query("select s from Settlement s where :status is null or s.status = :status order by s.dueDate, s.id")
    Page<Settlement> findAllByStatus(@Param("status") SettlementStatus status, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Settlement s where s.id = :id")
    Optional<Settlement> findByIdForUpdate(@Param("id") Long id);

    boolean existsByPartnerIdAndStatus(Long partnerId, SettlementStatus status);
}
