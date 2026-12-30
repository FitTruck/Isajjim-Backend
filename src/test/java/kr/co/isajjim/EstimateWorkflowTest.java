package kr.co.isajjim;

import com.google.firebase.FirebaseApp;
import com.google.genai.Client;
import kr.co.isajjim.domains.estimate.persistence.repository.EstimateRepository;
import kr.co.isajjim.domains.user.domain.constant.Role;
import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.domains.user.persistence.repository.UserRepository;
import kr.co.isajjim.global.security.constant.SocialProvider;
import kr.co.isajjim.global.security.token.JwtProvider;
import kr.co.isajjim.global.security.token.Token;
import org.hamcrest.Matcher;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.ConfigurableListableBeanFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import software.amazon.awssdk.services.s3.S3Client;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.data.jpa.repositories.bootstrap-mode=deferred")
@ActiveProfiles("test")
@AutoConfigureMockMvc
// 이 클래스만 쓰는 지연 초기화 컨텍스트는 종료해 다음 테스트로 전환할 때 30초 대기를 피한다.
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@EnabledIfEnvironmentVariable(named = "ISAJJIM_REDIS_TEST_PORT", matches = "[0-9]+")
class EstimateWorkflowTest {

    private static final String ESTIMATES = "/api/v1/estimates";
    private static final String REFRESH = "/api/v1/users/reissue";
    private final List<Long> userIds = new ArrayList<>();
    private Long estimateId;

    @Autowired private ConfigurableListableBeanFactory beans;
    @Autowired private MockMvc mvc;
    @Autowired private JsonMapper json;
    @Autowired private UserRepository users;
    @Autowired private EstimateRepository estimates;
    @Autowired private JwtProvider jwt;
    @Autowired private StringRedisTemplate redis;
    @MockitoBean private FirebaseApp firebase;
    @MockitoBean private Client gemini;

    @AfterEach
    void removeFixtures() {
        if (estimateId != null) {
            estimates.deleteById(estimateId);
        }
        for (Long id : userIds) {
            redis.delete(List.of("quota:upload:" + id, "quota:analysis:" + id, "auth:sessions:" + id));
            users.deleteById(id);
        }
    }

    @DisplayName("S3 동기 클라이언트는 처음 사용할 때 생성되고 비동기 전송 없이 동작한다.")
    @Test
    void synchronousStorageClientIsAvailableOnDemandWithoutAsyncTransport() {
        assertThat(beans.containsSingleton("s3Client")).isFalse();
        assertThat(beans.getBean(S3Client.class).serviceName()).isEqualTo("s3");
    }

