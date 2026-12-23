package kr.co.isajjim.domains.payment.persistence.repository;

import kr.co.isajjim.domains.payment.domain.constant.RefundStatus;
import kr.co.isajjim.domains.payment.persistence.entity.MovingRefund;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface MovingRefundRepository extends JpaRepository<MovingRefund, Long> {

    @Query("select r from MovingRefund r join fetch r.payment where r.id = :id")
    Optional<MovingRefund> findWithPayment(@Param("id") Long id);

    List<MovingRefund> findByPayment_IdOrderById(Long paymentId);

    @Query("select r.id from MovingRefund r where r.status = :status order by r.id")
    List<Long> findIdsByStatus(@Param("status") RefundStatus status, Pageable pageable);
}
