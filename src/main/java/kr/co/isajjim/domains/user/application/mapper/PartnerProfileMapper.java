package kr.co.isajjim.domains.user.application.mapper;

import kr.co.isajjim.domains.user.application.response.PartnerProfileResponse;
import kr.co.isajjim.domains.user.application.response.PartnerServiceInfoResponse;
import kr.co.isajjim.domains.user.persistence.entity.PartnerProfile;

import java.time.DayOfWeek;
import java.util.Collection;
import java.util.List;

public class PartnerProfileMapper {

    public static PartnerProfileResponse fromPartnerProfile(PartnerProfile partnerProfile) {
        return PartnerProfileResponse.builder()
                .id(partnerProfile.getId())
                .userId(partnerProfile.getUser().getId())
                .companyName(partnerProfile.getCompanyName())
                .representativeName(partnerProfile.getRepresentativeName())
                .businessRegistrationNumber(partnerProfile.getBusinessRegistrationNumber())
                .businessAddress(partnerProfile.getBusinessAddress())
                .contactPhone(partnerProfile.getContactPhone())
                .introduction(partnerProfile.getIntroduction())
                .businessRegistrationImageUrl(partnerProfile.getBusinessRegistrationImageUrl())
                .movingScales(sorted(partnerProfile.getMovingScales()))
                .serviceInfo(toServiceInfo(partnerProfile))
                .approvalStatus(partnerProfile.getApprovalStatus())
                .rejectionReason(partnerProfile.getRejectionReason())
                .createdDate(partnerProfile.getCreatedDate())
                .build();
    }

    private static PartnerServiceInfoResponse toServiceInfo(PartnerProfile partnerProfile) {
        if (!partnerProfile.hasServiceInfo()) {
            return null;
        }
        return PartnerServiceInfoResponse.builder()
                .regions(sorted(partnerProfile.getServiceRegions()))
                .oneTonTruckCount(partnerProfile.getOneTonTruckCount())
                .twoPointFiveTonTruckCount(partnerProfile.getTwoPointFiveTonTruckCount())
                .fiveTonTruckCount(partnerProfile.getFiveTonTruckCount())
                .availableDays(partnerProfile.getAvailableDays().isEmpty()
                        ? List.of(DayOfWeek.values()) : sorted(partnerProfile.getAvailableDays()))
                .closedDates(sorted(partnerProfile.getClosedDates()))
                .build();
    }

    private static <T> List<T> sorted(Collection<T> values) {
        return values.stream().sorted().toList();
    }
}
