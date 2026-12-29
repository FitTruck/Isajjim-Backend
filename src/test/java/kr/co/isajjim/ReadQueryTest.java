package kr.co.isajjim;

import com.sun.management.ThreadMXBean;
import jakarta.persistence.EntityManager;
import kr.co.isajjim.domains.credit.application.usecase.AdminCreditUseCase;
import kr.co.isajjim.domains.credit.domain.service.CreditChargeOrderService;
import kr.co.isajjim.domains.credit.domain.service.CreditLedgerService;
import kr.co.isajjim.domains.credit.persistence.entity.CreditBalance;
import kr.co.isajjim.domains.credit.persistence.entity.CreditTransaction;
import kr.co.isajjim.domains.estimate.application.usecase.AdminEstimateUseCase;
import kr.co.isajjim.domains.estimate.application.usecase.EstimateUseCase;
import kr.co.isajjim.domains.estimate.domain.service.EstimateAnalysisService;
import kr.co.isajjim.domains.estimate.domain.service.EstimateNotificationService;
import kr.co.isajjim.domains.estimate.domain.service.EstimateService;
import kr.co.isajjim.domains.estimate.persistence.entity.*;
import kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel;
import kr.co.isajjim.domains.furniture.domain.constant.FurnitureType;
import kr.co.isajjim.domains.furniture.domain.service.FurnitureService;
import kr.co.isajjim.domains.furniture.persistence.entity.Furniture;
import kr.co.isajjim.domains.image.domain.service.ImageService;
import kr.co.isajjim.domains.image.persistence.entity.Image;
import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.entity.PartnerProfile;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.global.config.jackson.JacksonConfig;
import kr.co.isajjim.global.llm.LlmProvider;
import kr.co.isajjim.global.security.constant.SocialProvider;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import kr.co.isajjim.infra.toss.domain.service.TossPaymentClient;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.ObjectMapper;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@DataJpaTest(showSql = false, properties = {
        "spring.jpa.properties.hibernate.generate_statistics=true",
        "logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=OFF"
})
@ActiveProfiles("test")
@Import({EstimateUseCase.class, AdminEstimateUseCase.class, EstimateService.class, UserService.class,
        ImageService.class, AdminCreditUseCase.class, CreditLedgerService.class,
        JacksonConfig.class})
class ReadQueryTest {
    private static final boolean BENCHMARK = Boolean.parseBoolean(System.getenv("ISAJJIM_BENCHMARK"));

    @Autowired private EntityManager em;
    @Autowired private EstimateUseCase estimates;
    @Autowired private AdminEstimateUseCase adminEstimates;
    @Autowired private AdminCreditUseCase credits;
    @Autowired private ObjectMapper mapper;
    @MockitoBean private FurnitureService furniture;
    @MockitoBean private EstimateAnalysisService analysis;
    @MockitoBean private EstimateNotificationService notifications;
    @MockitoBean private LlmProvider llm;
    @MockitoBean private S3Service s3;
    @MockitoBean private CreditChargeOrderService orders;
    @MockitoBean private TossPaymentClient toss;

    @DisplayName("견적서 목록과 상세를 응답으로 변환할 때까지 쿼리 수가 늘어나지 않는다.")
    @Test
    void keepsQueryCountsBoundedThroughJsonSerialization() {
        UserEntity owner = user(0);
        for (int i = 1; i <= 32; i++) {
            UserEntity partner = user(i);
            PartnerProfile profile = PartnerProfile.create(partner, "company" + i, "rep", "number" + i,
                    "address", "phone", "intro", "https://example.org/image.jpg");
            profile.approve();
            em.persist(profile);
            CreditBalance balance = CreditBalance.createEmpty(partner);
            balance.increase(100L);
            em.persist(balance);
            em.persist(CreditTransaction.charge(partner, 100L, 100L, "TOSS_CHARGE", (long) i));
            Estimate estimate = Estimate.builder().user(owner)
                    .startLocation(LocationDetail.builder().address("from").build())
                    .endLocation(LocationDetail.builder().address("to").build()).build();
            for (int j = 0; j < 4; j++) {
                Image image = Image.builder().imageUrl("https://example.org/room/" + i + "-" + j + ".jpg").build();
                for (int k = 0; k < 4; k++) {
                    image.addFurniture(Furniture.builder().label(FurnitureLabel.SOFA).quantity(1)
                            .height(92d).width(110d).depth(90d).centerX(45d).centerY(60d).build());
                }
                estimate.addImage(image);
            }
            estimate.addEstimateItem(EstimateItem.builder().category(ItemCategory.BOX)
                    .type(ItemType.BOX_5).quantity(4).build());
            em.persist(estimate);
            em.persist(Estimate.builder().user(partner).build());
        }
        em.flush();
        em.clear();
        var page = PageRequest.of(0, 32, Sort.by(Sort.Direction.DESC, "createdDate"));
        var list = estimates.getEstimates(owner.getId()).items();
        assertThat(list).hasSize(32);
        assertThat(list.get(0).images().get(0).furnitureList()).hasSize(4);
        assertThat(credits.getBalanceOverview(null, page).getContent()).hasSize(32);
        measure("estimates", 4, () -> estimates.getEstimates(owner.getId()));
        measure("admin-estimates", 2, () -> adminEstimates.getList(null, null, page));
        measure("balances", 2, () -> credits.getBalanceOverview(null, page));
        measure("transactions", 2, () -> credits.getAllTransactions("company", page));
    }

