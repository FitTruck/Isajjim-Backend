package kr.co.isajjim.domains.payment.application.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record SettlementAccountResponse(
        @Schema(description = "은행 이름. 등록하지 않았으면 모든 값이 null", example = "국민은행")
        String bankName,

        @Schema(description = "뒤 네 자리만 보이는 계좌번호", example = "**********1234")
        String accountNumber,

        @Schema(description = "예금주", example = "이사찜익스프레스")
        String holderName
) {
}
