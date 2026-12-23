package kr.co.isajjim.domains.payment.persistence.repository;

import jakarta.persistence.LockModeType;
import kr.co.isajjim.domains.payment.domain.constant.MovingPaymentStatus;
import kr.co.isajjim.domains.payment.persistence.entity.MovingPayment;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MovingPaymentRepository extends JpaRepository<MovingPayment, Long> {

    // 요청을 잠그기 전에 결제 엔티티를 읽으면 잠근 뒤에도 옛 값이 남으므로 ID만 읽는다.
    @Query("select p.quoteRequestId from MovingPayment p where p.orderId = :orderId")
    Optional<Long> findQuoteRequestIdByOrderId(@Param("orderId") String orderId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from MovingPayment p where p.quoteRequestId = :quoteRequestId order by p.id")
    List<MovingPayment> findByQuoteRequestIdForUpdate(@Param("quoteRequestId") Long quoteRequestId);

    List<MovingPayment> findByQuoteRequestIdIn(Collection<Long> quoteRequestIds);

    List<MovingPayment> findByStatusOrderByConfirmStartedAt(MovingPaymentStatus status, Pageable pageable);
}
