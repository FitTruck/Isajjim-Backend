package kr.co.isajjim.domains.payment.application.mapper;

import kr.co.isajjim.domains.payment.application.response.AdminSettlementResponse;
import kr.co.isajjim.domains.payment.application.response.SettlementAccountResponse;
import kr.co.isajjim.domains.payment.application.response.SettlementResponse;
import kr.co.isajjim.domains.payment.persistence.entity.Settlement;
import kr.co.isajjim.domains.payment.persistence.entity.SettlementAccount;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class PaymentMapper {

    public static SettlementResponse toSettlement(Settlement settlement) {
        return SettlementResponse.builder()
                .settlementId(settlement.getId())
                .quoteRequestId(settlement.getQuoteRequestId())
                .paidAmount(settlement.getPaidAmount())
                .feeAmount(settlement.getFeeAmount())
                .payoutAmount(settlement.getPayoutAmount())
                .status(settlement.getStatus())
                .dueDate(settlement.getDueDate())
                .paidOutAt(settlement.getPaidOutAt())
                .build();
    }

    public static AdminSettlementResponse toAdminSettlement(Settlement settlement, SettlementAccount account) {
        if (account == null) {
            return new AdminSettlementResponse(toSettlement(settlement), settlement.getPartnerId(),
                    settlement.getCompanyName(), null, null, null);
        }
        String accountNumber = settlement.isPending() ? account.getAccountNumber() : account.maskedAccountNumber();
        return new AdminSettlementResponse(toSettlement(settlement), settlement.getPartnerId(),
                settlement.getCompanyName(), account.getBankName(), accountNumber, account.getHolderName());
    }

    public static SettlementAccountResponse toAccount(SettlementAccount account) {
        return new SettlementAccountResponse(
                account.getBankName(), account.maskedAccountNumber(), account.getHolderName());
    }
}
