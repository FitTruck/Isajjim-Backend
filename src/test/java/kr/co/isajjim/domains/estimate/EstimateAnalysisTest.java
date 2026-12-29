package kr.co.isajjim.domains.estimate;

import kr.co.isajjim.domains.estimate.application.listener.EstimateEventListener;
import kr.co.isajjim.domains.estimate.application.scheduler.AnalysisTimeoutScheduler;
import kr.co.isajjim.domains.estimate.application.request.EstimateRequest;
import kr.co.isajjim.domains.estimate.application.request.EstimateFurnitureUpdateRequest;
import kr.co.isajjim.domains.estimate.application.usecase.EstimateUseCase;
import kr.co.isajjim.domains.estimate.domain.constant.AIStatus;
import kr.co.isajjim.domains.estimate.domain.service.EstimateAnalysisService;
import kr.co.isajjim.domains.estimate.domain.service.EstimateNotificationService;
import kr.co.isajjim.domains.estimate.domain.service.EstimateService;
import kr.co.isajjim.domains.estimate.persistence.entity.Estimate;
import kr.co.isajjim.domains.estimate.persistence.repository.EstimateRepository;
import kr.co.isajjim.domains.furniture.domain.FurnitureEvidence;
import kr.co.isajjim.domains.furniture.domain.constant.FurnitureLabel;
import kr.co.isajjim.domains.furniture.domain.service.FurnitureService;
import kr.co.isajjim.domains.image.application.response.ImageAnalysisDto;
import kr.co.isajjim.domains.image.domain.service.ImageService;
import kr.co.isajjim.domains.image.persistence.entity.Image;
import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.domains.user.persistence.repository.UserRepository;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.config.async.AsyncConfig;
import kr.co.isajjim.global.config.jackson.JacksonConfig;
import kr.co.isajjim.global.config.restclient.RestClientConfig;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.llm.LlmProvider;
import kr.co.isajjim.global.security.constant.SocialProvider;
import kr.co.isajjim.global.sse.SseProvider;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse.FurnitureInfo;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse.ImageResult;
import kr.co.isajjim.infra.ai.domain.constant.AiMode;
import kr.co.isajjim.infra.ai.domain.service.AIService;
import kr.co.isajjim.infra.ai.photo.PhotoAnalyzer;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.*;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

