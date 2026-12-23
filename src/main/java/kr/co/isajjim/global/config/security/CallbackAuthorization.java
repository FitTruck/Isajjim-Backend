package kr.co.isajjim.global.config.security;

import kr.co.isajjim.infra.ai.domain.constant.AiMode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.function.Supplier;

@Component
public class CallbackAuthorization implements AuthorizationManager<RequestAuthorizationContext> {

    public static final String HEADER = "X-Internal-Token";
    private final byte[] expected;

    public CallbackAuthorization(@Value("${auth.internal-token:}") String token,
                                 @Value("${infra.ai.mode}") AiMode mode) {
        boolean enabled = mode == AiMode.SERVER;
        if (enabled && !token.matches("[A-Za-z0-9_+/=-]{32,256}")) {
            throw new IllegalArgumentException("AI_MODE=server이면 32~256자리 임의의 AUTH_TOKEN 설정이 필요합니다.");
        }
        this.expected = enabled ? token.getBytes(StandardCharsets.UTF_8) : new byte[0];
    }

    @Override
    public AuthorizationDecision authorize(Supplier<? extends Authentication> authentication,
                                           RequestAuthorizationContext context) {
        var values = context.getRequest().getHeaders(HEADER);
        String supplied = values.hasMoreElements() ? values.nextElement() : null;
        return new AuthorizationDecision(expected.length > 0 && supplied != null && !values.hasMoreElements()
                && MessageDigest.isEqual(expected, supplied.getBytes(StandardCharsets.UTF_8)));
    }
}
