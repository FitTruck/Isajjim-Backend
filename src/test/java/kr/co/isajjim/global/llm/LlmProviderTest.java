package kr.co.isajjim.global.llm;

import com.google.genai.Client;
import com.google.genai.errors.ApiException;
import com.google.genai.errors.GenAiIOException;
import com.google.genai.types.HttpOptions;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LlmProviderTest {

    @DisplayName("동시 요약 요청이 한도를 넘으면 바로 실패하고, 오류가 난 요청은 한도를 반환한다.")
    @Test
    void concurrentSummariesFailFastAndErrorsReleaseCapacity() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var calls = new AtomicInteger();
        var blocked = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        server.createContext("/", request -> {
            try (request) {
                request.getRequestBody().readAllBytes();
                int count = calls.incrementAndGet();
                if (count == 1) {
                    blocked.countDown();
                    release.await(10, TimeUnit.SECONDS);
                }
                String json = count == 2 ? "{\"error\":{\"code\":400,\"message\":\"rejected\"}}" : """
                        {"candidates":[{"content":{"role":"model","parts":[{"text":"summary"}]},"finishReason":"STOP"}]}
                        """;
                byte[] body = json.getBytes(StandardCharsets.UTF_8);
                request.getResponseHeaders().set("Content-Type", "application/json");
                request.sendResponseHeaders(count == 2 ? 400 : 200, body.length);
                request.getResponseBody().write(body);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        });
        server.start();
        var executor = Executors.newSingleThreadExecutor();
        var options = HttpOptions.builder().baseUrl("http://127.0.0.1:" + server.getAddress().getPort())
                .timeout(15_000).build();
        try (var client = Client.builder().apiKey("test-only").vertexAI(false).httpOptions(options).build()) {
            var summaries = new LlmProvider(new GeminiCaller(List.of(client)), "test-model", "", 15, 1);
            var first = executor.submit(() -> summaries.llmCall("first"));
            assertThat(blocked.await(10, TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(() -> summaries.llmCall("busy")).isInstanceOfSatisfying(BaseException.class,
                    error -> assertThat(error.getResponseCode()).isEqualTo(ResponseCode.TOO_MANY_REQUESTS));
            release.countDown();
            assertThat(first.get(10, TimeUnit.SECONDS)).isEqualTo("summary");
            assertThatThrownBy(() -> summaries.llmCall("invalid")).isInstanceOf(RuntimeException.class);
            assertThat(summaries.llmCall("retry")).isEqualTo("summary");
            assertThat(calls).hasValue(3);
        } finally {
            release.countDown();
            executor.shutdownNow();
            server.stop(0);
        }
    }

    @DisplayName("첫 모델이 일시적으로 응답할 수 없으면 재시도 없이 대체 모델로 요약한다.")
    @ParameterizedTest
    @ValueSource(ints = {404, 408, 429, 500, 502, 503, 504})
    void usesFallbackModelWhenPrimaryIsUnavailable(int status) throws Exception {
        try (var gemini = new FakeGemini(Map.of("primary", new Reply(status, 0)))) {
            assertThat(gemini.provider("backup", 10).llmCall("대화")).isEqualTo("backup 요약");
            // 408은 HTTP 클라이언트(OkHttp)가 대기 없이 한 번 더 보낸다.
            assertThat(gemini.calledModels()).containsExactlyElementsOf(status == 408
                    ? List.of("primary", "primary", "backup") : List.of("primary", "backup"));
        }
    }

    @DisplayName("첫 모델이 제한 시간의 절반 안에 답하지 않으면 대체 모델로 요약하고, 로그에 대화를 남기지 않는다.")
    @Test
    @ExtendWith(OutputCaptureExtension.class)
    void usesFallbackModelWhenPrimaryTimesOut(CapturedOutput output) throws Exception {
        try (var gemini = new FakeGemini(Map.of("primary", new Reply(200, 5_000)))) {
            var provider = gemini.provider("backup", 2);
            long start = System.nanoTime();

            assertThat(provider.llmCall("비밀 대화")).isEqualTo("backup 요약");

            assertThat(Duration.ofNanos(System.nanoTime() - start)).isBetween(Duration.ofMillis(900), Duration.ofSeconds(2));
            assertThat(gemini.calledModels()).containsExactly("primary", "backup");
            assertThat(output).contains("primary", "backup").doesNotContain("비밀 대화");
        }
    }

    @DisplayName("두 모델이 모두 답하지 않으면 제한 시간 안에 실패한다.")
    @Test
    void failsWithinTimeLimitWhenAllModelsTimeOut() throws Exception {
        var slow = new Reply(200, 5_000);
        try (var gemini = new FakeGemini(Map.of("primary", slow, "backup", slow))) {
            var provider = gemini.provider("backup", 2);
            long start = System.nanoTime();

            assertThatThrownBy(() -> provider.llmCall("대화")).isInstanceOf(GenAiIOException.class);

            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(3));
            assertThat(gemini.calledModels()).containsExactly("primary", "backup");
        }
    }

    @DisplayName("잘못된 요청이나 인증 오류는 대체 모델로 다시 보내지 않는다.")
    @ParameterizedTest
    @ValueSource(ints = {400, 401, 403})
    void doesNotUseFallbackModelForRejectedRequests(int status) throws Exception {
        try (var gemini = new FakeGemini(Map.of("primary", new Reply(status, 0)))) {
            var provider = gemini.provider("backup", 10);
            assertThatThrownBy(() -> provider.llmCall("대화")).isInstanceOf(ApiException.class);
            assertThat(gemini.calledModels()).containsExactly("primary");
        }
    }

    @DisplayName("대체 모델이 비어 있거나 첫 모델과 같으면 한 번만 호출한다.")
    @ParameterizedTest
    @ValueSource(strings = {"", " ", "primary"})
    void callsOnceWithoutDistinctFallbackModel(String fallback) throws Exception {
        try (var gemini = new FakeGemini(Map.of("primary", new Reply(503, 0)))) {
            var provider = gemini.provider(fallback, 10);
            assertThatThrownBy(() -> provider.llmCall("대화")).isInstanceOf(ApiException.class);
            assertThat(gemini.calledModels()).containsExactly("primary");
        }
    }

    private record Reply(int status, long delayMillis) {
    }

    /** 모델별로 정한 상태 코드와 지연으로 응답한다. 정하지 않은 모델은 바로 성공한다. */
    private static final class FakeGemini implements AutoCloseable {
        private final Queue<String> calls = new ConcurrentLinkedQueue<>();
        private final ExecutorService executor = Executors.newCachedThreadPool();
        private final HttpServer server;
        private final Client client;

        private FakeGemini(Map<String, Reply> replies) throws IOException {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(executor);
            server.createContext("/", request -> respond(request, replies));
            server.start();
            var options = HttpOptions.builder().baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).build();
            client = Client.builder().apiKey("test-only").vertexAI(false).httpOptions(options).build();
        }

        private void respond(HttpExchange request, Map<String, Reply> replies) throws IOException {
            try (request) {
                request.getRequestBody().readAllBytes();
                String model = request.getRequestURI().getPath().replaceAll(".*/models/|:generateContent", "");
                calls.add(model);
                Reply reply = replies.getOrDefault(model, new Reply(200, 0));
                Thread.sleep(reply.delayMillis());
                String json = reply.status() == 200
                        ? "{\"candidates\":[{\"content\":{\"role\":\"model\",\"parts\":[{\"text\":\"%s 요약\"}]},\"finishReason\":\"STOP\"}]}".formatted(model)
                        : "{\"error\":{\"code\":%d,\"message\":\"rejected\"}}".formatted(reply.status());
                byte[] body = json.getBytes(StandardCharsets.UTF_8);
                request.getResponseHeaders().set("Content-Type", "application/json");
                request.sendResponseHeaders(reply.status(), body.length);
                request.getResponseBody().write(body);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }

        private LlmProvider provider(String fallbackModel, int timeLimitSeconds) {
            return new LlmProvider(new GeminiCaller(List.of(client)), "primary", fallbackModel, timeLimitSeconds, 1);
        }

        private List<String> calledModels() {
            return List.copyOf(calls);
        }

        @Override
        public void close() {
            client.close();
            executor.shutdownNow();
            server.stop(0);
        }
    }
}
