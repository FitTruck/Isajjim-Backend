package kr.co.isajjim.domains.user.application.usecase;

import kr.co.isajjim.domains.user.application.mapper.PartnerProfileMapper;
import kr.co.isajjim.domains.user.application.request.PartnerServiceInfoRequest;
import kr.co.isajjim.domains.user.application.response.PartnerProfileResponse;
import kr.co.isajjim.domains.user.domain.service.PartnerProfileService;
import kr.co.isajjim.domains.user.persistence.entity.PartnerProfile;
import kr.co.isajjim.global.annotation.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;

@UseCase
@RequiredArgsConstructor
public class PartnerServiceInfoUseCase {

    private final PartnerProfileService partnerProfileService;

    @Transactional
    public PartnerProfileResponse update(Long userId, PartnerServiceInfoRequest request) {
        PartnerProfile partnerProfile = partnerProfileService.getApprovedByUserIdForUpdate(userId);
        partnerProfileService.updateServiceInfo(partnerProfile, request);
        return PartnerProfileMapper.fromPartnerProfile(partnerProfile);
    }
}