@DataJpaTest(showSql = false)
@Import({EstimateUseCase.class, EstimateService.class, EstimateAnalysisService.class, EstimateNotificationService.class,
        EstimateEventListener.class, FurnitureService.class, UserService.class, ImageService.class, AIService.class,
        AsyncConfig.class, RestClientConfig.class, AnalysisTimeoutScheduler.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@ActiveProfiles("test")
class EstimateAnalysisTest {

    private static final String PHOTO = "https://example.org/photo.jpg";
    private static final String API = "https://ai.example.invalid";
    private static final FurnitureInfo SOFA = new FurnitureInfo(FurnitureLabel.SOFA, null, 1d, 2d, 3d, 4d, 5d);

    @Autowired private EstimateUseCase useCase;
    @Autowired private EstimateAnalysisService analysis;
    @Autowired private EstimateRepository estimates;
    @Autowired private UserRepository users;
    @Autowired private TransactionTemplate tx;
    @Autowired private AnalysisTimeoutScheduler timeouts;
    @MockitoBean private LlmProvider llm;
    @MockitoBean private S3Service s3;
    @MockitoBean private SseProvider sse;
    @Autowired private ObjectProvider<PhotoAnalyzer> photoAnalyzer;
    private UserEntity owner;

    @BeforeEach
    void createOwner() {
        when(s3.generateRoomPhotoReadUrl(PHOTO)).thenReturn(PHOTO + "?signed");
        owner = users.save(UserEntity.socialSignup("owner", "owner@example.org", SocialProvider.GOOGLE,
                UUID.randomUUID().toString(), UserStatus.ACTIVE));
    }

    @DisplayName("견적서를 생성하면 저장이 확정된 뒤 이미지 ID로 분석을 요청하고, 결과가 오면 바로 완료된다.")
    @Test
    void afterCommitDispatchesSavedImageIdsAndCompletesWithoutPollingDelay() {
        Long id = useCase.createAndAnalyze(new EstimateRequest(List.of(PHOTO)), owner.getId());
        verify(sse, timeout(5000)).complete(id, "COMPLETED");
        var detail = useCase.getDetailEstimates(id, owner.getId());
        assertThat(detail.aiStatus()).isEqualTo(AIStatus.COMPLETED);
        assertThat(detail.images()).singleElement().satisfies(image -> {
            assertThat(image.imageId()).isPositive();
            assertThat(image.imageUrl()).isEqualTo(PHOTO + "?signed");
            assertThat(image.furnitureList()).hasSize(2);
        });
    }

    @DisplayName("콜백에 다른 견적서의 이미지나 중복된 이미지 ID가 있으면 콜백 전체가 롤백된다.")
    @Test
    void foreignImageOrDuplicateIdRollsBackTheEntireCallback() {
        Estimate target = pending(2);
        Estimate other = pending(1);
        Long id = target.getId();
        assertThat(analysis.start(id)).isTrue();
        var own = result(target, 0);
        var foreign = result(other, 0);
        assertThatThrownBy(() -> analysis.finish(id, new AIAnalysisResponse(List.of(own, foreign), null)))
                .extracting("responseCode").isEqualTo(ResponseCode.INVALID_FURNITURE_ESTIMATE_ASSOCIATION);
        assertThatThrownBy(() -> analysis.finish(id, new AIAnalysisResponse(List.of(own, own), null)))
                .extracting("responseCode").isEqualTo(ResponseCode.INVALID_METHOD_ARGUMENT);
        assertThat(useCase.getDetailEstimates(id, owner.getId()).images())
                .allSatisfy(image -> assertThat(image.furnitureList()).isEmpty());
        assertThat(status(id)).isEqualTo(AIStatus.PROCESSING);
        assertThat(status(other.getId())).isEqualTo(AIStatus.PENDING);
        verifyNoInteractions(sse);
    }

    @DisplayName("AI 콜백이 동시에 여러 번 와도 가구는 한 번만 저장되고, 이후 실패 콜백은 무시된다.")
    @Test
    void concurrentCallbacksKeepDistinctItemsExactlyOnceAndIgnoreLateFailures() throws Exception {
        Estimate target = pending(1);
        Long id = target.getId();
        var response = new AIAnalysisResponse(List.of(result(target, 0)), null);
        analysis.start(id);
        var pool = Executors.newFixedThreadPool(4);
        try {
            var tasks = java.util.stream.IntStream.range(0, 8)
                    .mapToObj(i -> pool.submit(() -> useCase.saveFurnitureList(id, response))).toList();
            for (var task : tasks) task.get(10, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        analysis.fail(id);
        analysis.finish(id, new AIAnalysisResponse(null, "late error"));
        assertThat(status(id)).isEqualTo(AIStatus.COMPLETED);
        assertThat(useCase.getDetailEstimates(id, owner.getId()).images().get(0).furnitureList())
                .hasSize(2).allSatisfy(furniture -> assertThat(furniture.quantity()).isOne());
        verify(sse, times(1)).complete(id, "COMPLETED");
        verifyNoMoreInteractions(sse);
    }

    @DisplayName("여러 사진에 겹쳐 찍힌 소파는 실물마다 하나로 저장되고, 수량을 바꿔도 사진별 관측은 그대로 남는다.")
    @Test
    void overlappingPicturesKeepBothSofasAndOnlyOneEditableQuantityPerPhysicalItem() {
        Estimate target = pending(2);
        Long id = target.getId();
        Long a = target.getImages().get(0).getId();
        Long b = target.getImages().get(1).getId();
        analysis.start(id);
        analysis.finish(id, new AIAnalysisResponse(List.of(
                new ImageResult(b, List.of(seen("one", null, 0.99))),
                new ImageResult(a, List.of(seen("one", 1800d, 0.88), seen("two", 2200d, 0.91)))
        ), null));
        var images = useCase.getDetailEstimates(id, owner.getId()).images();
        var items = images.stream().flatMap(image -> image.furnitureList().stream()).toList();
        assertThat(items).extracting("width").containsExactlyInAnyOrder(1800d, 2200d);
        var original = items.stream().filter(item -> item.width() == 1800).findFirst().orElseThrow();
        assertThat(original.quantity()).isOne();
        var views = original.evidence().observations();
        assertThat(views).extracting("imageId").containsExactly(a, b);
        assertThat(views.get(0).bboxXyxy()).containsExactly(10d, 10d, 90d, 90d);
        assertThat(views.get(1).measurementStatus()).isEqualTo("UNMEASURED");
        assertThat(views.get(1).confidence()).isEqualTo(0.99);
        useCase.updateFurniture(id, new EstimateFurnitureUpdateRequest(original.furnitureId(), 4), owner.getId());
        var saved = useCase.getEstimates(owner.getId()).items().get(0).images().stream()
                .flatMap(image -> image.furnitureList().stream()).toList();
        assertThat(saved).extracting("quantity").containsExactlyInAnyOrder(4, 1);
        assertThat(saved).filteredOn(item -> item.furnitureId().equals(original.furnitureId()))
                .singleElement().satisfies(item -> assertThat(item.evidence()).isEqualTo(original.evidence()));
    }

    @DisplayName("고정 시설물만 측정 여부와 관계없이 수량 0으로 시작한다.")
    @Test
    void onlyFixedFixturesStartExcludedEvenWhenMeasured() {
        var fixed = EnumSet.of(FurnitureLabel.BATHTUB, FurnitureLabel.TOILET, FurnitureLabel.WASHBASIN,
                FurnitureLabel.SINK, FurnitureLabel.KITCHEN_SINK, FurnitureLabel.WATER_HEATER, FurnitureLabel.FIREPLACE);
        var objects = EnumSet.complementOf(EnumSet.of(FurnitureLabel.CLOTHING)).stream()
                .map(label -> new FurnitureInfo(label, null, 550d, 450d, 200d, 12d, 13d))
                .toList();
        Estimate target = pending(1);
        Long id = target.getId();
        analysis.start(id);
        var photo = new ImageResult(target.getImages().get(0).getId(), objects);
        analysis.finish(id, new AIAnalysisResponse(List.of(photo), null));

        var items = useCase.getDetailEstimates(id, owner.getId()).images().get(0).furnitureList();
        var mapper = new JacksonConfig().objectMapper();
        assertThat(items).hasSize(objects.size()).allSatisfy(item -> {
            boolean fixture = fixed.contains(item.label());
            assertThat(item.quantity()).as(item.label().name()).isEqualTo(fixture ? 0 : 1);
            assertThat(item.width()).isEqualTo(550d);
            assertThat(mapper.valueToTree(item).get("fixedFixture").booleanValue()).isEqualTo(fixture);
        });
    }

    @DisplayName("같은 사진이 두 번 올라와도 세면대는 하나로 저장되고, 사용자가 견적에 포함할 수 있다.")
    @Test
    void unmeasuredWashbasinCanBeIncludedOnceAcrossDuplicatePhotos() {
        Estimate target = pending(2);
        Long id = target.getId();
        var original = new FurnitureInfo(FurnitureLabel.WASHBASIN, null, null, null, null, 12d, 13d,
                "basin", 0.85, null, "ORIGINAL", "UNMEASURED", null);
        var copy = new FurnitureInfo(FurnitureLabel.WASHBASIN, null, null, null, null, 12d, 13d,
                "basin", 0.85, null, "DUPLICATE", "UNMEASURED", null);
        analysis.start(id);
        analysis.finish(id, new AIAnalysisResponse(List.of(
                new ImageResult(target.getImages().get(0).getId(), List.of(original)),
                new ImageResult(target.getImages().get(1).getId(), List.of(copy))
        ), null));

        var items = useCase.getDetailEstimates(id, owner.getId()).images().stream()
                .flatMap(image -> image.furnitureList().stream()).toList();
        assertThat(items).hasSize(1);
        var basin = items.get(0);
        assertThat(basin.quantity()).isZero();
        assertThat(basin.width()).isNull();
        assertThat(basin.evidence().observations()).extracting("matchMethod")
                .containsExactlyInAnyOrder("ORIGINAL", "DUPLICATE");

        useCase.updateFurniture(id, new EstimateFurnitureUpdateRequest(basin.furnitureId(), 1), owner.getId());
        var detail = useCase.getDetailEstimates(id, owner.getId());
        var listed = useCase.getEstimates(owner.getId()).items().get(0);
        var mapper = new JacksonConfig().objectMapper();
        for (var estimate : List.of(detail, listed)) {
            var saved = estimate.images().stream().flatMap(image -> image.furnitureList().stream()).toList();
            assertThat(saved).singleElement().satisfies(item -> {
                assertThat(item.furnitureId()).isEqualTo(basin.furnitureId());
                assertThat(item.quantity()).isOne();
                assertThat(item.evidence()).isEqualTo(basin.evidence());
                assertThat(mapper.valueToTree(item).get("fixedFixture").booleanValue()).isTrue();
            });
        }
    }

    @DisplayName("모든 사진에서 측정에 실패하거나 의류 추정만 있어도 물건과 관측은 사라지지 않는다.")
    @Test
    void measurementsNeverDisappearWhenAllViewsFailOrOnlyOneHasAnEstimate() {
        Estimate target = pending(2);
        Long id = target.getId();
        Long a = target.getImages().get(0).getId();
        Long b = target.getImages().get(1).getId();
        analysis.start(id);
        var first = new FurnitureInfo(FurnitureLabel.CLOTHING, null, null, null, null, 12d, 13d,
                "clothes", 0.91, null, "ORIGINAL", "UNMEASURED", null);
        var next = new FurnitureInfo(FurnitureLabel.CLOTHING, null, null, null, null, 56d, 60d,
                "clothes", 0.72, null, "OVERLAP", "ESTIMATED",
                new FurnitureEvidence.Clothing("dan5-v1", 0.47, 0.52736));
        analysis.finish(id, new AIAnalysisResponse(List.of(
                new ImageResult(a, List.of(first, seen("sofa", 0d, 0.8))),
                new ImageResult(b, List.of(next, seen("sofa", null, 0.7)))
        ), null));
        var items = useCase.getDetailEstimates(id, owner.getId()).images().stream()
                .flatMap(image -> image.furnitureList().stream()).toList();
        assertThat(items).hasSize(2).allSatisfy(item -> {
            assertThat(item.quantity()).isOne();
            assertThat(item.evidence().observations()).hasSize(2);
            assertThat(item.width()).isNull();
            assertThat(item.height()).isNull();
            assertThat(item.depth()).isNull();
        });
        var clothes = items.stream().filter(i -> i.label() == FurnitureLabel.CLOTHING).findFirst().orElseThrow();
        assertThat(clothes.centerX()).isEqualTo(56d);
        assertThat(clothes.evidence().observations().get(0).clothing()).isEqualTo(next.clothing());
        var sofa = items.stream().filter(i -> i.label() == FurnitureLabel.SOFA).findFirst().orElseThrow();
        assertThat(sofa.evidence().observations()).extracting("measurementStatus")
                .containsExactly("UNMEASURED", "UNMEASURED");
    }

    @DisplayName("사진마다 다르게 분류된 같은 조명은 수량 하나로 저장되고, 각 분류가 남는다.")
    @Test
    void overlappingLampRetainsBothDetectorLabelsButOnlyOneQuantity() {
        Estimate target = pending(2);
        Long id = target.getId();
        Long a = target.getImages().get(0).getId();
        Long b = target.getImages().get(1).getId();
        analysis.start(id);
        var first = new FurnitureInfo(FurnitureLabel.TABLE_LAMP, null, 320d, 285d, 580d, 50d, 50d,
                "light", 0.94, List.of(10d, 10d, 90d, 90d), "ORIGINAL", "MEASURED", null);
        var next = new FurnitureInfo(FurnitureLabel.LAMP, null, 330d, 280d, 585d, 40d, 50d,
                "light", 0.83, List.of(0d, 10d, 80d, 90d), "OVERLAP", "MEASURED", null);
        analysis.finish(id, new AIAnalysisResponse(List.of(
                new ImageResult(a, List.of(first)), new ImageResult(b, List.of(next))
        ), null));
        var items = useCase.getDetailEstimates(id, owner.getId()).images().stream()
                .flatMap(image -> image.furnitureList().stream()).toList();
        assertThat(items).hasSize(1);
        assertThat(items.get(0).quantity()).isOne();
        assertThat(items.get(0).label()).isEqualTo(FurnitureLabel.TABLE_LAMP);
        assertThat(items.get(0).evidence().observations()).extracting("detectedLabel")
                .containsExactly(FurnitureLabel.TABLE_LAMP, FurnitureLabel.LAMP);
    }

    @DisplayName("한 물건 키에 최초 관측이 두 개면 콜백 전체를 거부한다.")
    @Test
    void twoOriginalSightingsCannotShareAnObjectKey() {
        Estimate target = pending(2);
        Long id = target.getId();
        analysis.start(id);
        var results = target.getImages().stream().map(image ->
                new ImageResult(image.getId(), List.of(seen("same", 1800d, 0.8)))).toList();
        assertThatThrownBy(() -> analysis.finish(id, new AIAnalysisResponse(results, null)))
                .isInstanceOf(BaseException.class);
        assertThat(status(id)).isEqualTo(AIStatus.PROCESSING);
    }

    @DisplayName("같은 사진의 두 물건이 같은 키를 쓰면 콜백 전체를 거부한다.")
    @Test
    void oneTrackCannotSwallowTwoObjectsInTheSamePhoto() {
        Estimate target = pending(1);
        Long id = target.getId();
        analysis.start(id);
        var image = new ImageResult(target.getImages().get(0).getId(),
                List.of(seen("one", 1800d, 0.64), seen("one", 2200d, 0.77)));
        assertThatThrownBy(() -> analysis.finish(id, new AIAnalysisResponse(List.of(image), null)))
                .isInstanceOf(BaseException.class);
        assertThat(status(id)).isEqualTo(AIStatus.PROCESSING);
    }

    private static FurnitureInfo seen(String key, Double width, double score) {
        return new FurnitureInfo(FurnitureLabel.SOFA, null, width, 900d, 850d, 50d, 50d,
                key, score, List.of(10d, 10d, 90d, 90d), width == null ? "OVERLAP" : "ORIGINAL",
                width == null || width <= 0 ? "UNMEASURED" : "MEASURED", null);
    }

    @DisplayName("분석 결과 저장이 롤백되면 알림을 보내지 않고, 소유자가 아닌 사용자는 진행 상황을 구독할 수 없다.")
    @Test
    void rollbackDoesNotPublishAndAnUnrelatedUserCannotSubscribe() {
        Long id = pending(1).getId();
        analysis.start(id);
        tx.executeWithoutResult(transaction -> {
            analysis.finish(id, new AIAnalysisResponse(null, "error"));
            transaction.setRollbackOnly();
        });
        assertThat(status(id)).isEqualTo(AIStatus.PROCESSING);
        assertThatThrownBy(() -> useCase.subscribe(id, owner.getId() + 1)).isInstanceOf(BaseException.class);
        verifyNoInteractions(sse);
        analysis.finish(id, new AIAnalysisResponse(null, "error"));
        verify(sse).complete(id, "FAILED");
        useCase.subscribe(id, owner.getId());
        verify(sse).createEmitter(id);
        verify(sse, times(2)).complete(id, "FAILED");
    }

    @DisplayName("AI 분석 요청은 트랜잭션 밖에서 내부 인증 헤더와 함께 보내고, 콜백이 올 때까지 견적서는 분석 중으로 남는다.")
    @Test
    void sendsAuthenticatedRequestOutsideTransactionAndWaitsForCallback() {
        Estimate target = pending(1);
        Long id = target.getId();
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var service = new AIService(builder.build(), analysis, s3, API, AiMode.SERVER, photoAnalyzer, "test-header");
        server.expect(requestTo(API + "/analyze-furniture"))
                .andExpect(header("X-Internal-Token", "test-header"))
                .andExpect(jsonPath("$.image_urls[0].id").value(target.getImages().get(0).getId()))
                .andExpect(jsonPath("$.image_urls[0].url").value(PHOTO + "?signed"))
                .andExpect(request -> {
                    assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
                    assertThat(status(id)).isEqualTo(AIStatus.PROCESSING);
                })
                .andRespond(withSuccess("""
                        {"success":true,"estimate_id":%d,"status":"processing"}
                        """.formatted(id), MediaType.APPLICATION_JSON));

        var images = List.of(new ImageAnalysisDto(target.getImages().get(0).getId(), PHOTO));
        service.analyzeFurniture(id, images);
        service.analyzeFurniture(id, images);
        server.verify();
        assertThat(status(id)).isEqualTo(AIStatus.PROCESSING);
        verifyNoInteractions(sse);
    }

    @DisplayName("AI 서버가 분석 요청을 받지 못하거나 다른 견적서 ID로 응답하면 분석은 실패하고 소유자에게 알린다.")
    @Test
    void failedOrMismatchedAcceptanceEndsAnalysisAndNotifiesOwner() {
        var builder = RestClient.builder();
        var server = MockRestServiceServer.bindTo(builder).build();
        var service = new AIService(builder.build(), analysis, s3, API, AiMode.SERVER, photoAnalyzer, "test-header");
        server.expect(requestTo(API + "/analyze-furniture")).andRespond(withServerError());
        server.expect(requestTo(API + "/analyze-furniture")).andRespond(withSuccess("""
                {"success":true,"estimate_id":-1,"status":"processing"}
                """, MediaType.APPLICATION_JSON));
        for (int i = 0; i < 2; i++) {
            Estimate target = pending(1);
            Long id = target.getId();
            service.analyzeFurniture(id, List.of(new ImageAnalysisDto(target.getImages().get(0).getId(), PHOTO)));
            assertThat(status(id)).isEqualTo(AIStatus.FAILED);
            verify(sse).complete(id, "FAILED");
        }
        server.verify();
        assertThatThrownBy(() -> new AIService(builder.build(), analysis, s3, "http://example.org", AiMode.SERVER, photoAnalyzer, "secret"))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @DisplayName("이 서버가 직접 분석하면 콜백 없이 바로 완료되고, 분석하지 못하면 실패로 끝난다.")
    @Test
    void directAnalysisCompletesWithoutCallbackAndFailsWhenPhotosCannotBeAnalyzed() {
        var analyzer = mock(PhotoAnalyzer.class);
        ObjectProvider<PhotoAnalyzer> provider = mock();
        when(provider.getObject()).thenReturn(analyzer);
        var service = new AIService(RestClient.create(), analysis, s3, "", AiMode.GEMINI, provider, "");
        Estimate analyzed = pending(1);
        Estimate broken = pending(1);
        when(analyzer.analyze(any(), any())).thenAnswer(call -> {
            assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
            assertThat(status(analyzed.getId())).isEqualTo(AIStatus.PROCESSING);
            return new AIAnalysisResponse(List.of(result(analyzed, 0)), null);
        }).thenThrow(new IllegalStateException("unreadable photo"));

        for (Estimate target : List.of(analyzed, broken)) {
            service.analyzeFurniture(target.getId(),
                    List.of(new ImageAnalysisDto(target.getImages().get(0).getId(), PHOTO)));
        }

        assertThat(status(analyzed.getId())).isEqualTo(AIStatus.COMPLETED);
        assertThat(useCase.getDetailEstimates(analyzed.getId(), owner.getId()).images().get(0).furnitureList()).isNotEmpty();
        assertThat(status(broken.getId())).isEqualTo(AIStatus.FAILED);
        verify(sse).complete(analyzed.getId(), "COMPLETED");
        verify(sse).complete(broken.getId(), "FAILED");
    }

    @DisplayName("직접 분석하는 동안 제한 시간이 지나면 분석기에 중단을 알리고, 견적은 실패로 한 번만 끝난다.")
    @Test
    void directAnalysisIsToldToStopAfterTheTimeout() {
        var analyzer = mock(PhotoAnalyzer.class);
        ObjectProvider<PhotoAnalyzer> provider = mock();
        when(provider.getObject()).thenReturn(analyzer);
        var service = new AIService(RestClient.create(), analysis, s3, "", AiMode.GEMINI, provider, "");
        Estimate target = pending(1);
        Long id = target.getId();
        List<Boolean> processing = new ArrayList<>();
        when(analyzer.analyze(any(), any())).thenAnswer(call -> {
            BooleanSupplier signal = call.getArgument(1);
            processing.add(signal.getAsBoolean());
            timeouts.expireStalled(LocalDateTime.now().plusMinutes(11));
            processing.add(signal.getAsBoolean());
            throw new IllegalStateException("stopped");
        });

        service.analyzeFurniture(id, List.of(new ImageAnalysisDto(target.getImages().get(0).getId(), PHOTO)));

        assertThat(processing).containsExactly(true, false);
        assertThat(status(id)).isEqualTo(AIStatus.FAILED);
        verify(sse, times(1)).complete(id, "FAILED");
    }

    @DisplayName("제한 시간 안에 AI 결과가 오지 않으면 분석은 실패 처리되고, 늦게 온 결과는 무시된다.")
    @Test
    void analysesLeftWithoutAnAnswerFailAfterTheTimeoutAndLateResultsAreIgnored() {
        Estimate dispatched = pending(1);
        Long processing = dispatched.getId();
        analysis.start(processing);
        Long neverDispatched = pending(1).getId();
        Estimate answered = pending(1);
        analysis.start(answered.getId());
        analysis.finish(answered.getId(), new AIAnalysisResponse(List.of(result(answered, 0)), null));
        LocalDateTime now = LocalDateTime.now();

        timeouts.expireStalled(now.plusMinutes(9));
        assertThat(status(processing)).isEqualTo(AIStatus.PROCESSING);
        assertThat(status(neverDispatched)).isEqualTo(AIStatus.PENDING);

        timeouts.expireStalled(now.plusMinutes(11));
        assertThat(status(processing)).isEqualTo(AIStatus.FAILED);
        assertThat(status(neverDispatched)).isEqualTo(AIStatus.FAILED);
        assertThat(status(answered.getId())).isEqualTo(AIStatus.COMPLETED);
        verify(sse).complete(processing, "FAILED");
        verify(sse).complete(neverDispatched, "FAILED");

        // A result arriving after the deadline does not revive the estimate, and a second sweep is a no-op.
        analysis.finish(processing, new AIAnalysisResponse(List.of(result(dispatched, 0)), null));
        timeouts.expireStalled(now.plusMinutes(11));
        assertThat(status(processing)).isEqualTo(AIStatus.FAILED);
        assertThat(useCase.getDetailEstimates(processing, owner.getId()).images().get(0).furnitureList()).isEmpty();
        verify(sse, times(1)).complete(processing, "FAILED");
        verify(sse, never()).complete(processing, "COMPLETED");
    }

    private Estimate pending(int images) {
        Estimate estimate = Estimate.builder().user(owner).build();
        for (int i = 0; i < images; i++) {
            estimate.addImage(Image.builder().imageUrl(PHOTO).build());
        }
        return estimates.save(estimate);
    }

    private ImageResult result(Estimate estimate, int index) {
        return new ImageResult(estimate.getImages().get(index).getId(), List.of(SOFA, SOFA));
    }

    private AIStatus status(Long id) {
        return estimates.findStatusByIdAndUserId(id, owner.getId()).orElseThrow();
    }
}
