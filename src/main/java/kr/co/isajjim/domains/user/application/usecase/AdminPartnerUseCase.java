package kr.co.isajjim.domains.user.application.usecase;

import kr.co.isajjim.domains.quote.domain.service.QuoteClosingService;
import kr.co.isajjim.domains.user.application.mapper.PartnerProfileMapper;
import kr.co.isajjim.domains.user.application.request.MovingScalesRequest;
import kr.co.isajjim.domains.user.application.request.PartnerApprovalRequest;
import kr.co.isajjim.domains.user.application.response.PartnerProfileResponse;
import kr.co.isajjim.domains.user.domain.constant.ApprovalStatus;
import kr.co.isajjim.domains.user.domain.constant.Role;
import kr.co.isajjim.domains.user.domain.event.PartnerApprovalDecidedEvent;
import kr.co.isajjim.domains.user.domain.service.PartnerProfileService;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.entity.PartnerProfile;
import kr.co.isajjim.global.annotation.UseCase;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.annotation.Transactional;

@UseCase
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminPartnerUseCase {

    private final PartnerProfileService partnerProfileService;
    private final UserService userService;
    private final QuoteClosingService quoteClosingService;
    private final ApplicationEventPublisher eventPublisher;

    public Page<PartnerProfileResponse> getList(ApprovalStatus approvalStatus, String keyword, Pageable pageable) {
        return partnerProfileService.getList(approvalStatus, keyword, pageable)
                .map(PartnerProfileMapper::fromPartnerProfile);
    }

    @Transactional
    public PartnerProfileResponse decide(Long partnerProfileId, PartnerApprovalRequest request) {
        if (request.approvalStatus() == ApprovalStatus.PENDING) {
            throw new BaseException(ResponseCode.INVALID_APPROVAL_STATUS);
        }

        PartnerProfile partnerProfile = partnerProfileService.getForDecision(partnerProfileId);

        if (request.approvalStatus() == ApprovalStatus.APPROVED) {
            partnerProfileService.approve(partnerProfile);
            userService.updateRole(partnerProfile.getUser(), Role.PARTNER);
        } else {
            if (request.rejectionReason() == null || request.rejectionReason().isBlank()) {
                throw new BaseException(ResponseCode.REQUIRED_REJECTION_REASON);
            }
            partnerProfileService.reject(partnerProfile, request.rejectionReason());
            revokePartnerRole(partnerProfile);
        }

        eventPublisher.publishEvent(new PartnerApprovalDecidedEvent(
                partnerProfile.getUser().getId(),
                request.approvalStatus(),
                request.rejectionReason()
        ));

        return PartnerProfileMapper.fromPartnerProfile(partnerProfile);
    }

    @Transactional
    public PartnerProfileResponse updateMovingScales(Long partnerProfileId, MovingScalesRequest request) {
        PartnerProfile partnerProfile = partnerProfileService.getForDecision(partnerProfileId);
        partnerProfileService.updateMovingScales(partnerProfile, request.movingScales());
        return PartnerProfileMapper.fromPartnerProfile(partnerProfile);
    }

    @Transactional
    public void delete(Long partnerProfileId) {
        PartnerProfile partnerProfile = partnerProfileService.getForDecision(partnerProfileId);
        revokePartnerRole(partnerProfile);
        partnerProfileService.delete(partnerProfile);
    }

    private void revokePartnerRole(PartnerProfile profile) {
        if (profile.getUser().getRole() == Role.PARTNER) {
            userService.updateRole(profile.getUser(), Role.USER);
        }
        quoteClosingService.closeForRevokedPartner(profile.getUser().getId());
    }
}
