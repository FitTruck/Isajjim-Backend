package kr.co.isajjim.domains.payment.persistence.repository;

import kr.co.isajjim.domains.payment.persistence.entity.SettlementAccount;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SettlementAccountRepository extends JpaRepository<SettlementAccount, Long> {
}
