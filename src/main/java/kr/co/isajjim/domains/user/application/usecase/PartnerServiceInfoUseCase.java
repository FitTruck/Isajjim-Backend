package kr.co.isajjim.domains.user.application.usecase;

import kr.co.isajjim.domains.quote.domain.service.QuoteNotifier;
import kr.co.isajjim.domains.quote.domain.service.QuoteService;
import kr.co.isajjim.domains.quote.domain.service.UnavailableQuotes;
import kr.co.isajjim.domains.quote.persistence.entity.PartnerQuote;
import kr.co.isajjim.domains.user.application.mapper.PartnerProfileMapper;
import kr.co.isajjim.domains.user.application.request.MovingScalesRequest;
import kr.co.isajjim.domains.user.application.request.PartnerServiceInfoRequest;
import kr.co.isajjim.domains.user.application.response.PartnerProfileResponse;
import kr.co.isajjim.domains.user.domain.service.PartnerProfileService;
import kr.co.isajjim.domains.user.persistence.entity.PartnerProfile;
import kr.co.isajjim.global.annotation.UseCase;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@UseCase
@RequiredArgsConstructor
public class PartnerServiceInfoUseCase {

    private final PartnerProfileService partnerProfileService;
    private final QuoteService quoteService;
    private final QuoteNotifier quoteNotifier;

    // 잠금을 기다리는 동안 확정된 예약까지 보도록 READ_COMMITTED로 읽는다.
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public PartnerProfileResponse update(Long userId, PartnerServiceInfoRequest request) {
        PartnerProfile partnerProfile = partnerProfileService.getApprovedByUserIdForUpdate(userId);
        if (request.closedDates() != null) {
            quoteService.validateNotBooked(userId, request.closedDates().stream()
                    .filter(date -> !partnerProfile.getClosedDates().contains(date)).toList());
        }
        List<PartnerQuote> sent = quoteService.getOpenSentQuotes(userId);
        UnavailableQuotes before = quoteService.getUnavailableQuotes(sent);
        partnerProfileService.updateServiceInfo(partnerProfile, request);
        UnavailableQuotes after = quoteService.getUnavailableQuotes(sent);
        sent.stream()
                .filter(quote -> !before.contains(quote) && after.contains(quote))
                .forEach(quoteNotifier::notifyUnavailable);
        return PartnerProfileMapper.fromPartnerProfile(partnerProfile);
    }

    @Transactional
    public PartnerProfileResponse updateMovingScales(Long userId, MovingScalesRequest request) {
        PartnerProfile partnerProfile = partnerProfileService.getApprovedByUserIdForUpdate(userId);
        partnerProfileService.updateMovingScalesByPartner(partnerProfile, request.movingScales());
        return PartnerProfileMapper.fromPartnerProfile(partnerProfile);
    }
}
