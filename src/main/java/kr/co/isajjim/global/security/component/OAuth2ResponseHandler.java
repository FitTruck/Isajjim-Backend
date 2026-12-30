package kr.co.isajjim.global.security.component;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.security.properties.OAuth2RedirectProperties;
import kr.co.isajjim.global.utils.ResponseUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;
import java.util.Map;

import static kr.co.isajjim.global.common.Constants.CHARACTER_ENCODING;

@Component
@RequiredArgsConstructor
public class OAuth2ResponseHandler {

    private final JsonMapper mapper;
    private final OAuth2RedirectProperties redirects;

    public void sendRedirectOrJson(HttpServletRequest request, HttpServletResponse response,
                                   Map<String, String> params, int statusOnJson, Object jsonBody) throws IOException {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        String destination = (String) request.getAttribute(HttpCookieOAuth2AuthorizationRequestRepository.REDIRECT);
        if (destination == null) {
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(CHARACTER_ENCODING);
            response.setStatus(statusOnJson);
            mapper.writeValue(response.getOutputStream(), jsonBody);
            return;
        }
        if (!redirects.allows(destination)) {
            ResponseUtil.responseError(response, mapper, ResponseCode.INVALID_REDIRECT_URI);
            return;
        }

        URI uri = URI.create(destination);
        UriComponentsBuilder target = UriComponentsBuilder.fromUri(uri);
        if (uri.getPath().startsWith("/admin")) {
            // 관리자 페이지에는 리프레시 토큰을 전달하지 않는다. 프래그먼트는 서버 요청에 포함되지 않는다.
            target.fragment(params.containsKey("accessToken")
                    ? "accessToken=" + params.get("accessToken") : "error=oauth2_login_failed");
        } else if (OAuth2RedirectProperties.isApp(uri) || redirects.legacyWebQuery()) {
            params.forEach(target::queryParam);
        } else {
            target.fragment(params.containsKey("accessToken")
                    ? "accessToken=" + params.get("accessToken") + "&refreshToken=" + params.get("refreshToken")
                    : "error=oauth2_login_failed");
        }
        response.setStatus(HttpServletResponse.SC_FOUND);
        response.setHeader(HttpHeaders.LOCATION, target.build().encode().toUriString());
    }
}
