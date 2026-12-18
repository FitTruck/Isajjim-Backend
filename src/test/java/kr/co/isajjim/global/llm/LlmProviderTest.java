package kr.co.isajjim.global.llm;

import com.google.genai.Client;
import com.google.genai.types.HttpOptions;
import com.sun.net.httpserver.HttpServer;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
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
            var summaries = new LlmProvider(client, "test-model", 1);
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
}
