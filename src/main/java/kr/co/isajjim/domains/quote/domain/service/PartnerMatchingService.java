package kr.co.isajjim.domains.quote.domain.service;

import kr.co.isajjim.domains.chat.persistence.repository.ChatRoomRepository;
import kr.co.isajjim.domains.estimate.domain.constant.TruckFleet;
import kr.co.isajjim.domains.quote.persistence.entity.QuoteRequest;
import kr.co.isajjim.domains.quote.persistence.repository.PartnerQuoteRepository;
import kr.co.isajjim.domains.quote.persistence.repository.PartnerQuoteRepository.BookedDay;
import kr.co.isajjim.domains.quote.persistence.repository.PartnerQuoteRepository.PartnerAmount;
import kr.co.isajjim.domains.user.domain.constant.ApprovalStatus;
import kr.co.isajjim.domains.user.domain.constant.ServiceRegion;
import kr.co.isajjim.domains.user.persistence.entity.PartnerProfile;
import kr.co.isajjim.domains.user.persistence.repository.PartnerProfileRepository;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PartnerMatchingService {

    private static final int MAX_PARTNERS = 20;
    private static final int FAIRNESS_DAYS = 7;

    private final PartnerProfileRepository partnerProfileRepository;
    private final PartnerQuoteRepository partnerQuoteRepository;
    private final ChatRoomRepository chatRoomRepository;

    // 규모, 출발 지역, 보유 트럭이 맞고 그날 쉬거나 예약이 없으며 고객과 서로 차단하지 않은 업체만 고른다.
    // 도착 지역도 다니는 업체, 출발지와 같은 시·군·구 업체, 최근 7일간 요청을 적게 받은 업체 순으로 추천한다.
    public List<Long> recommend(QuoteRequest request, TruckFleet requiredTrucks) {
        ServiceRegion startRegion = region(request.getStartArea());
        ServiceRegion endRegion = region(request.getEndArea());
        List<PartnerProfile> candidates = partnerProfileRepository.findAvailable(ApprovalStatus.APPROVED,
                request.getCustomerId(), request.getMovingScale(), startRegion);
        if (candidates.isEmpty()) {
            return List.of();
        }

        List<Long> partnerIds = candidates.stream().map(PartnerMatchingService::partnerId).toList();
        Set<Long> booked = partnerQuoteRepository.findBookedDays(partnerIds, List.of(request.getMovingDate())).stream()
                .map(BookedDay::partnerId).collect(Collectors.toSet());
        Map<Long, Long> received = toMap(partnerQuoteRepository.countReceivedSince(partnerIds,
                LocalDateTime.now().minusDays(FAIRNESS_DAYS)));
        Set<Long> blocked = Set.copyOf(chatRoomRepository.findBlockedCounterparts(request.getCustomerId()));
        String startDistrict = district(request.getStartArea());

        return candidates.stream()
                .filter(profile -> !blocked.contains(partnerId(profile)))
                .filter(profile -> !booked.contains(partnerId(profile)))
                .filter(profile -> !profile.isClosedOn(request.getMovingDate()))
                .filter(profile -> profile.getTrucks().covers(requiredTrucks))
                .sorted(Comparator
                        .comparing((PartnerProfile profile) -> !profile.getServiceRegions().contains(endRegion))
                        .thenComparing(profile -> !isInDistrict(profile, startRegion, startDistrict))
                        .thenComparing(profile -> received.getOrDefault(partnerId(profile), 0L))
                        .thenComparing(PartnerProfile::getId))
                .limit(MAX_PARTNERS)
                .map(PartnerMatchingService::partnerId)
                .toList();
    }

    private static ServiceRegion region(String address) {
        return ServiceRegion.fromAddress(address)
                .orElseThrow(() -> new BaseException(ResponseCode.UNSUPPORTED_REGION));
    }

    private static boolean isInDistrict(PartnerProfile profile, ServiceRegion region, String district) {
        String address = profile.getBusinessAddress();
        return ServiceRegion.fromAddress(address).filter(region::equals).isPresent()
                && !district.isEmpty() && district.equals(district(address));
    }

    // "서울 강남구 테헤란로"에서 "강남구"를 꺼낸다.
    private static String district(String address) {
        String[] parts = address.strip().split("\\s+");
        return parts.length > 1 ? parts[1] : "";
    }

    private static Long partnerId(PartnerProfile profile) {
        return profile.getUser().getId();
    }

    private static Map<Long, Long> toMap(List<PartnerAmount> amounts) {
        return amounts.stream().collect(Collectors.toMap(PartnerAmount::partnerId, PartnerAmount::amount));
    }
}
