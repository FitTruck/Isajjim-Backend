package kr.co.isajjim.global.security.service;

import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.domains.user.domain.service.UserService;
import kr.co.isajjim.domains.user.persistence.entity.UserEntity;
import kr.co.isajjim.global.security.auth.CustomUserDetails;
import kr.co.isajjim.global.security.dto.attribute.OAuth2Attributes;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.security.oauth2.client.http.OAuth2ErrorResponseErrorHandler;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

@Service
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private final UserService users;

    public CustomOAuth2UserService(UserService users, ClientHttpRequestFactory factory) {
        this.users = users;
        RestTemplate client = new RestTemplate(factory);
        client.setErrorHandler(new OAuth2ErrorResponseErrorHandler());
        setRestOperations(client);
    }

    @Override
    public OAuth2User loadUser(OAuth2UserRequest request) throws OAuth2AuthenticationException {
        var registration = request.getClientRegistration();
        var attributes = OAuth2Attributes.of(registration.getRegistrationId(), super.loadUser(request).getAttributes(),
                registration.getProviderDetails().getUserInfoEndpoint().getUserNameAttributeName());
        String socialId = attributes.getProviderId();
        if (!StringUtils.hasText(socialId) || "null".equals(socialId)) {
            throw new OAuth2AuthenticationException("invalid_user_info");
        }
        UserEntity user = users.getOrSaveUser(attributes.getName(), attributes.getProvider(), socialId,
                attributes.getEmail(), UserStatus.PENDING);
        return CustomUserDetails.from(user.getId(), user.getRole(), user.getStatus(), attributes);
    }
}
