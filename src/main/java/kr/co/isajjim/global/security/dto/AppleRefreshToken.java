package kr.co.isajjim.global.security.dto;

/** 연결을 끊을 때는 토큰을 받은 앱의 번들 ID가 함께 필요해 "번들ID:토큰"으로 저장한다. */
public record AppleRefreshToken(String clientId, String token) {

    private static final String SEPARATOR = ":";

    public static AppleRefreshToken parse(String saved) {
        String[] parts = saved.split(SEPARATOR, 2);
        if (parts.length != 2) {
            throw new IllegalArgumentException("저장된 Apple 토큰 형식이 올바르지 않습니다.");
        }
        return new AppleRefreshToken(parts[0], parts[1]);
    }

    public String serialize() {
        return clientId + SEPARATOR + token;
    }
}
