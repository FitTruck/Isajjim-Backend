package kr.co.isajjim.global.security.dto.attribute;

import kr.co.isajjim.global.security.constant.SocialProvider;

import java.util.Map;

public class KakaoOAuth2Attributes extends OAuth2Attributes {

    private final Map<String, Object> kakaoAttributes;

    public KakaoOAuth2Attributes(final Map<String, Object> attributes, final String userNameAttributeKey) {
        super(attributes, userNameAttributeKey);
        kakaoAttributes = objectMap(attributes.get("kakao_account"));
    }

    @Override
    public SocialProvider getProvider() {
        return SocialProvider.KAKAO;
    }

    @Override
    public String getEmail() {
        return text(kakaoAttributes.get("email"), null);
    }

    @Override
    public String getName() {
        return text(objectMap(kakaoAttributes.get("profile")).get("nickname"), "User");
    }
}
