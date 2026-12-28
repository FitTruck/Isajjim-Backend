package kr.co.isajjim.domains.credit.persistence.repository;

import jakarta.persistence.LockModeType;
import kr.co.isajjim.domains.credit.application.response.AdminCreditBalanceOverviewResponse;
import kr.co.isajjim.domains.credit.persistence.entity.CreditBalance;
import kr.co.isajjim.domains.user.domain.constant.ApprovalStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CreditBalanceRepository extends JpaRepository<CreditBalance, Long> {

    @Query("""
            SELECT new kr.co.isajjim.domains.credit.application.response.AdminCreditBalanceOverviewResponse(
                p.user.id, p.companyName, p.representativeName, COALESCE(b.balance - b.reservedCredits, 0L))
            FROM PartnerProfile p LEFT JOIN CreditBalance b ON b.user = p.user
            WHERE p.approvalStatus = :status
              AND (:keyword IS NULL OR p.companyName LIKE CONCAT('%', :keyword, '%')
                  OR p.representativeName LIKE CONCAT('%', :keyword, '%'))
            """)
    Page<AdminCreditBalanceOverviewResponse> findOverviews(@Param("status") ApprovalStatus status,
                                                     @Param("keyword") String keyword, Pageable pageable);

    // 잔액 조회 전용 (GET 응답 등). 락을 걸거나 행을 생성하지 않는다.
    Optional<CreditBalance> findByUser_Id(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT b FROM CreditBalance b WHERE b.user.id = :userId")
    Optional<CreditBalance> findByUser_IdForUpdate(@Param("userId") Long userId);
}
