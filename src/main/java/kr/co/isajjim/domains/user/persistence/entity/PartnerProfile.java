package kr.co.isajjim.domains.user.persistence.entity;

import jakarta.persistence.*;
import kr.co.isajjim.domains.estimate.domain.constant.TruckFleet;
import kr.co.isajjim.domains.user.domain.constant.ApprovalStatus;
import kr.co.isajjim.domains.user.domain.constant.MovingScale;
import kr.co.isajjim.domains.user.domain.constant.ServiceRegion;
import kr.co.isajjim.global.base.entity.BaseEntity;
import lombok.*;
import org.hibernate.annotations.BatchSize;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

@Entity
@Getter
@Table(
        name = "partner_profiles",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_business_registration_number", columnNames = {"business_registration_number"})
        }
)
@Builder(access = AccessLevel.PACKAGE)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PartnerProfile extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "partner_profile_id")
    private Long id;

    // 파트너(업체)로 전환한 유저 1명당 프로필 1개.
    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private UserEntity user;

    // 업체명
    private String companyName;

    // 대표자명
    private String representativeName;

    // 사업자등록번호
    private String businessRegistrationNumber;

    // 사업장 주소
    private String businessAddress;

    // 업체 연락처 (고객 문의용, 유저 계정의 소셜 정보와 별개)
    private String contactPhone;

    // 업체 소개
    @Column(columnDefinition = "TEXT")
    private String introduction;

    // 사업자등록증 사진 (S3 URL)
    private String businessRegistrationImageUrl;

    // 진행 가능한 이사 규모. 가정 이사는 허가가 필요해 승인 후에는 관리자만 추가할 수 있다.
    @Builder.Default
    @BatchSize(size = 64)
    @ElementCollection
    @CollectionTable(name = "partner_moving_scales", joinColumns = @JoinColumn(name = "partner_profile_id"))
    @Column(name = "moving_scale", nullable = false)
    @Enumerated(EnumType.STRING)
    private Set<MovingScale> movingScales = new HashSet<>();

    // 활동 지역(시·도)
    @Builder.Default
    @BatchSize(size = 64)
    @ElementCollection
    @CollectionTable(name = "partner_service_regions", joinColumns = @JoinColumn(name = "partner_profile_id"))
    @Column(name = "region", nullable = false)
    @Enumerated(EnumType.STRING)
    private Set<ServiceRegion> serviceRegions = new HashSet<>();

    // 보유 트럭 수. 영업 정보를 등록하기 전에는 null.
    private Integer oneTonTruckCount;

    private Integer twoPointFiveTonTruckCount;

    private Integer fiveTonTruckCount;

    // 이사하는 요일. 나머지가 매주 쉬는 요일이며, 비어 있으면 쉬는 요일이 없다.
    @Builder.Default
    @BatchSize(size = 64)
    @ElementCollection
    @CollectionTable(name = "partner_available_days", joinColumns = @JoinColumn(name = "partner_profile_id"))
    @Column(name = "day_of_week", nullable = false)
    @Enumerated(EnumType.STRING)
    private Set<DayOfWeek> availableDays = new HashSet<>();

    // 쉬는 요일과 별도로 지정한 임시 휴무일
    @Builder.Default
    @BatchSize(size = 64)
    @ElementCollection
    @CollectionTable(name = "partner_closed_dates", joinColumns = @JoinColumn(name = "partner_profile_id"))
    @Column(name = "closed_date", nullable = false)
    private Set<LocalDate> closedDates = new HashSet<>();

    // 관리자 승인 여부. 승인 전까지는 파트너 권한이 있어도 노출/매칭에서 제외.
    @Enumerated(EnumType.STRING)
    private ApprovalStatus approvalStatus;

    // 반려 사유. REJECTED 상태일 때만 값이 존재.
    @Column(columnDefinition = "TEXT")
    private String rejectionReason;

    public static PartnerProfile create(UserEntity user, String companyName, String representativeName,
                                         String businessRegistrationNumber, String businessAddress, String contactPhone,
                                         String introduction, String businessRegistrationImageUrl) {
        return PartnerProfile.builder()
                .user(user)
                .companyName(companyName)
                .representativeName(representativeName)
                .businessRegistrationNumber(businessRegistrationNumber)
                .businessAddress(businessAddress)
                .contactPhone(contactPhone)
                .introduction(introduction)
                .businessRegistrationImageUrl(businessRegistrationImageUrl)
                .approvalStatus(ApprovalStatus.PENDING)
                .build();
    }

    // 신청 정보 수정. 반려(REJECTED) 상태였던 신청을 수정하는 경우에만 재검토 대상이 되도록 PENDING으로 되돌린다.
    // (APPROVED 상태는 role이 이미 PARTNER로 전환되어 이 메서드 자체가 호출되지 않음)
    public void updateProfile(String companyName, String representativeName, String businessRegistrationNumber,
                               String businessAddress, String contactPhone, String introduction,
                               String businessRegistrationImageUrl) {
        this.companyName = companyName;
        this.representativeName = representativeName;
        this.businessRegistrationNumber = businessRegistrationNumber;
        this.businessAddress = businessAddress;
        this.contactPhone = contactPhone;
        this.introduction = introduction;
        this.businessRegistrationImageUrl = businessRegistrationImageUrl;

        if (this.approvalStatus == ApprovalStatus.REJECTED) {
            this.approvalStatus = ApprovalStatus.PENDING;
            this.rejectionReason = null;
        }
    }

    public void updateMovingScales(Set<MovingScale> movingScales) {
        replace(this.movingScales, movingScales);
    }

    public void updateServiceInfo(Set<ServiceRegion> serviceRegions, int oneTonTruckCount,
                                  int twoPointFiveTonTruckCount, int fiveTonTruckCount,
                                  Set<DayOfWeek> availableDays, Set<LocalDate> closedDates) {
        replace(this.serviceRegions, serviceRegions);
        this.oneTonTruckCount = oneTonTruckCount;
        this.twoPointFiveTonTruckCount = twoPointFiveTonTruckCount;
        this.fiveTonTruckCount = fiveTonTruckCount;
        replace(this.availableDays, availableDays);
        replace(this.closedDates, closedDates);
    }

    public TruckFleet getTrucks() {
        return hasServiceInfo()
                ? new TruckFleet(oneTonTruckCount, twoPointFiveTonTruckCount, fiveTonTruckCount)
                : new TruckFleet(0, 0, 0);
    }

    public boolean isClosedOn(LocalDate date) {
        return closedDates.contains(date)
                || (!availableDays.isEmpty() && !availableDays.contains(date.getDayOfWeek()));
    }

    public boolean hasServiceInfo() {
        return oneTonTruckCount != null;
    }

    private static <T> void replace(Set<T> current, Set<T> next) {
        current.clear();
        current.addAll(next);
    }

    public void approve() {
        this.approvalStatus = ApprovalStatus.APPROVED;
        this.rejectionReason = null;
    }

    public void reject(String rejectionReason) {
        this.approvalStatus = ApprovalStatus.REJECTED;
        this.rejectionReason = rejectionReason;
    }
}
