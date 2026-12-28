package kr.co.isajjim.domains.credit.persistence.repository;

import kr.co.isajjim.domains.credit.application.response.AdminCreditTransactionResponse;
import kr.co.isajjim.domains.credit.persistence.entity.CreditTransaction;
import kr.co.isajjim.domains.user.domain.constant.ApprovalStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CreditTransactionRepository extends JpaRepository<CreditTransaction, Long> {

    Page<CreditTransaction> findByUser_Id(Long userId, Pageable pageable);

    @Query("""
            SELECT new kr.co.isajjim.domains.credit.application.response.AdminCreditTransactionResponse(
                t.id, u.id, u.name, u.email, t.type, t.creditAmount, t.balanceAfter,
                t.referenceType, t.referenceId, t.createdDate)
            FROM CreditTransaction t JOIN t.user u
            WHERE :keyword IS NULL OR EXISTS (
                SELECT 1 FROM PartnerProfile p WHERE p.user = u AND p.approvalStatus = :status
                  AND (p.companyName LIKE CONCAT('%', :keyword, '%')
                      OR p.representativeName LIKE CONCAT('%', :keyword, '%')))
            """)
    Page<AdminCreditTransactionResponse> findOverviews(@Param("status") ApprovalStatus status,
                                                  @Param("keyword") String keyword, Pageable pageable);
}
