package kr.co.isajjim.global.config.web;

import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.infra.ai.application.dto.AIAnalysisResponse;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.RequestBodyAdviceAdapter;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Type;

@RestControllerAdvice
public class RequestSizeAdvice extends RequestBodyAdviceAdapter {

    static final int REQUEST_BYTES = 128 * 1024;
    static final int CALLBACK_BYTES = 2 * 1024 * 1024;

    @Override
    public boolean supports(MethodParameter parameter, Type targetType, Class<? extends HttpMessageConverter<?>> converter) {
        return true;
    }

    @Override
    public HttpInputMessage beforeBodyRead(HttpInputMessage message, MethodParameter parameter, Type targetType,
                                           Class<? extends HttpMessageConverter<?>> converter) throws IOException {
        int limit = targetType == AIAnalysisResponse.class ? CALLBACK_BYTES : REQUEST_BYTES;
        if (message.getHeaders().getContentLength() > limit) {
            throw new BaseException(ResponseCode.PAYLOAD_TOO_LARGE);
        }
        InputStream body = new LimitedBody(message.getBody(), limit);
        return new HttpInputMessage() {
            @Override public HttpHeaders getHeaders() { return message.getHeaders(); }
            @Override public InputStream getBody() { return body; }
        };
    }

    // Content-Length가 없는 요청도 역직렬화 도중에 중단한다.
    static final class LimitedBody extends InputStream {
        private final InputStream source;
        private int remaining;

        LimitedBody(InputStream source, int limit) {
            this.source = source;
            this.remaining = limit;
        }

        @Override
        public int read() throws IOException {
            int value = source.read();
            if (value != -1) count(1);
            return value;
        }

        @Override
        public int read(byte[] bytes, int offset, int length) throws IOException {
            int read = source.read(bytes, offset, Math.min(length, remaining + 1));
            if (read > 0) count(read);
            return read;
        }

        private void count(int bytes) {
            if (bytes > remaining) {
                throw new BaseException(ResponseCode.PAYLOAD_TOO_LARGE);
            }
            remaining -= bytes;
        }

        @Override
        public void close() throws IOException {
            source.close();
        }
    }
}
