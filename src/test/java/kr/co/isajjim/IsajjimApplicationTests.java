package kr.co.isajjim;

import com.google.firebase.FirebaseApp;
import com.google.genai.Client;
import kr.co.isajjim.domains.estimate.application.usecase.EstimateUseCase;
import kr.co.isajjim.domains.refreshtoken.domain.service.RefreshTokenService;
import kr.co.isajjim.domains.user.domain.constant.Role;
import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.domains.user.persistence.repository.UserRepository;
import kr.co.isajjim.global.security.ResourceRateLimiter;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import kr.co.isajjim.global.security.client.google.GoogleAuthClient;
import kr.co.isajjim.global.security.client.naver.NaverAuthClient;
import kr.co.isajjim.global.security.component.OAuthOidcHelper;
import kr.co.isajjim.global.security.constant.SocialProvider;
import kr.co.isajjim.global.security.dto.GoogleTokenResponse;
import kr.co.isajjim.global.security.dto.NaverUserInfoResponse;
import kr.co.isajjim.global.security.dto.OidcPayload;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.security.token.JwtProvider;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse;
import kr.co.isajjim.infra.kakao.application.request.MovingRouteRequest;
import kr.co.isajjim.infra.kakao.application.response.MovingRouteResponse;
import kr.co.isajjim.infra.kakao.application.usecase.MovingRouteUseCase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "infra.ai.mode=server")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class IsajjimApplicationTests {

    private static final String CALLBACK = "/api/v1/estimates/123/callback";
    private static final String SECRET = "callback-test-only-for-local-spring-mockmvc";

    @Autowired private MockMvc mvc;
    @Autowired private JwtProvider jwt;
    @Autowired private UserRepository users;
    @MockitoBean private RefreshTokenService sessions;
    @MockitoBean private ResourceRateLimiter limits;
    @MockitoBean private EstimateUseCase estimates;
    @MockitoBean private FirebaseApp firebase;
    @MockitoBean private Client gemini;
    @MockitoBean private OAuthOidcHelper oidc;
    @MockitoBean private GoogleAuthClient google;
    @MockitoBean private NaverAuthClient naver;
    @MockitoBean private MovingRouteUseCase routes;

    @DisplayName("로그인한 사용자만 두 기본 주소로 추천 경로를 조회할 수 있고 한도를 넘으면 외부 요청을 중단한다.")
    @Test
    void movingRouteRequiresValidAddressesAndQuota() throws Exception {
        String url = "/api/v1/moving-routes";
        String body = """
                {"origin":"서울 중구 세종대로 110","destination":"부산 연제구 중앙대로 1001"}
                """;
        var customer = user(CustomUserDetails.from(42L, Role.USER, UserStatus.ACTIVE, null));
        mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isUnauthorized());
        mvc.perform(post(url).with(customer).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(routes, limits);
        when(routes.getMovingRoute(new MovingRouteRequest("서울 중구 세종대로 110", "부산 연제구 중앙대로 1001")))
                .thenReturn(new MovingRouteResponse(396638, 16669, List.of(new double[]{127, 37}, new double[]{129, 35})));
        mvc.perform(post(url).with(customer).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.distance").value(396638))
                .andExpect(jsonPath("$.data.duration").value(16669)).andExpect(jsonPath("$.data.points[0][0]").value(127.0));
        verify(limits).movingRoute(42L);
        doThrow(new BaseException(ResponseCode.TOO_MANY_REQUESTS)).when(limits).movingRoute(42L);
        mvc.perform(post(url).with(customer).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isTooManyRequests());
        verify(routes).getMovingRoute(any());
    }

    @DisplayName("앱 소셜 회원가입은 약관에 동의해야 완료되고, 다른 소셜 계정과 섞이지 않는다.")
    @Test
    void nativeSignupRequiresAgreementAndDoesNotMixProviderAccounts() throws Exception {
        String id = UUID.randomUUID().toString();
        when(oidc.getPayload(SocialProvider.KAKAO, "first")).thenReturn(
                new OidcPayload("kakao", "app", id, "user@example.org", "tester"));
        String signup = "/api/v1/auth/oauth/register";
        mvc.perform(post(signup).param("provider", "KAKAO").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"first\",\"termsAgreed\":false}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTH-005"));
        var pending = users.findBySocialProviderAndSocialId(SocialProvider.KAKAO, id).orElseThrow();
        assertThat(pending.getStatus()).isEqualTo(UserStatus.PENDING);
        mvc.perform(post(signup).param("provider", "KAKAO").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"first\",\"termsAgreed\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.userId").value(pending.getId()))
                .andExpect(jsonPath("$.data.refreshToken").isString());
        assertThat(users.findById(pending.getId()).orElseThrow().getStatus()).isEqualTo(UserStatus.ACTIVE);

        when(naver.getUserInfo("missing")).thenReturn(new NaverUserInfoResponse(null));
        mvc.perform(post(signup).param("provider", "NAVER").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"missing\",\"termsAgreed\":true}"))
                .andExpect(status().isUnauthorized());
        when(naver.getUserInfo("access")).thenReturn(new NaverUserInfoResponse(
                new NaverUserInfoResponse.Response(id, "user@example.org", "tester")));
        mvc.perform(post(signup).param("provider", "NAVER").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"idToken\":\"access\",\"termsAgreed\":true}"))
                .andExpect(status().isOk());
        assertThat(users.findBySocialProviderAndSocialId(SocialProvider.NAVER, id).orElseThrow().getId())
                .isNotEqualTo(pending.getId());
    }

    @DisplayName("앱 구글 로그인의 인가 코드가 로그인한 사용자의 것이 아니면 소셜 토큰을 저장하지 않는다.")
    @Test
    void nativeGoogleAuthorizationCodeMustBelongToTheSignedInUser() throws Exception {
        String id = UUID.randomUUID().toString();
        var payload = new OidcPayload("google", "app", id, "user@example.org", "tester");
        when(oidc.getPayload(SocialProvider.GOOGLE, "original")).thenReturn(payload);
        when(oidc.getPayload(SocialProvider.GOOGLE, "exchanged"))
                .thenReturn(new OidcPayload("google", "app", "different", null, "other"), payload);
        when(google.getToken(anyString(), anyString(), anyString(), eq("authorization_code"), anyString()))
                .thenReturn(new GoogleTokenResponse("access", 3600L, "social-refresh", "", "Bearer", "exchanged"));

        for (String code : new String[]{"first", "second"}) {
            mvc.perform(post("/api/v1/auth/oauth/register").param("provider", "GOOGLE")
                            .contentType(MediaType.APPLICATION_JSON).content("""
                                    {"idToken":"original","termsAgreed":true,"authCode":"%s"}
                                    """.formatted(code)))
                    .andExpect(status().isOk());
            var user = users.findBySocialProviderAndSocialId(SocialProvider.GOOGLE, id).orElseThrow();
            assertThat(user.getSocialRefreshToken()).isEqualTo(code.equals("first") ? null : "social-refresh");
        }
    }

    @DisplayName("이사 규모 수정은 업체와 관리자 API의 권한을 나누고, 빈 값은 400으로 거절한다.")
    @Test
    void movingScalesRequireRoleAndValidBody() throws Exception {
        String partnerUrl = "/api/v1/partner/service-info/moving-scales";
        String adminUrl = "/api/v1/admin/partner-applications/-1/moving-scales";
        var user = user(CustomUserDetails.from(-1L, Role.USER, UserStatus.ACTIVE, null));
        var partner = user(CustomUserDetails.from(-1L, Role.PARTNER, UserStatus.ACTIVE, null));
        var admin = user(CustomUserDetails.from(-1L, Role.ADMIN, UserStatus.ACTIVE, null));
        String body = "{\"movingScales\":[\"SMALL\"]}";

        mvc.perform(put(partnerUrl).with(user).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(put(adminUrl).with(partner).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        for (var request : List.of(put(partnerUrl).with(partner), put(adminUrl).with(admin))) {
            mvc.perform(request.contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PARTNER-001"));
        }
        mvc.perform(put(partnerUrl).with(partner).contentType(MediaType.APPLICATION_JSON).content("{\"movingScales\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @DisplayName("영업 정보 수정은 파트너 권한이 있어야 하고, 잘못된 값은 400으로 거절한다.")
    @Test
    void serviceInfoRequiresPartnerRoleAndValidBody() throws Exception {
        String url = "/api/v1/partner/service-info";
        String body = """
                {"regions":["SEOUL"],"oneTonTruckCount":%d,"twoPointFiveTonTruckCount":0,"fiveTonTruckCount":0,
                 "availableDays":["MONDAY"]}
                """;
        var user = user(CustomUserDetails.from(-1L, Role.USER, UserStatus.ACTIVE, null));
        var partner = user(CustomUserDetails.from(-1L, Role.PARTNER, UserStatus.ACTIVE, null));

        mvc.perform(put(url).contentType(MediaType.APPLICATION_JSON).content(body.formatted(1)))
                .andExpect(status().isUnauthorized());
        mvc.perform(put(url).with(user).contentType(MediaType.APPLICATION_JSON).content(body.formatted(1)))
                .andExpect(status().isForbidden());
        mvc.perform(put(url).with(partner).contentType(MediaType.APPLICATION_JSON).content(body.formatted(0)))
                .andExpect(status().isBadRequest());
        mvc.perform(put(url).with(partner).contentType(MediaType.APPLICATION_JSON).content(body.formatted(1)))
                .andExpect(status().isNotFound());
    }

    @DisplayName("업체 견적 API는 파트너만 쓸 수 있고, 잘못된 금액·날짜·상태는 400으로 거절한다.")
    @Test
    void partnerQuoteApiChecksRoleAndInput() throws Exception {
        String base = "/api/v1/partner";
        var user = user(CustomUserDetails.from(-1L, Role.USER, UserStatus.ACTIVE, null));
        var partner = user(CustomUserDetails.from(-1L, Role.PARTNER, UserStatus.ACTIVE, null));

        mvc.perform(get(base + "/quote-requests")).andExpect(status().isUnauthorized());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/partner/quote-requests/{quoteRequestId}/quote'].put").exists())
                .andExpect(jsonPath("$.components.schemas.PartnerServiceInfoRequest.properties.truckRegistered").doesNotExist());
        mvc.perform(get(base + "/quote-requests").with(user)).andExpect(status().isForbidden());
        mvc.perform(get(base + "/quote-requests").with(partner)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PARTNER-001"));
        mvc.perform(get(base + "/quote-requests").param("status", "UNKNOWN").with(partner)).andExpect(status().isBadRequest());
        mvc.perform(get(base + "/schedule").param("from", "2027-01-01").param("to", "2027-01-31").with(partner))
                .andExpect(status().isNotFound());
        mvc.perform(get(base + "/schedule").param("from", "2027-02-01").param("to", "2027-01-01").with(partner))
                .andExpect(status().isBadRequest());
        mvc.perform(put(base + "/quote-requests/1/quote").with(partner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"price\":0}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(base + "/settlements").with(user)).andExpect(status().isForbidden());
        mvc.perform(get(base + "/settlements").with(partner)).andExpect(status().isOk());
        mvc.perform(put(base + "/settlement-account").with(partner).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"bankName\":\"국민은행\",\"accountNumber\":\"12-34\",\"holderName\":\"이사찜\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/admin/quote-requests/1/complete").with(partner)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/settlements").with(partner)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/chat-reports").with(partner)).andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/chat-reports/1/messages").with(partner)).andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/chat/rooms/999999/block").with(user)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CHAT-001"));
        mvc.perform(post("/api/v1/chat/rooms/999999/reports").with(user).contentType(MediaType.APPLICATION_JSON)
                .content("{\"detail\":\"이유 없음\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/v1/quote-requests/999999/payments").with(user)).andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("PAYMENT-001"));
        mvc.perform(get("/api/v1/quote-requests").param("sort", "unknown").with(user)).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").isEmpty());
        mvc.perform(post("/api/v1/quote-requests/999999/complete").with(user)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("QUOTE-001"));
        String cancel = "/api/v1/quote-requests/999999/cancel";
        for (String body : new String[]{"{\"reason\":\"변경\"}", "{\"reason\":\"변경\",\"expectedStatus\":\"OPEN\"}"}) {
            mvc.perform(post(cancel).with(user).contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("QUOTE-001"));
        }
        mvc.perform(post(cancel).with(user).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"변경\",\"expectedStatus\":\"UNKNOWN\"}"))
                .andExpect(status().isBadRequest());
    }

    @DisplayName("AI 콜백은 본문을 읽기 전에 내부 토큰을 검증하고, 토큰 헤더가 중복되면 거부한다.")
    @Test
    void callbackAuthenticatesBeforeDecodingAndRejectsDuplicateSecrets() throws Exception {
        for (String header : new String[]{"", "invalid"}) {
            mvc.perform(post(CALLBACK).header("X-Internal-Token", header)
                            .contentType(MediaType.APPLICATION_JSON).content("{"))
                    .andExpect(status().isUnauthorized());
        }
        mvc.perform(post(CALLBACK).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(CALLBACK).header("X-Internal-Token", SECRET, "duplicate")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(CALLBACK).header("Authorization", bearer(UserStatus.ACTIVE, Role.ADMIN))
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(estimates);
    }

    @DisplayName("AI 콜백은 AI 서버 응답 형식을 받고, 중첩된 값이 잘못된 요청은 거부한다.")
    @Test
    void callbackAcceptsAiWireFormatAndRejectsInvalidNestedPayloads() throws Exception {
        String valid = """
                {"results":[{"image_id":11,"objects":[
                  {"label":"SOFA","type":"THREE_SEATER_SOFA","width":1400,"center_x":0.5,"volume":2.4,"ply_url":null}
                ]}]}
                """;
        mvc.perform(post(CALLBACK).header("X-Internal-Token", SECRET)
                        .contentType(MediaType.APPLICATION_JSON).content(valid))
                .andExpect(status().isOk()).andExpect(jsonPath("$.code").value("OK"));
        mvc.perform(post(CALLBACK).header("X-Internal-Token", SECRET)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"error\":\"AI unavailable\"}"))
                .andExpect(status().isOk());

        for (String input : new String[]{"{}", "{\"results\":[]}", "{\"results\":[null]}",
                valid.replace("1400", "-1"), valid.replace("\"SOFA\"", "0"),
                valid.replace("1400", "1200,\"width\":1400"), valid + "{}", valid.replace("11", "0"), valid.replace("\"SOFA\"", "null")}) {
            mvc.perform(post(CALLBACK).header("X-Internal-Token", SECRET)
                            .contentType(MediaType.APPLICATION_JSON).content(input))
                    .andExpect(status().isBadRequest());
        }
        verify(estimates, times(2)).saveFurnitureList(eq(123L), any(AIAnalysisResponse.class));
    }

    @DisplayName("AI 콜백은 사진 연결과 의류 추정 필드를 받고, 서로 맞지 않는 값은 거부한다.")
    @Test
    void callbackAcceptsLinkedClothingAndRejectsInconsistentEvidence() throws Exception {
        String payload = """
                {"results":[{"image_id":11,"objects":[
                  {"label":"clothing","object_id":"11:0","match_method":"ORIGINAL",
                  "center_x":160.4,"center_y":152.8,"bbox_xyxy":[10.4,50.4,310.4,255.2],
                  "confidence":0.93,"measurement_status":"ESTIMATED",
                  "clothing":{"model":"dan5-v1-post-v1","dan5":0.47,"post5":0.52736}}
                ]}]}
                """;
        mvc.perform(post(CALLBACK).header("X-Internal-Token", SECRET)
                        .contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk());
        for (String input : new String[]{
                payload.replace("0.52736", "0"), payload.replace("0.47", "-1"),
                payload.replace("0.93", "1.1"), payload.replace("310.4", "5"),
                payload.replace("ESTIMATED", "MEASURED"), payload.replace("ORIGINAL", "UNRELATED"),
                payload.replace("\"label\":\"clothing\"", "\"label\":\"sofa\""),
                payload.replace("\"11:0\"", "null"), payload.replace("0.47", "0.00000001"),
        }) {
            mvc.perform(post(CALLBACK).header("X-Internal-Token", SECRET)
                            .contentType(MediaType.APPLICATION_JSON).content(input))
                    .andExpect(status().isBadRequest());
        }
        verify(estimates, times(1)).saveFurnitureList(eq(123L), any(AIAnalysisResponse.class));
    }

    @DisplayName("역할과 약관 동의 여부는 DB의 현재 값으로 검사한다.")
    @Test
    void roleAndTermsChecksUseCurrentDatabaseValues() throws Exception {
        String pending = bearer(UserStatus.PENDING, Role.USER);
        mvc.perform(get("/api/v1/estimates").header("Authorization", pending))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/auth/agree-terms").header("Authorization", pending))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data").value(false));
        mvc.perform(post("/api/v1/auth/agree-terms").header("Authorization", pending))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/users/me").header("Authorization", pending))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.name").value("tester"));
        mvc.perform(get("/api/v1/admin/users").header("Authorization", pending))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/partner-credits/balance").header("Authorization", pending))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/users").header("Authorization", bearer(UserStatus.ACTIVE, Role.ADMIN)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.content").isArray());
    }

    @DisplayName("세션 저장소에 연결할 수 없으면 로그인 만료가 아닌 503으로 응답한다.")
    @Test
    void failedSessionStorageIsNotAnExpiredLogin() throws Exception {
        String token = bearer(UserStatus.ACTIVE, Role.USER);
        doThrow(new DataAccessResourceFailureException("sensitive-connection-details"))
                .when(sessions).isActive(anyLong(), anyString());
        var failure = mvc.perform(get("/api/v1/estimates").header("Authorization", token))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.code").value("COMMON-010"))
                .andReturn().getResponse();
        assertThat(failure.getContentAsString()).doesNotContain("sensitive-connection-details");
        verifyNoInteractions(estimates);
    }

    @DisplayName("인증되지 않았거나 만료된 세션의 요청은 비즈니스 로직에 도달하지 않는다.")
    @Test
    void anonymousAndRevokedRequestsNeverReachBusinessLogic() throws Exception {
        mvc.perform(get("/api/v1/estimates")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/estimates").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("AUTH-004"));
        var pair = jwt.issueToken(123L, Role.USER);
        mvc.perform(get("/api/v1/estimates").header("Authorization", "Bearer " + pair.refreshToken()))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/estimates").header("Authorization", "Bearer " + pair.accessToken()))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(estimates);
    }

    @DisplayName("Origin이 null이면 CORS 요청을 거부하고, 설정된 로컬 앱 주소는 허용한다.")
    @Test
    void corsRejectsOpaqueOriginsAndAllowsTheConfiguredLocalApp() throws Exception {
        mvc.perform(options("/api/v1/users/me").header("Origin", "null")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isForbidden());
        mvc.perform(options("/api/v1/users/me").header("Origin", "http://localhost:8081")
                        .header("Access-Control-Request-Method", "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:8081"));
    }

    @DisplayName("Authorization 헤더가 여러 개면 거부하고, 쿼리 파라미터의 토큰은 인증에 쓰지 않는다.")
    @Test
    void rejectsAmbiguousAuthorizationAndNeverAcceptsQueryTokens() throws Exception {
        String valid = bearer(UserStatus.ACTIVE, Role.USER);
        mvc.perform(get("/api/v1/users/me").header("Authorization", valid, valid))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("AUTH-006"));
        mvc.perform(get("/api/v1/users/me").param("accessToken", valid.substring(7)))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/auth/logout").header("Authorization", valid))
                .andExpect(status().isOk());
        verify(sessions).revoke(anyLong(), anyString());
    }

    @DisplayName("요청 본문이 너무 크거나 요청 한도를 넘으면 서비스를 호출하기 전에 거부한다.")
    @Test
    void rejectsOversizedBodiesAndEnforcesResourceLimitsBeforeCallingServices() throws Exception {
        String valid = bearer(UserStatus.ACTIVE, Role.USER);
        String summary = "/api/v1/estimates/chat-summary";
        mvc.perform(post(summary).header("Authorization", valid)
                        .contentType(MediaType.TEXT_PLAIN).content("x".repeat(128 * 1024 + 1)))
                .andExpect(status().is(413));
        verifyNoInteractions(limits);
        doThrow(new BaseException(ResponseCode.TOO_MANY_REQUESTS)).when(limits).summarize(anyLong());
        mvc.perform(post(summary).header("Authorization", valid)
                        .contentType(MediaType.APPLICATION_JSON).content("\"대화 내용\""))
                .andExpect(status().isTooManyRequests());
        verifyNoInteractions(estimates);
    }

    @DisplayName("견적 수정 요청이 잘못되면 기존 견적 항목을 바꾸지 않고 거부한다.")
    @Test
    void rejectsInvalidEstimateUpdatesWithoutReplacingExistingItems() throws Exception {
        String valid = bearer(UserStatus.ACTIVE, Role.USER);
        for (String json : new String[]{"{}", "{\"items\":[null]}",
                "{\"items\":[{\"category\":\"TRUCK\",\"type\":\"BOX_5\",\"quantity\":2}]}",
                "{\"items\":[{\"category\":\"BOX\",\"type\":\"BOX_5\",\"quantity\":-1}]}"}) {
            mvc.perform(patch("/api/v1/estimates/42/items").header("Authorization", valid)
                            .contentType(MediaType.APPLICATION_JSON).content(json))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(patch("/api/v1/estimates/42/furniture").header("Authorization", valid)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"furnitureId\":1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(patch("/api/v1/estimates/42").header("Authorization", valid)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"startLocation\":{}}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(estimates);
        mvc.perform(patch("/api/v1/estimates/42/items").header("Authorization", valid)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"items\":[]}"))
                .andExpect(status().isOk());
        verify(estimates).updateItems(eq(42L), any(), anyLong());
    }

    @DisplayName("API 문서가 정상적으로 제공된다.")
    @Test
    void servesOpenApiAfterFrameworkUpgrade() throws Exception {
        mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andExpect(jsonPath("$.paths").isMap());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk())
                .andExpect(header().string("X-Frame-Options", "DENY"));
    }

    private String bearer(UserStatus status, Role role) {
        UserEntity user = UserEntity.socialSignup("tester", "user@example.org", SocialProvider.GOOGLE,
                UUID.randomUUID().toString(), status);
        user.updateRole(role);
        users.save(user);
        when(sessions.isActive(eq(user.getId()), anyString())).thenReturn(true);
        return "Bearer " + jwt.issueToken(user.getId(), role).accessToken();
    }
}
