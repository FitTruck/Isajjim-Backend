package kr.co.isajjim.infra.toss.application.dto;

public record TossCancelRequest(
        String cancelReason,
        Long cancelAmount
) {
}