    @DisplayName("업로드 URL 발급부터 AI 분석까지 이어지고, 견적서는 소유자만 수정하며 모르는 항목은 비워 둘 수 있다.")
    @Test
    void signedUploadToAnalysisAndOwnerOnlyUpdates() throws Exception {
        mvc.perform(get("/api/health")).andExpect(status().isOk());
        String owner = "Bearer " + login().accessToken();
        String other = "Bearer " + login().accessToken();
        JsonNode upload = json.readTree(mvc.perform(post("/api/v1/presigned-url")
                        .header(AUTHORIZATION, owner).contentType(APPLICATION_JSON)
                        .content("{\"folder\":\"ROOM\",\"fileNames\":[\"room.jpg\"]}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.urls[0].presignedUrl").isString())
                .andReturn().getResponse().getContentAsByteArray()).at("/data/urls/0");
        String url = upload.get("fileUrl").asString();
        assertThat(url).startsWith("https://test-bucket.s3.ap-northeast-2.amazonaws.com/room/" + userIds.get(0) + "/");
        String body = "{\"imageUrls\":[\"" + url + "\"]}";
        mvc.perform(post(ESTIMATES).header(AUTHORIZATION, other).contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());
        estimateId = json.readTree(mvc.perform(post(ESTIMATES).header(AUTHORIZATION, owner)
                        .contentType(APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray())
                .at("/data/estimateId").asLong();
        String detail = ESTIMATES + "/" + estimateId;

        var events = mvc.perform(get(detail + "/sse").header(AUTHORIZATION, owner))
                .andExpect(request().asyncStarted()).andReturn();
        events.getAsyncResult(15_000);
        var response = mvc.perform(asyncDispatch(events)).andExpect(status().isOk()).andReturn().getResponse();
        assertThat(response.getContentAsString()).containsSubsequence("EventStream Created.", "COMPLETED");
        mvc.perform(get(detail).header(AUTHORIZATION, other)).andExpect(status().isForbidden());
        mvc.perform(get(detail + "/sse").header(AUTHORIZATION, other)).andExpect(status().isForbidden());
        mvc.perform(post(detail + "/callback")
                        .header("X-Internal-Token", "callback-test-only-for-local-spring-mockmvc")
                        .contentType(APPLICATION_JSON).content("{\"error\":\"disabled\"}"))
                .andExpect(status().isUnauthorized());

        String update = """
                {"date":"2030-05-04","startLocation":{"address":"test","buildingType":"APARTMENT",
                 "roomSize":"UNDER_10","floor":"FL_1","elevator":true,"ladderTruck":"REQUIRED",
                 "roomType":"STUDIO","duplex":false,"groundStair":false,"parking":true}}
                """;
        mvc.perform(patch(detail).header(AUTHORIZATION, other).contentType(APPLICATION_JSON).content(update))
                .andExpect(status().isForbidden());
        mvc.perform(patch(detail).header(AUTHORIZATION, owner).contentType(APPLICATION_JSON).content(update))
                .andExpect(status().isOk());
        mvc.perform(get(detail).header(AUTHORIZATION, owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.aiStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.data.preferredMovingDate").value("2030-05-04"))
                .andExpect(jsonPath("$.data.startLocation.address").value("test"))
                .andExpect(jsonPath("$.data.images[0].imageUrl").value(signed(url)))
                .andExpect(jsonPath("$.data.images[0].furnitureList.length()").value(2));
        mvc.perform(get(ESTIMATES).header(AUTHORIZATION, owner))
                .andExpect(jsonPath("$.data.items[0].images[0].imageUrl").value(signed(url)));

        // 이미 답한 항목도 '모름'으로 바꿀 수 있다.
        String unknown = """
                {"startLocation":{"address":"test","buildingType":"APARTMENT",
                 "roomSize":null,"floor":"FL_1","elevator":null,"ladderTruck":"NEED_CONFIRM",
                 "roomType":"STUDIO","duplex":false,"groundStair":false,"parking":null}}
                """;
        mvc.perform(patch(detail).header(AUTHORIZATION, owner).contentType(APPLICATION_JSON).content(unknown))
                .andExpect(status().isOk());
        mvc.perform(get(detail).header(AUTHORIZATION, owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.startLocation.address").value("test"))
                .andExpect(jsonPath("$.data.startLocation.roomSize").doesNotExist())
                .andExpect(jsonPath("$.data.startLocation.elevator").doesNotExist())
                .andExpect(jsonPath("$.data.startLocation.parking").doesNotExist());
        mvc.perform(patch(detail).header(AUTHORIZATION, owner).contentType(APPLICATION_JSON)
                        .content(unknown.replace("\"NEED_CONFIRM\"", "null")))
                .andExpect(status().isBadRequest());
        // 필드가 빠진 요청은 '모름'으로 저장하지 않고 거부한다.
        for (String field : List.of("\"roomSize\":null,", "\"elevator\":null,", ",\"parking\":null")) {
            mvc.perform(patch(detail).header(AUTHORIZATION, owner).contentType(APPLICATION_JSON)
                            .content(unknown.replace(field, "")))
                    .andExpect(status().isBadRequest());
        }
        // 서명 주소는 응답에만 넣고 DB에는 원래 주소를 그대로 둔다.
        assertThat(estimates.findImages(userIds.get(0))).extracting("url").containsExactly(url);
        mvc.perform(get(ESTIMATES).header(AUTHORIZATION, other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.items").isEmpty());
    }

    @DisplayName("재발급되거나 로그아웃된 세션의 토큰으로는 견적서를 조회하거나 토큰을 재발급할 수 없다.")
    @Test
    void rotatedAndRevokedSessionsCannotReadOrRefresh() throws Exception {
        Token token = login();
        String initial = "{\"refreshToken\":\"" + token.refreshToken() + "\"}";
        JsonNode next = json.readTree(mvc.perform(post(REFRESH).contentType(APPLICATION_JSON).content(initial))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).get("data");
        mvc.perform(post(REFRESH).contentType(APPLICATION_JSON).content(initial)).andExpect(status().isUnauthorized());
        mvc.perform(get(ESTIMATES).header(AUTHORIZATION, "Bearer " + token.accessToken()))
                .andExpect(status().isUnauthorized());
        String access = "Bearer " + next.get("accessToken").asString();
        mvc.perform(get(ESTIMATES).header(AUTHORIZATION, access)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/auth/logout").header(AUTHORIZATION, access)).andExpect(status().isOk());
        mvc.perform(get(ESTIMATES).header(AUTHORIZATION, access)).andExpect(status().isUnauthorized());
        mvc.perform(post(REFRESH).contentType(APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + next.get("refreshToken").asString() + "\"}"))
                .andExpect(status().isUnauthorized());
    }

    private static Matcher<String> signed(String url) {
        return allOf(startsWith(url + "?"), containsString("X-Amz-Expires=600"), containsString("X-Amz-Signature="));
    }

    private Token login() {
        String id = UUID.randomUUID().toString();
        UserEntity user = users.save(UserEntity.socialSignup("tester", id + "@example.org",
                SocialProvider.GOOGLE, id, UserStatus.ACTIVE));
        userIds.add(user.getId());
        return jwt.issueToken(user.getId(), Role.USER);
    }
}
