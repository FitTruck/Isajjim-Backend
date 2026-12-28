package kr.co.isajjim.domains.user.domain.event;

import kr.co.isajjim.domains.user.domain.constant.ApprovalStatus;

public record PartnerApprovalDecidedEvent(
        Long userId,
        ApprovalStatus approvalStatus,
        String rejectionReason
) {
    public static final String TITLE = "파트너 신청 결과 안내";

    public String body() {
        return switch (approvalStatus) {
            case APPROVED -> "파트너 신청이 승인되었습니다.";
            case REJECTED -> "파트너 신청이 반려되었습니다. 사유: " + rejectionReason;
            case PENDING -> throw new IllegalStateException("PENDING 상태는 알림 대상이 아닙니다.");
        };
    }
}
