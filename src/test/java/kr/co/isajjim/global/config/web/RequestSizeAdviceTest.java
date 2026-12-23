package kr.co.isajjim.global.config.web;

import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class RequestSizeAdviceTest {

    @DisplayName("요청 본문이 제한 크기와 같으면 끝까지 읽을 수 있다.")
    @Test
    void allowsExactSizeAndEof() throws IOException {
        var body = new RequestSizeAdvice.LimitedBody(new ByteArrayInputStream(new byte[8]), 8);
        assertThat(body.readAllBytes()).hasSize(8);
        assertThat(body.read()).isEqualTo(-1);
    }

    @DisplayName("길이를 모르는 요청 본문이 제한 크기를 넘으면 읽는 도중 413으로 거부한다.")
    @Test
    void rejectsOversizedChunkedStreamAfterSingleByteAndBulkReads() throws IOException {
        var source = new ByteArrayInputStream(new byte[8192]);
        var body = new RequestSizeAdvice.LimitedBody(source, 16);
        assertThat(body.read()).isZero();
        assertThatThrownBy(body::readAllBytes)
                .extracting("responseCode").isEqualTo(ResponseCode.PAYLOAD_TOO_LARGE);
        assertThat(source.available()).isEqualTo(8192 - 17);
    }

    @DisplayName("길이를 모르는 JSON 요청이 제한 크기를 넘으면 역직렬화 위치와 관계없이 413으로 응답한다.")
    @Test
    void respondsPayloadTooLargeForOversizedJsonWithoutContentLength() throws Exception {
        String longText = "{\"text\":\"" + "a".repeat(RequestSizeAdvice.REQUEST_BYTES) + "\"}";
        String longList = "{\"items\":[" + "\"a\",".repeat(RequestSizeAdvice.REQUEST_BYTES / 4) + "\"a\"]}";

        for (String json : List.of(longText, longList)) {
            postWithoutContentLength(json)
                    .andExpect(status().is(413))
                    .andExpect(jsonPath("$.code").value(ResponseCode.PAYLOAD_TOO_LARGE.getCode()));
        }
    }

    @DisplayName("길이를 모르는 요청도 제한 크기 이내면 처리하고, 깨진 JSON은 400으로 응답한다.")
    @Test
    void keepsOtherResponsesForRequestsWithoutContentLength() throws Exception {
        postWithoutContentLength("{\"text\":\"a\"}").andExpect(status().isOk());
        postWithoutContentLength("{\"text\":")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(ResponseCode.BAD_REQUEST.getCode()));
    }

    private static ResultActions postWithoutContentLength(String json) throws Exception {
        MockMvc mvc = MockMvcBuilders.standaloneSetup(new BodyController())
                .setControllerAdvice(new RequestSizeAdvice(), new GlobalExceptionHandler())
                .build();
        return mvc.perform(context -> {
            var request = new MockHttpServletRequest(context, "POST", "/body") {
                @Override
                public int getContentLength() {
                    return -1;
                }

                @Override
                public long getContentLengthLong() {
                    return -1;
                }
            };
            request.setContentType(MediaType.APPLICATION_JSON_VALUE);
            request.setContent(json.getBytes(StandardCharsets.UTF_8));
            return request;
        });
    }

    @RestController
    static class BodyController {
        @PostMapping("/body")
        void receive(@RequestBody Body body) {
        }
    }

    record Body(String text, List<String> items) {
    }
}
