package kr.co.isajjim.domains.credit.persistence.entity;

import jakarta.persistence.*;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.global.base.entity.BaseEntity;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import org.hibernate.annotations.ColumnDefault;
import lombok.*;

@Entity
@Getter
@Table(name = "credit_balances")
@Builder(access = AccessLevel.PACKAGE)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CreditBalance extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "credit_balance_id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private UserEntity user;

    private Long balance;

    // 취소 결과가 확정되기 전에는 원장 잔액을 유지하고 사용 가능액만 줄인다.
    @Column(name = "reserved_credits", nullable = false)
    @ColumnDefault("0")
    private long reservedCredits;

    public long available() {
        return balance - reservedCredits;
    }

    public static CreditBalance createEmpty(UserEntity user) {
        return CreditBalance.builder()
                .user(user)
                .balance(0L)
                .build();
    }

    public void increase(Long amount) {
        requirePositive(amount);
        balance = Math.addExact(balance, amount);
    }

    public void decrease(Long amount) {
        checkAvailable(amount);
        balance -= amount;
    }

    public void reserve(Long amount) {
        checkAvailable(amount);
        reservedCredits += amount;
    }

    public void settleRefund(Long amount) {
        requirePositive(amount);
        if (reservedCredits < amount || balance < amount) {
            throw new IllegalStateException("환불 대기 잔액이 부족합니다.");
        }
        reservedCredits -= amount;
        balance -= amount;
    }

    private void checkAvailable(Long amount) {
        requirePositive(amount);
        if (available() < amount) {
            throw new BaseException(ResponseCode.INSUFFICIENT_CREDIT);
        }
    }

    private void requirePositive(Long amount) {
        if (amount == null || amount <= 0) {
            throw new IllegalArgumentException("크레딧 수량은 0보다 커야 합니다.");
        }
    }
}
