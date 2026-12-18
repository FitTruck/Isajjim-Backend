package kr.co.isajjim.domains.estimate;

import kr.co.isajjim.domains.estimate.application.listener.EstimateEventListener;
import kr.co.isajjim.domains.estimate.application.scheduler.AnalysisTimeoutScheduler;
import kr.co.isajjim.domains.estimate.application.request.EstimateRequest;
import kr.co.isajjim.domains.estimate.application.usecase.EstimateUseCase;
import kr.co.isajjim.domains.estimate.domain.constant.AIStatus;
import kr.co.isajjim.domains.estimate.domain.service.EstimateAnalysisService;
import kr.co.isajjim.domains.estimate.domain.service.EstimateNotificationService;
import kr.co.isajjim.domains.estimate.domain.service.EstimateService;
import kr.co.isajjim.domains.estimate.persistence.entity.Estimate;
import kr.co.isajjim.domains.estimate.persistence.repository.EstimateRepository;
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
import kr.co.isajjim.global.config.restclient.RestClientConfig;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.llm.LlmProvider;
import kr.co.isajjim.global.security.constant.SocialProvider;
import kr.co.isajjim.global.sse.SseProvider;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse.FurnitureInfo;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse.ImageResult;
import kr.co.isajjim.infra.ai.domain.service.AIService;
import kr.co.isajjim.infra.s3.domain.service.S3Service;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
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
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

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
    private UserEntity owner;

    @BeforeEach
    void createOwner() {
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
    void concurrentCallbacksGroupFurnitureExactlyOnceAndIgnoreLateFailures() throws Exception {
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
                .singleElement().satisfies(furniture -> assertThat(furniture.quantity()).isEqualTo(2));
        verify(sse, times(1)).complete(id, "COMPLETED");
        verifyNoMoreInteractions(sse);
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
        var service = new AIService(builder.build(), analysis, API, true, "test-header");
        server.expect(requestTo(API + "/analyze-furniture"))
                .andExpect(header("X-Internal-Token", "test-header"))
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
        var service = new AIService(builder.build(), analysis, API, true, "test-header");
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
        assertThatThrownBy(() -> new AIService(builder.build(), analysis, "http://example.org", true, "secret"))
                .isInstanceOf(IllegalArgumentException.class);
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
