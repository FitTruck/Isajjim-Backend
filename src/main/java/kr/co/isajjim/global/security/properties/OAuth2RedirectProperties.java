package kr.co.isajjim.global.security.properties;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.util.List;
import java.util.Set;

@ConfigurationProperties(prefix = "oauth2")
public record OAuth2RedirectProperties(List<String> allowedRedirectUris, boolean legacyWebQuery) {

    private static final Set<String> APP_SCHEMES = Set.of("isajjim", "isajjim-partner");
    private static final Set<String> WEB_PATHS = Set.of("/oauth2/callback", "/admin", "/admin/", "/admin/index.html");

    public List<String> webOrigins() {
        return allowedRedirectUris.stream()
                .map(URI::create)
                .filter(this::isWeb)
                .filter(this::trustedTransport)
                .map(uri -> uri.getScheme() + "://" + uri.getRawAuthority())
                .distinct()
                .toList();
    }

    public boolean allows(String value) {
        if (value == null || value.length() > 1024) {
            return false;
        }
        try {
            URI uri = URI.create(value);
            if (uri.getHost() == null || uri.getRawUserInfo() != null
                    || uri.getRawQuery() != null || uri.getRawFragment() != null) {
                return false;
            }
            if (!isWeb(uri)) {
                return isApp(uri) && allowedRedirectUris.contains(value);
            }
            return trustedTransport(uri) && WEB_PATHS.contains(uri.getRawPath())
                    && allowedRedirectUris.stream().map(URI::create).anyMatch(allowed ->
                    uri.getScheme().equals(allowed.getScheme()) && uri.getRawAuthority().equals(allowed.getRawAuthority())
                            && (allowed.getRawPath().isEmpty() || "/".equals(allowed.getRawPath()) || allowed.equals(uri)));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private boolean trustedTransport(URI uri) {
        return uri.getHost() != null && uri.getRawUserInfo() == null
                && ("https".equals(uri.getScheme()) || Set.of("localhost", "127.0.0.1", "[::1]").contains(uri.getHost()));
    }

    public static boolean isApp(URI uri) {
        return uri.getScheme() != null && APP_SCHEMES.contains(uri.getScheme());
    }

    private boolean isWeb(URI uri) {
        return "https".equals(uri.getScheme()) || "http".equals(uri.getScheme());
    }
}
