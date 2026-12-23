package kr.co.isajjim.domains.payment.persistence.entity;

import jakarta.persistence.*;
import kr.co.isajjim.global.base.entity.BaseEntity;
import kr.co.isajjim.global.utils.DatabaseEncryptionConverter;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@Table(name = "settlement_account")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SettlementAccount extends BaseEntity {

    private static final int VISIBLE_DIGITS = 4;

    @Id
    @Column(name = "partner_id")
    private Long partnerId;

    @Column(nullable = false, length = 50)
    private String bankName;

    @Convert(converter = DatabaseEncryptionConverter.class)
    @Column(nullable = false, length = 512)
    private String accountNumber;

    @Column(nullable = false, length = 100)
    private String holderName;

    public static SettlementAccount create(Long partnerId) {
        SettlementAccount account = new SettlementAccount();
        account.partnerId = partnerId;
        return account;
    }

    public void update(String bankName, String accountNumber, String holderName) {
        this.bankName = bankName;
        this.accountNumber = accountNumber;
        this.holderName = holderName;
    }

    public String maskedAccountNumber() {
        int hidden = accountNumber.length() - VISIBLE_DIGITS;
        return "*".repeat(hidden) + accountNumber.substring(hidden);
    }
}
