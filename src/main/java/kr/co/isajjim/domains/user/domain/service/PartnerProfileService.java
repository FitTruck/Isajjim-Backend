package kr.co.isajjim.domains.user.domain.service;

import kr.co.isajjim.domains.user.application.request.PartnerApplicationRequest;
import kr.co.isajjim.domains.user.application.request.PartnerServiceInfoRequest;
import kr.co.isajjim.domains.user.domain.constant.ApprovalStatus;
import kr.co.isajjim.domains.user.domain.constant.MovingScale;
import kr.co.isajjim.domains.user.persistence.entity.PartnerProfile;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.domains.user.persistence.repository.PartnerProfileRepository;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.utils.SearchKeyword;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PartnerProfileService {

    private final PartnerProfileRepository partnerProfileRepository;

    public PartnerProfile getForDecision(Long id) {
        return partnerProfileRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_PARTNER_PROFILE));
    }

    public PartnerProfile getEditableByUserId(Long userId) {
        PartnerProfile profile = partnerProfileRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_PARTNER_PROFILE));
        if (profile.getApprovalStatus() == ApprovalStatus.APPROVED) {
            throw new BaseException(ResponseCode.FORBIDDEN);
        }
        return profile;
    }

    public PartnerProfile getApprovedByUserIdForUpdate(Long userId) {
        PartnerProfile profile = partnerProfileRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_PARTNER_PROFILE));
        if (profile.getApprovalStatus() != ApprovalStatus.APPROVED) {
            throw new BaseException(ResponseCode.FORBIDDEN);
        }
        return profile;
    }

    public PartnerProfile getApprovedByUserId(Long userId) {
        PartnerProfile profile = getByUserId(userId);
        if (profile.getApprovalStatus() != ApprovalStatus.APPROVED) {
            throw new BaseException(ResponseCode.FORBIDDEN);
        }
        return profile;
    }

    public List<PartnerProfile> getByUserIds(Collection<Long> userIds) {
        return userIds.isEmpty() ? List.of() : partnerProfileRepository.findByUserIds(userIds);
    }

    public Set<Long> getApprovedUserIds(Collection<Long> userIds) {
        return getByUserIds(userIds).stream()
                .filter(profile -> profile.getApprovalStatus() == ApprovalStatus.APPROVED)
                .map(profile -> profile.getUser().getId())
                .collect(Collectors.toSet());
    }

    // 심사받지 않은 업체명이 고객에게 보이지 않도록 승인된 업체만 찾는다.
    public Optional<String> findCompanyName(Long userId) {
        return partnerProfileRepository.findByUser_Id(userId)
                .filter(profile -> profile.getApprovalStatus() == ApprovalStatus.APPROVED)
                .map(PartnerProfile::getCompanyName);
    }

    public void deleteByUserId(Long userId) {
        partnerProfileRepository.findByUserIdForUpdate(userId).ifPresent(partnerProfileRepository::delete);
    }

    public PartnerProfile getByUserId(Long userId) {
        return partnerProfileRepository.findByUser_Id(userId)
                .orElseThrow(() -> new BaseException(ResponseCode.NOT_FOUND_PARTNER_PROFILE));
    }

    public boolean existsByUserId(Long userId) {
        return partnerProfileRepository.existsByUser_Id(userId);
    }

    public Page<PartnerProfile> getList(ApprovalStatus approvalStatus, String keyword, Pageable pageable) {
        return partnerProfileRepository.search(approvalStatus, SearchKeyword.normalize(keyword), pageable);
    }

    @Transactional
    public PartnerProfile create(UserEntity user, PartnerApplicationRequest request) {
        PartnerProfile partnerProfile = PartnerProfile.create(
                user,
                request.companyName(),
                request.representativeName(),
                request.businessRegistrationNumber(),
                request.businessAddress(),
                request.contactPhone(),
                request.introduction(),
                request.businessRegistrationImageUrl()
        );
        applyMatchingInfo(partnerProfile, request);
        return partnerProfileRepository.save(partnerProfile);
    }

    @Transactional
    public void update(PartnerProfile partnerProfile, PartnerApplicationRequest request) {
        partnerProfile.updateProfile(
                request.companyName(),
                request.representativeName(),
                request.businessRegistrationNumber(),
                request.businessAddress(),
                request.contactPhone(),
                request.introduction(),
                request.businessRegistrationImageUrl()
        );
        applyMatchingInfo(partnerProfile, request);
    }

    @Transactional
    public void updateServiceInfo(PartnerProfile partnerProfile, PartnerServiceInfoRequest request) {
        partnerProfile.updateServiceInfo(
                request.regions(),
                request.oneTonTruckCount(),
                request.twoPointFiveTonTruckCount(),
                request.fiveTonTruckCount(),
                request.availableDays() == null ? Set.copyOf(partnerProfile.getAvailableDays()) : request.availableDays(),
                request.closedDates() == null ? Set.copyOf(partnerProfile.getClosedDates()) : request.closedDates()
        );
    }

    @Transactional
    public void updateMovingScales(PartnerProfile partnerProfile, Set<MovingScale> movingScales) {
        partnerProfile.updateMovingScales(movingScales);
    }

    // 가정 이사는 허가가 필요하므로 이미 확인받은 업체만 유지할 수 있다.
    @Transactional
    public void updateMovingScalesByPartner(PartnerProfile partnerProfile, Set<MovingScale> movingScales) {
        if (movingScales.contains(MovingScale.FAMILY)
                && !partnerProfile.getMovingScales().contains(MovingScale.FAMILY)) {
            throw new BaseException(ResponseCode.FAMILY_MOVING_REQUIRES_REVIEW);
        }
        updateMovingScales(partnerProfile, movingScales);
    }

    // 이 항목들을 보내지 않는 기존 앱에서 신청을 수정해도 저장된 값을 지우지 않는다.
    private void applyMatchingInfo(PartnerProfile partnerProfile, PartnerApplicationRequest request) {
        if (request.movingScales() != null) {
            partnerProfile.updateMovingScales(request.movingScales());
        }
        if (request.serviceInfo() != null) {
            updateServiceInfo(partnerProfile, request.serviceInfo());
        }
    }

    @Transactional
    public void delete(PartnerProfile partnerProfile) {
        partnerProfileRepository.delete(partnerProfile);
    }

    @Transactional
    public void approve(PartnerProfile partnerProfile) {
        partnerProfile.approve();
    }

    @Transactional
    public void reject(PartnerProfile partnerProfile, String rejectionReason) {
        partnerProfile.reject(rejectionReason);
    }
}
