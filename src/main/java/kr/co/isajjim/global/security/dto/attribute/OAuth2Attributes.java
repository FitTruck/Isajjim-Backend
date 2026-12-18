package kr.co.isajjim.global.security.dto.attribute;

import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.security.constant.SocialProvider;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.HashMap;
import java.util.Map;

@Getter
@RequiredArgsConstructor
public abstract class OAuth2Attributes {

    private final Map<String, Object> attributes;

    private final String userNameAttributeKey;

    public abstract SocialProvider getProvider();

    public abstract String getName();

    public abstract String getEmail();

    public String getProviderId() {
        Object id = attributes.get(userNameAttributeKey);
        return id instanceof String || id instanceof Number ? id.toString() : null;
    }

    protected static Map<String, Object> objectMap(Object value) {
        if (!(value instanceof Map<?, ?> map)) {
            return Map.of();
        }
        Map<String, Object> result = new HashMap<>();
        map.forEach((key, item) -> {
            if (key instanceof String name) {
                result.put(name, item);
            }
        });
        return result;
    }

    protected static String text(Object value, String fallback) {
        return value instanceof String string && !string.isBlank() ? string : fallback;
    }

    public static OAuth2Attributes of(final String registrationId, final Map<String, Object> attributes,
            final String userNameAttributeKey) {
        if (SocialProvider.GOOGLE.getRegistrationId().equals(registrationId)) {
            return new GoogleOAuth2Attributes(attributes, userNameAttributeKey);
        }

        if (SocialProvider.KAKAO.getRegistrationId().equals(registrationId)) {
            return new KakaoOAuth2Attributes(attributes, "id");
        }

        if (SocialProvider.NAVER.getRegistrationId().equals(registrationId)) {
            return new NaverOAuth2Attributes(attributes, "id");
        }

        throw new BaseException(ResponseCode.NOT_SUPPORTED_SOCIAL_PROVIDER);
    }
}
