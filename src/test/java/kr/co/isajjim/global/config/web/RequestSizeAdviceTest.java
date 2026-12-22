package kr.co.isajjim.global.config.web;

import kr.co.isajjim.global.common.ResponseCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
}
