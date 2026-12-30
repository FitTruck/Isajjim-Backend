package kr.co.isajjim.global.security.component;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.co.isajjim.global.security.properties.OAuth2RedirectProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;
import tools.jackson.databind.json.JsonMapper;

import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class HttpCookieOAuth2AuthorizationRequestRepository
        implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    static final String COOKIE = "__Host-isajjim-oauth";
    static final String REDIRECT = HttpCookieOAuth2AuthorizationRequestRepository.class.getName() + ".redirect";
    private static final Duration VALIDITY = Duration.ofMinutes(10);
    private static final String PREFIX = "auth:oauth:";

    private final StringRedisTemplate redis;
    private final JsonMapper mapper;
    private final OAuth2RedirectProperties redirects;

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        return read(request, false);
    }

    @Override
    public void saveAuthorizationRequest(OAuth2AuthorizationRequest authorization, HttpServletRequest request,
                                         HttpServletResponse response) {
        String previous = key(request);
        if (previous != null) {
            redis.delete(previous);
        }
        String redirect = request.getParameter("redirect_uri");
        if (authorization == null || (redirect != null && !redirects.allows(redirect))) {
            setCookie(response, "", Duration.ZERO);
            return;
        }

        // 브라우저에는 임의 조회 키만 전달한다. state와 로그인 후 목적지는 같은 서버 레코드에 묶는다.
        String id = UUID.randomUUID().toString();
        StoredRequest stored = new StoredRequest(authorization.getAuthorizationUri(), authorization.getClientId(),
                authorization.getRedirectUri(), authorization.getScopes(), authorization.getState(),
                authorization.getAdditionalParameters(), authorization.getAttributes(), redirect);
        redis.opsForValue().set(PREFIX + id, mapper.writeValueAsString(stored), VALIDITY);
        setCookie(response, id, VALIDITY);
    }

    @Override
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request,
                                                                 HttpServletResponse response) {
        setCookie(response, "", Duration.ZERO);
        return read(request, true);
    }

    private OAuth2AuthorizationRequest read(HttpServletRequest request, boolean consume) {
        String key = key(request);
        if (key == null) {
            return null;
        }
        String json = consume ? redis.opsForValue().getAndDelete(key) : redis.opsForValue().get(key);
        if (json == null) {
            return null;
        }
        StoredRequest stored = mapper.readValue(json, StoredRequest.class);
        if (stored.state() == null || !stored.state().equals(request.getParameter("state"))) {
            return null;
        }
        if (consume && stored.destination() != null) {
            request.setAttribute(REDIRECT, stored.destination());
        }
        return OAuth2AuthorizationRequest.authorizationCode()
                .authorizationUri(stored.authorizationUri()).clientId(stored.clientId())
                .redirectUri(stored.redirectUri()).scopes(stored.scopes()).state(stored.state())
                .additionalParameters(stored.parameters()).attributes(stored.attributes())
                .build();
    }

    private String key(HttpServletRequest request) {
        Cookie cookie = WebUtils.getCookie(request, COOKIE);
        if (cookie == null || cookie.getValue().length() != 36) {
            return null;
        }
        try {
            return PREFIX + UUID.fromString(cookie.getValue());
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    private void setCookie(HttpServletResponse response, String id, Duration ttl) {
        ResponseCookie cookie = ResponseCookie.from(COOKIE, id)
                .path("/").httpOnly(true).secure(true).sameSite("Lax").maxAge(ttl).build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private record StoredRequest(String authorizationUri, String clientId, String redirectUri, Set<String> scopes,
                                 String state, Map<String, Object> parameters, Map<String, Object> attributes,
                                 String destination) {}
}
