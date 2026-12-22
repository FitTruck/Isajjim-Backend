package kr.co.isajjim.global.security.dto.attribute;

import kr.co.isajjim.global.security.constant.SocialProvider;

import java.util.Map;

public class GoogleOAuth2Attributes extends OAuth2Attributes {

    public GoogleOAuth2Attributes(final Map<String, Object> attributes, final String userNameAttributeKey) {
        super(attributes, userNameAttributeKey);
    }

    @Override
    public SocialProvider getProvider() {
        return SocialProvider.GOOGLE;
    }

    @Override
    public String getEmail() {
        return text(getAttributes().get("email"), null);
    }

    @Override
    public String getName() {
        return text(getAttributes().get("name"), "User");
    }
}
