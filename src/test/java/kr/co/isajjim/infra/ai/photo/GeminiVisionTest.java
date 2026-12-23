package kr.co.isajjim.infra.ai.photo;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import kr.co.isajjim.global.llm.GeminiCaller;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

@ExtendWith(OutputCaptureExtension.class)
class GeminiVisionTest {

    private static final Photo.PixelSize SIZE = new Photo.PixelSize(1000, 1000);
    private static final byte[] JPEG = {1, 2, 3};
    private static final String EMPTY_ROOM = answered("STOP", "{\\\"objects\\\":[]}");

    private record Reply(int status, String body) {}

    private final Map<String, Reply> replies = new HashMap<>();
    private final List<String> models = new ArrayList<>();
    private final List<JsonNode> requests = new ArrayList<>();
    private HttpServer server;
    private Client client;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", this::respond);
        server.start();
        client = Client.builder().apiKey("test-only").vertexAI(false).httpOptions(HttpOptions.builder()
                .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).build()).build();
    }

    @AfterEach
    void stop() {
        client.close();
        server.stop(0);
    }

    @DisplayName("사진과 질문, 답변 형식만 보내고 받은 물건을 돌려준다.")
    @Test
    void sendsPhotoWithPromptAndSchema() {
        replies.put("primary", new Reply(200, answered("STOP", "{\\\"objects\\\":[{\\\"label\\\":\\\"desk\\\","
                + "\\\"box_2d\\\":[1,2,30,40],\\\"confidence\\\":1,\\\"width_cm\\\":120,\\\"depth_cm\\\":60,\\\"height_cm\\\":72}]}")));

        assertThat(detect("backup")).singleElement()
                .satisfies(item -> assertThat(item.size()).isEqualTo(new Detection.Size(1200, 600, 720)));

        assertThat(models).containsExactly("primary");
        JsonNode parts = requests.get(0).at("/contents/0/parts");
        assertThat(parts.size()).isEqualTo(2);
        assertThat(Base64.getDecoder().decode(parts.at("/0/inlineData/data").stringValue())).isEqualTo(JPEG);
        assertThat(parts.at("/1/text").stringValue()).startsWith("사진에서 이사할 때 옮길 수 있는 가구");
        JsonNode config = requests.get(0).get("generationConfig");
        assertThat(config.at("/thinkingConfig/thinkingLevel").stringValue()).isEqualTo("LOW");
        assertThat(config.get("responseMimeType").stringValue()).isEqualTo("application/json");
        assertThat(config.at("/responseJsonSchema/required/0").stringValue()).isEqualTo("objects");
    }

    @DisplayName("첫 모델이 응답할 수 없으면 대체 모델로 분석한다.")
    @ParameterizedTest
    @ValueSource(ints = {404, 429, 500, 503})
    void usesFallbackModelWhenPrimaryIsUnavailable(int status) {
        replies.put("primary", new Reply(status, error(status)));
        assertThat(detect("backup")).isEmpty();
        assertThat(models).containsExactly("primary", "backup");
    }

    @DisplayName("첫 모델의 답변이 잘렸거나 형식이 틀리면 대체 모델로 분석한다.")
    @Test
    void usesFallbackModelWhenAnswerIsUnusable() {
        for (String body : List.of(answered("MAX_TOKENS", "{\\\"objects\\\":[]}"), answered("STOP", "모르겠어요"),
                "{\"candidates\":[]}", "{}")) {
            models.clear();
            replies.put("primary", new Reply(200, body));
            assertThat(detect("backup")).isEmpty();
            assertThat(models).containsExactly("primary", "backup");
        }
    }

    @DisplayName("사진을 거절당하면 다른 모델에 다시 보내지 않는다.")
    @Test
    void doesNotForwardBlockedPhotos() {
        for (String body : List.of("{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}",
                answered("SAFETY", ""), answered("SOME_NEW_REASON", ""))) {
            models.clear();
            replies.put("primary", new Reply(200, body));
            assertThatThrownBy(() -> detect("backup")).isInstanceOf(PhotoAnalysisException.class);
            assertThat(models).containsExactly("primary");
        }
    }

    @DisplayName("인증 오류는 바로 실패하고, 로그에 제공자의 오류 본문을 남기지 않는다.")
    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403})
    void failsImmediatelyWhenRequestIsRejected(int status, CapturedOutput output) {
        replies.put("primary", new Reply(status, error(status)));
        assertThatThrownBy(() -> detect("backup")).isInstanceOf(PhotoAnalysisException.class)
                .hasMessage("Gemini HTTP " + status).hasNoCause();
        assertThat(models).containsExactly("primary");
        assertThat(output).doesNotContain("provider detail");
    }

    @DisplayName("대체 모델이 없으면 첫 모델의 실패가 최종 결과다.")
    @Test
    void failsWithoutFallbackModel() {
        replies.put("primary", new Reply(503, error(503)));
        assertThatThrownBy(() -> detect("")).isInstanceOf(PhotoAnalysisException.class);
        assertThat(models).containsExactly("primary");
    }

    private List<Detection> detect(String fallback) {
        return new GeminiVision(new GeminiCaller(List.of(client)), "primary", fallback).detect(JPEG, SIZE, 1L);
    }

    private void respond(HttpExchange request) throws IOException {
        try (request) {
            String model = request.getRequestURI().getPath().replaceAll(".*/models/|:generateContent", "");
            models.add(model);
            requests.add(JsonMapper.shared().readTree(request.getRequestBody().readAllBytes()));
            Reply reply = replies.getOrDefault(model, new Reply(200, EMPTY_ROOM));
            byte[] body = reply.body().getBytes(StandardCharsets.UTF_8);
            request.getResponseHeaders().set("Content-Type", "application/json");
            request.sendResponseHeaders(reply.status(), body.length);
            request.getResponseBody().write(body);
        }
    }

    private static String answered(String finishReason, String text) {
        return """
                {"candidates":[{"content":{"role":"model","parts":[{"text":"생각","thought":true},{"text":"%s"}]},\
                "finishReason":"%s"}],"usageMetadata":{"totalTokenCount":10}}""".formatted(text, finishReason);
    }

    private static String error(int status) {
        return "{\"error\":{\"code\":%d,\"message\":\"provider detail\"}}".formatted(status);
    }
}
