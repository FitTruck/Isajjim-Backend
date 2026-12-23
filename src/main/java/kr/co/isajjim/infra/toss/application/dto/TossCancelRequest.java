package kr.co.isajjim.infra.toss.application.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

// cancelAmount가 없으면 전액 취소한다.
@JsonInclude(JsonInclude.Include.NON_NULL)
public record TossCancelRequest(
        String cancelReason,
        Long cancelAmount
) {
}
