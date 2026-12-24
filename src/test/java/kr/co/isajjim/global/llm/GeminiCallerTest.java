package kr.co.isajjim.global.llm;

import com.google.genai.Client;
import com.google.genai.errors.ApiException;
import com.google.genai.errors.GenAiIOException;
import com.google.genai.types.GenerateContentConfig;
import com.google.genai.types.HttpOptions;
import com.google.genai.types.HttpRetryOptions;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import kr.co.isajjim.global.config.llm.LlmConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(OutputCaptureExtension.class)
class GeminiCallerTest {

    private static final List<String> MODELS = List.of("best", "light");

    /** "키/모델"별 응답 상태. 정하지 않으면 200이고, 0이면 답하지 않는다. */
    private final Map<String, Integer> statuses = new ConcurrentHashMap<>();
    /** "키/모델"별로 400과 함께 보낼, 쓸 수 없는 키라는 안내 */
    private final Map<String, String> invalidKeys = new ConcurrentHashMap<>();
    private final List<String> calls = new CopyOnWriteArrayList<>();
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private HttpServer server;
    private Client paid;
    private Client free;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(executor);
        server.createContext("/", this::respond);
        server.start();
        paid = client("paid-key");
        free = client("free-key");
    }

    @AfterEach
    void stop() {
        free.close();
        paid.close();
        executor.shutdownNow();
        server.stop(0);
    }

    @DisplayName("첫 키의 다른 모델이 답하면 다음 키를 쓰지 않는다.")
    @Test
    void staysOnFirstKeyWhileItAnswers() {
        statuses.put("paid-key/best", 429);
        assertThat(call()).isEqualTo("light");
        assertThat(calls).containsExactly("paid-key/best", "paid-key/light");
    }

    @DisplayName("첫 키의 모든 모델이 한도를 넘으면 다음 키의 첫 모델부터 쓰고, 로그에 키를 남기지 않는다.")
    @Test
    void movesToNextKeyWhenEveryModelIsLimited(CapturedOutput output) {
        statuses.putAll(Map.of("paid-key/best", 429, "paid-key/light", 429));
        assertThat(call()).isEqualTo("best");
        assertThat(calls).containsExactly("paid-key/best", "paid-key/light", "free-key/best");
        assertThat(output).contains("429").doesNotContain("paid-key", "free-key", "provider detail");
    }

    @DisplayName("첫 키의 크레딧이 없거나 키가 막히면 그 키의 다른 모델은 건너뛰고 다음 키를 쓴다.")
    @ParameterizedTest
    @ValueSource(ints = {401, 402, 403})
    void skipsRejectedKey(int status) {
        statuses.put("paid-key/best", status);
        assertThat(call()).isEqualTo("best");
        assertThat(calls).containsExactly("paid-key/best", "free-key/best");
    }

    @DisplayName("첫 키가 잘못됐거나 만료돼 400으로 거절돼도 다음 키를 쓰고, 로그에 오류 본문을 남기지 않는다.")
    @ParameterizedTest
    @ValueSource(strings = {"API key not valid. Please pass a valid API key.", "API key expired. Please renew the API key."})
    void skipsInvalidKey(String message, CapturedOutput output) {
        invalidKeys.put("paid-key/best", message);
        assertThat(call()).isEqualTo("best");
        assertThat(calls).containsExactly("paid-key/best", "free-key/best");
        assertThat(output).contains("HTTP 400").doesNotContain("paid-key", "free-key", message, "API_KEY_INVALID");
    }

    @DisplayName("요청 자체가 잘못되면 다른 모델이나 키로 다시 보내지 않는다.")
    @Test
    void doesNotRepeatInvalidRequest() {
        statuses.put("paid-key/best", 400);
        assertThatThrownBy(this::call).isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(400));
        assertThat(calls).containsExactly("paid-key/best");
    }

    @DisplayName("쓸 수 없는 답을 한 모델에는 키를 바꿔 다시 묻지 않는다.")
    @Test
    void doesNotAskSameModelAgainAfterUnusableAnswer() {
        statuses.put("paid-key/light", 429);
        String answer = caller(paid, free).call("시험", MODELS, Duration.ofSeconds(10), (client, model, timeout) -> {
            String text = send(client, model, timeout);
            if (model.equals("best")) {
                throw new UnusableAnswerException("형식 오류");
            }
            return text;
        });
        assertThat(answer).isEqualTo("light");
        assertThat(calls).containsExactly("paid-key/best", "paid-key/light", "free-key/light");
    }

    @DisplayName("모든 키가 실패하면 마지막 실패를 알린다.")
    @Test
    void failsWithLastErrorWhenEveryKeyFails() {
        statuses.putAll(Map.of("paid-key/best", 402, "free-key/best", 429, "free-key/light", 429));
        assertThatThrownBy(this::call).isInstanceOfSatisfying(ApiException.class, e -> assertThat(e.code()).isEqualTo(429));
        assertThat(calls).containsExactly("paid-key/best", "free-key/best", "free-key/light");
    }

    @DisplayName("첫 키에서 제한 시간을 다 쓰면 다음 키를 시작하지 않는다.")
    @Test
    void doesNotStartNextKeyAfterTimeLimit() {
        statuses.putAll(Map.of("paid-key/best", 0, "paid-key/light", 0));
        long start = System.nanoTime();
        assertThatThrownBy(() -> caller(paid, free).call("시험", MODELS, Duration.ofSeconds(1), this::send))
                .isInstanceOf(GenAiIOException.class);
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
        assertThat(calls).containsExactly("paid-key/best", "paid-key/light");
    }

    /** 첫 키는 환경 변수에서만 읽으므로 시험용 클라이언트로 바꾼다. */
    @Configuration
    static class TestKeys extends LlmConfig {
        @Bean(destroyMethod = "close")
        @Override
        public Client geminiClient(int readSeconds) {
            return Client.builder().apiKey("first-key").vertexAI(false).build();
        }
    }

    record InjectedClients(List<Client> clients) {}

    @DisplayName("두 번째 키는 값이 있을 때만 만들고, 첫 키 다음에 쓴다.")
    @Test
    void registersFallbackKeyOnlyWhenConfigured() {
        var context = new ApplicationContextRunner().withUserConfiguration(TestKeys.class, InjectedClients.class)
                .withInitializer(it -> it.getBeanFactory().registerSingleton("readSeconds", 1))
                .withPropertyValues("rest-client.read-timeout=1");
        context.withPropertyValues("infra.google.gemini.fallback-api-key= ")
                .run(it -> assertThat(it).hasNotFailed().hasSingleBean(Client.class));
        context.withPropertyValues("infra.google.gemini.fallback-api-key=second-key")
                .run(it -> assertThat(it.getBean(InjectedClients.class).clients()).containsExactly(
                        it.getBean("geminiClient", Client.class), it.getBean("geminiFallbackClient", Client.class)));
    }

    private String call() {
        return caller(paid, free).call("시험", MODELS, Duration.ofSeconds(10), this::send);
    }

    private static GeminiCaller caller(Client... clients) {
        return new GeminiCaller(List.of(clients));
    }

    private String send(Client client, String model, Duration timeout) {
        var options = HttpOptions.builder().timeout(Math.toIntExact(timeout.toMillis()))
                .retryOptions(HttpRetryOptions.builder().attempts(1).build()).build();
        return client.models.generateContent(model, "질문", GenerateContentConfig.builder().httpOptions(options).build()).text();
    }

    private Client client(String key) {
        return Client.builder().apiKey(key).vertexAI(false).httpOptions(HttpOptions.builder()
                .baseUrl("http://127.0.0.1:" + server.getAddress().getPort()).build()).build();
    }

    private void respond(HttpExchange request) throws IOException {
        try (request) {
            request.getRequestBody().readAllBytes();
            String model = request.getRequestURI().getPath().replaceAll(".*/models/|:generateContent", "");
            String call = request.getRequestHeaders().getFirst("x-goog-api-key") + "/" + model;
            calls.add(call);
            String invalidKey = invalidKeys.get(call);
            int status = invalidKey != null ? 400 : statuses.getOrDefault(call, 200);
            if (status == 0) {
                Thread.sleep(5_000);
            }
            byte[] body = (invalidKey != null
                    ? """
                    {"error":{"code":400,"message":"%s","status":"INVALID_ARGUMENT","details":[{
                      "@type":"type.googleapis.com/google.rpc.ErrorInfo","reason":"API_KEY_INVALID","domain":"googleapis.com"}]}}
                    """.formatted(invalidKey)
                    : status == 200
                    ? "{\"candidates\":[{\"content\":{\"role\":\"model\",\"parts\":[{\"text\":\"%s\"}]},\"finishReason\":\"STOP\"}]}".formatted(model)
                    : "{\"error\":{\"code\":%d,\"message\":\"provider detail\"}}".formatted(status)).getBytes(StandardCharsets.UTF_8);
            request.getResponseHeaders().set("Content-Type", "application/json");
            request.sendResponseHeaders(status, body.length);
            request.getResponseBody().write(body);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
