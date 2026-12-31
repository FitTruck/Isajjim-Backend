package kr.co.isajjim.global.security.token;


public record Token(
        String accessToken,
        String refreshToken
) {
}
