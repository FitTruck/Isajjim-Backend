package kr.co.isajjim.global.security.auth;

import kr.co.isajjim.domains.user.domain.constant.Role;
import kr.co.isajjim.domains.user.domain.constant.UserStatus;
import kr.co.isajjim.global.security.dto.attribute.OAuth2Attributes;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.oauth2.core.user.OAuth2User;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static kr.co.isajjim.global.common.Constants.DELIMITER;

public record CustomUserDetails(
        Long userId,
        Role role,
        Collection<? extends GrantedAuthority> authorities,
        OAuth2Attributes oAuth2Attributes,
        String sessionId,
        Instant expiresAt
) implements UserDetails, OAuth2User {

    public CustomUserDetails(Long userId, Role role, Collection<? extends GrantedAuthority> authorities) {
        this(userId, role, authorities, null, null, null);
    }

    public static CustomUserDetails from(Long id, Role role, UserStatus status, OAuth2Attributes attributes) {
        String authority = status == UserStatus.ACTIVE ? role.getKey() : "PENDING_SIGNUP";
        return new CustomUserDetails(id, role, List.of(new SimpleGrantedAuthority(authority)), attributes, null, null);
    }

    public boolean hasActiveRole() {
        return authorities.stream().anyMatch(authority -> role.getKey().equals(authority.getAuthority()));
    }

    public CustomUserDetails withSession(String id, Instant expiration) {
        return new CustomUserDetails(userId, role, authorities, null, id, expiration);
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return null;
    }

    @Override
    public String getUsername() {
        return String.valueOf(userId);
    }

    @Override
    public String getName() {
        return oAuth2Attributes == null ? getUsername()
                : oAuth2Attributes.getProvider() + DELIMITER + oAuth2Attributes.getProviderId();
    }

    @Override
    public Map<String, Object> getAttributes() {
        return oAuth2Attributes == null ? Map.of() : oAuth2Attributes.getAttributes();
    }

    public Long getUserId() {
        return userId;
    }
}
