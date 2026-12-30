package kr.co.isajjim.global.security.handler;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.component.OAuth2ResponseHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.util.Map;

import static kr.co.isajjim.global.common.Constants.CHARACTER_ENCODING;

@Component
@RequiredArgsConstructor
@Slf4j
public class OAuth2FailureHandler extends SimpleUrlAuthenticationFailureHandler {

    private static final String AUTHORIZATION_REQUEST_NOT_FOUND = "authorization_request_not_found";
    private static final Resource EXPIRED_GUIDE = new ClassPathResource("oauth2/login-expired.html");

    private final OAuth2ResponseHandler oAuth2ResponseHandler;

    @Override
    public void onAuthenticationFailure(HttpServletRequest request, HttpServletResponse response,
                                        AuthenticationException exception) throws IOException {
        log.warn("OAuth2 로그인 실패. error={}", exception.getClass().getSimpleName());
        if (isExpired(exception) && acceptsHtml(request)) {
            sendExpiredGuide(response);
            return;
        }
        oAuth2ResponseHandler.sendRedirectOrJson(
                request, response,
                Map.of("error", "oauth2_login_failed"),
                HttpServletResponse.SC_UNAUTHORIZED,
                ApiResponse.ofFail(ResponseCode.UNAUTHORIZED)
        );
    }

    // 로그인 요청 기록이 만료됐거나 이미 쓰였으면 돌아갈 주소도 알 수 없다.
    private boolean isExpired(AuthenticationException exception) {
        return exception instanceof OAuth2AuthenticationException failure
                && AUTHORIZATION_REQUEST_NOT_FOUND.equals(failure.getError().getErrorCode());
    }

    private boolean acceptsHtml(HttpServletRequest request) {
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        return accept != null && accept.contains(MediaType.TEXT_HTML_VALUE);
    }

    private void sendExpiredGuide(HttpServletResponse response) throws IOException {
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setContentType(MediaType.TEXT_HTML_VALUE);
        response.setCharacterEncoding(CHARACTER_ENCODING);
        try (InputStream page = EXPIRED_GUIDE.getInputStream()) {
            page.transferTo(response.getOutputStream());
        }
    }
}
