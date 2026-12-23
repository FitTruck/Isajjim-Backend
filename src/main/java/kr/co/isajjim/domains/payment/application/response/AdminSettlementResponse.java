package kr.co.isajjim.domains.payment.application.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record AdminSettlementResponse(
        @Schema(description = "정산 내용")
        SettlementResponse settlement,

        @Schema(description = "업체 유저 ID", example = "1")
        Long partnerId,

        @Schema(description = "업체명", example = "이사찜익스프레스")
        String companyName,

        @Schema(description = "은행 이름. 계좌를 등록하지 않았으면 null", example = "국민은행")
        String bankName,

        @Schema(description = "계좌번호. 지급한 정산에서는 뒤 네 자리만 보입니다.", example = "12345678901234")
        String accountNumber,

        @Schema(description = "예금주", example = "이사찜익스프레스")
        String holderName
) {
}
