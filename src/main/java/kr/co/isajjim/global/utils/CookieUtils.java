package kr.co.isajjim.global.utils;

import tools.jackson.core.JacksonException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.jackson.SecurityJacksonModules;
import tools.jackson.databind.json.JsonMapper;
import org.springframework.stereotype.Component;

import java.util.Base64;
import java.util.Optional;

@Component
public class CookieUtils {

    private final JsonMapper objectMapper;

    public CookieUtils(JsonMapper objectMapper) {
        this.objectMapper = objectMapper.rebuild()
                .addModules(SecurityJacksonModules.getModules(getClass().getClassLoader()))
                .build();
    }

    public Optional<Cookie> getCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();

        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (cookie.getName().equals(name)) {
                    return Optional.of(cookie);
                }
            }
        }

        return Optional.empty();
    }

    public void addCookie(HttpServletResponse response, String name, String value, int maxAge) {
        ResponseCookie cookie = ResponseCookie.from(name, value)
                .path("/")
                .sameSite("None")
                .secure(true)
                .httpOnly(true)
                .maxAge(maxAge)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public void deleteCookie(HttpServletRequest request, HttpServletResponse response, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies != null) {
            for (Cookie cookie : cookies) {
                if (cookie.getName().equals(name)) {
                    ResponseCookie deleteCookie = ResponseCookie
                            .from(name, "")
                            .path("/")
                            .sameSite("None")
                            .secure(true)
                            .httpOnly(true)
                            .maxAge(0)
                            .build();
                    response.addHeader(HttpHeaders.SET_COOKIE, deleteCookie.toString());
                }
            }
        }
    }

    public String serialize(Object object) {
        try {
            return Base64.getUrlEncoder().withoutPadding()
                    .encodeToString(objectMapper.writeValueAsBytes(object));
        } catch (JacksonException e) {
            throw new IllegalArgumentException("쿠키 직렬화 실패", e);
        }
    }

    public <T> T deserialize(Cookie cookie, Class<T> cls) {
        try {
            byte[] decodedBytes = Base64.getUrlDecoder().decode(cookie.getValue());
            return objectMapper.readValue(decodedBytes, cls);
        } catch (JacksonException | IllegalArgumentException e) {
            throw new IllegalArgumentException("쿠키 역직렬화 실패", e);
        }
    }
}
