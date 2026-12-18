package kr.co.isajjim.global.utils;

import java.net.URI;
import java.util.Set;

public final class SecureEndpoint {
    private static final Set<String> LOOPBACK = Set.of("localhost", "127.0.0.1", "[::1]");

    private SecureEndpoint() {}

    public static String requireHttps(String value) {
        URI uri = URI.create(value);
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null
                || !("https".equalsIgnoreCase(uri.getScheme())
                || ("http".equalsIgnoreCase(uri.getScheme()) && LOOPBACK.contains(uri.getHost())))) {
            throw new IllegalArgumentException("자격 증명을 전송할 서버는 HTTPS 또는 로컬 개발 주소여야 합니다.");
        }
        return value;
    }
}
