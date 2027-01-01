package kr.co.isajjim.domains.user;

import jakarta.persistence.EntityManagerFactory;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import kr.co.isajjim.domains.payment.domain.service.FeePolicy;
import kr.co.isajjim.domains.payment.domain.service.MovingPaymentService;
import kr.co.isajjim.domains.payment.domain.service.SettlementService;
import kr.co.isajjim.domains.quote.domain.service.QuoteClosingService;
import kr.co.isajjim.domains.quote.domain.service.QuoteNotifier;
import kr.co.isajjim.domains.quote.domain.service.QuoteService;
import kr.co.isajjim.domains.user.application.request.PartnerApplicationRequest;
import kr.co.isajjim.domains.user.application.request.MovingScalesRequest;
import kr.co.isajjim.domains.user.application.request.PartnerApprovalRequest;
import kr.co.isajjim.domains.user.application.request.PartnerServiceInfoRequest;
import kr.co.isajjim.domains.user.application.response.PartnerProfileResponse;
import kr.co.isajjim.domains.user.application.usecase.AdminPartnerUseCase;
import kr.co.isajjim.domains.user.application.usecase.PartnerApplicationUseCase;
import kr.co.isajjim.domains.user.application.usecase.PartnerServiceInfoUseCase;
import kr.co.isajjim.domains.user.domain.constant.ApprovalStatus;
import kr.co.isajjim.domains.user.domain.constant.MovingScale;
import kr.co.isajjim.domains.user.domain.constant.ServiceRegion;
import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.domain.service.PartnerProfileService;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.domains.user.persistence.repository.UserRepository;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.constant.SocialProvider;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest(showSql = false, properties = "spring.jpa.properties.hibernate.generate_statistics=true")
@ActiveProfiles("test")
@Import({UserService.class, PartnerProfileService.class, PartnerApplicationUseCase.class,
        PartnerServiceInfoUseCase.class, AdminPartnerUseCase.class, QuoteService.class, QuoteClosingService.class,
        QuoteNotifier.class, MovingPaymentService.class, SettlementService.class, FeePolicy.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PartnerServiceInfoTest {

    private static final LocalDate HOLIDAY = LocalDate.of(2027, 1, 1);
    private static final PartnerServiceInfoRequest SEOUL_INFO = new PartnerServiceInfoRequest(
            Set.of(ServiceRegion.GYEONGGI, ServiceRegion.SEOUL), 2, 1, 0,
            Set.of(DayOfWeek.SATURDAY, DayOfWeek.MONDAY), Set.of(HOLIDAY));
    private static final PartnerServiceInfoRequest BUSAN_INFO = new PartnerServiceInfoRequest(
            Set.of(ServiceRegion.BUSAN), 0, 0, 3, null, null);

    @Autowired private EntityManagerFactory emf;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private UserRepository users;
    @Autowired private PartnerApplicationUseCase applications;
    @Autowired private PartnerServiceInfoUseCase serviceInfo;
    @Autowired private AdminPartnerUseCase admin;
    @MockitoBean private S3Service s3;

    @DisplayName("신청할 때 보낸 이사 규모와 영업 정보가 저장되고 정해진 순서로 조회된다.")
    @Test
    void savesMatchingInfoWithTheApplication() {
        Long userId = createUser();
        applications.apply(userId, application(Set.of(MovingScale.FAMILY, MovingScale.SMALL), SEOUL_INFO));

        PartnerProfileResponse saved = applications.getMy(userId);

        assertThat(saved.movingScales()).containsExactly(MovingScale.SMALL, MovingScale.FAMILY);
        assertThat(saved.serviceInfo().regions()).containsExactly(ServiceRegion.SEOUL, ServiceRegion.GYEONGGI);
        assertThat(saved.serviceInfo().oneTonTruckCount()).isEqualTo(2);
        assertThat(saved.serviceInfo().twoPointFiveTonTruckCount()).isEqualTo(1);
        assertThat(saved.serviceInfo().fiveTonTruckCount()).isZero();
        assertThat(saved.serviceInfo().availableDays()).containsExactly(DayOfWeek.MONDAY, DayOfWeek.SATURDAY);
        assertThat(saved.serviceInfo().closedDates()).containsExactly(HOLIDAY);
    }

    @DisplayName("새 항목을 보내지 않는 기존 앱에서도 신청할 수 있고, 수정해도 저장된 영업 정보가 유지된다.")
    @Test
    void existingAppRequestsKeepWorking() {
        Long newcomer = createUser();
        PartnerProfileResponse applied = applications.apply(newcomer, application(null, null));
        assertThat(applied.movingScales()).isEmpty();
        assertThat(applied.serviceInfo()).isNull();

        Long registered = createUser();
        applications.apply(registered, application(Set.of(MovingScale.SMALL), SEOUL_INFO));
        applications.update(registered, application(null, null));
        PartnerProfileResponse kept = applications.getMy(registered);
        assertThat(kept.movingScales()).containsExactly(MovingScale.SMALL);
        assertThat(kept.serviceInfo().regions()).containsExactly(ServiceRegion.SEOUL, ServiceRegion.GYEONGGI);
    }

    @DisplayName("승인된 파트너만 영업 정보를 바꿀 수 있고, 승인 상태와 심사받은 이사 규모는 그대로다.")
    @Test
    void onlyApprovedPartnersReplaceServiceInfo() {
        Long userId = createUser();
        Long profileId = applications.apply(userId, application(Set.of(MovingScale.SMALL), SEOUL_INFO)).id();
        assertThatThrownBy(() -> serviceInfo.update(userId, BUSAN_INFO))
                .extracting("responseCode").isEqualTo(ResponseCode.FORBIDDEN);

        admin.decide(profileId, new PartnerApprovalRequest(ApprovalStatus.APPROVED, null));
        serviceInfo.update(userId, BUSAN_INFO);

        PartnerProfileResponse updated = applications.getMy(userId);
        assertThat(updated.approvalStatus()).isEqualTo(ApprovalStatus.APPROVED);
        assertThat(updated.movingScales()).containsExactly(MovingScale.SMALL);
        assertThat(updated.serviceInfo().regions()).containsExactly(ServiceRegion.BUSAN);
        assertThat(updated.serviceInfo().fiveTonTruckCount()).isEqualTo(3);
        assertThat(updated.serviceInfo().availableDays()).containsExactly(DayOfWeek.MONDAY, DayOfWeek.SATURDAY);
        assertThat(updated.serviceInfo().closedDates()).containsExactly(HOLIDAY);
    }

    @DisplayName("이사 규모 없이 승인된 업체도 소형 이사를 등록할 수 있고, 승인 전에는 바꿀 수 없다.")
    @Test
    void approvedPartnersRegisterSmallMoving() {
        Long userId = createUser();
        Long profileId = applications.apply(userId, application(null, SEOUL_INFO)).id();
        var small = new MovingScalesRequest(Set.of(MovingScale.SMALL));
        assertThatThrownBy(() -> serviceInfo.updateMovingScales(userId, small))
                .extracting("responseCode").isEqualTo(ResponseCode.FORBIDDEN);

        admin.decide(profileId, new PartnerApprovalRequest(ApprovalStatus.APPROVED, null));
        serviceInfo.updateMovingScales(userId, small);

        PartnerProfileResponse updated = applications.getMy(userId);
        assertThat(updated.approvalStatus()).isEqualTo(ApprovalStatus.APPROVED);
        assertThat(updated.movingScales()).containsExactly(MovingScale.SMALL);
        assertThat(updated.serviceInfo().regions()).containsExactly(ServiceRegion.SEOUL, ServiceRegion.GYEONGGI);
    }

    @DisplayName("가정 이사는 관리자만 추가할 수 있고, 추가된 뒤에는 업체가 유지하거나 뺄 수 있다.")
    @Test
    void onlyAdminAddsFamilyMoving() {
        Long userId = createUser();
        Long profileId = applications.apply(userId, application(Set.of(MovingScale.SMALL), SEOUL_INFO)).id();
        admin.decide(profileId, new PartnerApprovalRequest(ApprovalStatus.APPROVED, null));
        var both = new MovingScalesRequest(Set.of(MovingScale.SMALL, MovingScale.FAMILY));

        assertThatThrownBy(() -> serviceInfo.updateMovingScales(userId, both))
                .extracting("responseCode").isEqualTo(ResponseCode.FAMILY_MOVING_REQUIRES_REVIEW);
        assertThat(applications.getMy(userId).movingScales()).containsExactly(MovingScale.SMALL);

        admin.updateMovingScales(profileId, both);
        assertThat(applications.getMy(userId).approvalStatus()).isEqualTo(ApprovalStatus.APPROVED);
        serviceInfo.updateMovingScales(userId, new MovingScalesRequest(Set.of(MovingScale.FAMILY)));
        assertThat(applications.getMy(userId).movingScales()).containsExactly(MovingScale.FAMILY);

        serviceInfo.updateMovingScales(userId, new MovingScalesRequest(Set.of(MovingScale.SMALL)));
        assertThatThrownBy(() -> serviceInfo.updateMovingScales(userId, both))
                .extracting("responseCode").isEqualTo(ResponseCode.FAMILY_MOVING_REQUIRES_REVIEW);
    }

    @DisplayName("신청 이력이 없으면 영업 정보를 바꿀 수 없다.")
    @Test
    void rejectsServiceInfoWithoutProfile() {
        assertThatThrownBy(() -> serviceInfo.update(createUser(), BUSAN_INFO))
                .extracting("responseCode").isEqualTo(ResponseCode.NOT_FOUND_PARTNER_PROFILE);
    }

    @DisplayName("신청을 취소하면 영업 정보도 함께 지워진다.")
    @Test
    void cancelRemovesMatchingInfo() {
        Long userId = createUser();
        Long profileId = applications.apply(userId, application(Set.of(MovingScale.SMALL), SEOUL_INFO)).id();

        applications.cancel(userId);

        for (String table : Set.of("partner_moving_scales", "partner_service_regions",
                "partner_available_days", "partner_closed_dates")) {
            assertThat(jdbc.queryForObject("select count(*) from " + table + " where partner_profile_id = ?",
                    Long.class, profileId)).as(table).isZero();
        }
    }

    @DisplayName("관리자 목록은 업체 수가 늘어도 영업 정보를 업체마다 따로 조회하지 않는다.")
    @Test
    void adminListLoadsMatchingInfoInBatches() {
        for (int i = 0; i < 10; i++) {
            applications.apply(createUser(), application(Set.of(MovingScale.SMALL), SEOUL_INFO));
        }
        var stats = emf.unwrap(SessionFactory.class).getStatistics();
        stats.clear();

        var page = admin.getList(ApprovalStatus.PENDING, "batch", PageRequest.of(0, 10));

        assertThat(page.getContent()).hasSize(10);
        // 목록 1회, 전체 개수 최대 1회, 묶음 조회 4회
        assertThat(stats.getPrepareStatementCount()).isLessThanOrEqualTo(6);
    }

    @DisplayName("쉬는 날을 보내거나 생략한 JSON을 모두 읽고, 지역·트럭이 빠지거나 일주일 내내 쉬는 영업 정보는 거절한다.")
    @Test
    void validatesRequestBody() {
        JsonMapper json = JsonMapper.builder().build();
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            var valid = json.readValue("""
                    {"regions":["SEOUL"],"oneTonTruckCount":1,"twoPointFiveTonTruckCount":0,"fiveTonTruckCount":0,
                     "availableDays":["MONDAY"],"closedDates":["2027-01-01"]}
                    """, PartnerServiceInfoRequest.class);
            assertThat(validator.validate(valid)).isEmpty();
            assertThat(validator.validate(BUSAN_INFO)).isEmpty();
            assertThat(validator.validate(application(null, null))).isEmpty();

            var invalid = new PartnerServiceInfoRequest(Set.of(), 0, 0, 0, Set.of(), null);
            assertThat(validator.validate(application(Set.of(), invalid)))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("movingScales", "serviceInfo.regions",
                            "serviceInfo.truckRegistered", "serviceInfo.availableDays");
            var negative = new PartnerServiceInfoRequest(Set.of(ServiceRegion.SEOUL), 1, -1, null,
                    Set.of(DayOfWeek.MONDAY), null);
            assertThat(validator.validate(negative))
                    .extracting(violation -> violation.getPropertyPath().toString())
                    .containsExactlyInAnyOrder("twoPointFiveTonTruckCount", "fiveTonTruckCount");
        }
    }

    private Long createUser() {
        return users.save(UserEntity.socialSignup("partner", "partner@example.org", SocialProvider.GOOGLE,
                UUID.randomUUID().toString(), UserStatus.ACTIVE)).getId();
    }

    private PartnerApplicationRequest application(Set<MovingScale> scales, PartnerServiceInfoRequest info) {
        String number = String.format("%010d", Math.floorMod(UUID.randomUUID().getMostSignificantBits(), 10_000_000_000L));
        return new PartnerApplicationRequest("batch company", "representative",
                number.substring(0, 3) + "-" + number.substring(3, 5) + "-" + number.substring(5),
                "address", "02-1234-5678", null, "https://example.org/registration.jpg", scales, info);
    }
}