    @DisplayName("견적서 목록 조회 결과는 배치 크기를 넘어도 상세 조회 결과와 같다.")
    @Test
    void matchesDetailForSparseAndNestedEstimatesBeyondABatch() {
        UserEntity owner = user(100);
        UserEntity other = user(101);
        Estimate empty = Estimate.builder().user(owner).build();
        em.persist(empty);
        em.persist(Estimate.builder().user(other).build());
        Estimate sample = null;
        for (int i = 0; i < 65; i++) {
            sample = Estimate.builder().user(owner)
                    .startLocation(LocationDetail.builder().address("from-" + i).build()).build();
            sample.addImage(Image.builder().imageUrl("https://example.org/empty.jpg").build());
            Image image = Image.builder().imageUrl("https://example.org/" + i + ".jpg").build();
            image.addFurniture(Furniture.builder().label(FurnitureLabel.SOFA)
                    .type(FurnitureType.THREE_SEATER_SOFA).quantity(2)
                    .height(72d).width(110d).depth(81d).centerX(0.4).centerY(0.8).build());
            sample.addImage(image);
            sample.addEstimateItem(EstimateItem.builder().category(ItemCategory.BOX)
                    .type(ItemType.BOX_5).quantity(2).build());
            em.persist(sample);
        }
        em.flush();
        em.clear();
        when(s3.generateRoomPhotoReadUrl(anyString())).thenAnswer(call -> call.getArgument(0) + "?signed");
        var stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        stats.clear();
        var result = estimates.getEstimates(owner.getId()).items();
        assertThat(stats.getPrepareStatementCount()).isEqualTo(4);
        assertThat(result).hasSize(66);
        assertThat(result).contains(estimates.getDetailEstimates(empty.getId(), owner.getId()),
                estimates.getDetailEstimates(sample.getId(), owner.getId()));
        assertThat(result.stream().flatMap(item -> item.images().stream()))
                .hasSize(130).allMatch(image -> image.imageUrl().endsWith(".jpg?signed"));
        assertThat(adminEstimates.getDetail(sample.getId()))
                .isEqualTo(estimates.getDetailEstimates(sample.getId(), owner.getId()));
        var otherEstimates = estimates.getEstimates(other.getId()).items();
        assertThat(otherEstimates).singleElement().satisfies(item -> {
            assertThat(item.images()).isEmpty();
            assertThat(item.items()).isEmpty();
        });
    }

    private UserEntity user(int i) {
        UserEntity user = UserEntity.socialSignup("user" + i, "user" + i + "@example.org",
                SocialProvider.GOOGLE, "social" + i, UserStatus.ACTIVE);
        em.persist(user);
        return user;
    }

    private void measure(String name, int maxQueries, Supplier<?> call) {
        Statistics stats = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        if (!BENCHMARK) {
            em.clear();
            stats.clear();
            assertThat(mapper.writeValueAsBytes(call.get())).isNotEmpty();
            assertThat(stats.getPrepareStatementCount()).as(name).isBetween(1L, (long) maxQueries);
            return;
        }
        // 시간과 할당량은 로컬 비교에만 사용한다. CI 실패 기준은 쿼리 수다.
        ThreadMXBean thread = (ThreadMXBean) ManagementFactory.getThreadMXBean();
        long[] times = new long[31];
        long[] bytes = new long[times.length];
        int length = 0;
        for (int i = -15; i < times.length; i++) {
            em.clear();
            stats.clear();
            long before = thread.getCurrentThreadAllocatedBytes();
            long start = System.nanoTime();
            length = mapper.writeValueAsBytes(call.get()).length;
            if (i >= 0) {
                times[i] = System.nanoTime() - start;
                bytes[i] = thread.getCurrentThreadAllocatedBytes() - before;
            }
            assertThat(stats.getPrepareStatementCount()).as(name).isBetween(1L, (long) maxQueries);
        }
        Arrays.sort(times);
        Arrays.sort(bytes);
        System.out.printf("MEASURE %s SQL=%d us=%d bytes=%d json=%d%n", name, stats.getPrepareStatementCount(),
                times[15] / 1000, bytes[15], length);
    }
}
