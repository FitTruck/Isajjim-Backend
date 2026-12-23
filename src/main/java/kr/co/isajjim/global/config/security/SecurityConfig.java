package kr.co.isajjim.global.config.security;

import jakarta.servlet.DispatcherType;
import kr.co.isajjim.global.security.component.CustomOAuth2AuthorizationRequestResolver;
import kr.co.isajjim.global.security.component.HttpCookieOAuth2AuthorizationRequestRepository;
import kr.co.isajjim.global.security.exception.CustomAccessDeniedHandler;
import kr.co.isajjim.global.security.exception.CustomAuthenticationEntryPoint;
import kr.co.isajjim.global.security.filter.JwtAuthenticationFilter;
import kr.co.isajjim.global.security.token.JwtProvider;
import kr.co.isajjim.global.security.handler.OAuth2FailureHandler;
import kr.co.isajjim.global.security.handler.OAuth2SuccessHandler;
import kr.co.isajjim.global.security.service.CustomOAuth2UserService;
import kr.co.isajjim.global.security.properties.OAuth2RedirectProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static kr.co.isajjim.global.common.Constants.WHITELIST;

@Configuration
@EnableWebSecurity
@RequiredArgsConstructor
@EnableMethodSecurity
public class SecurityConfig {

    private final CallbackAuthorization callbackAuthorization;
    private final OAuth2RedirectProperties redirects;
    private final JwtProvider jwtProvider;
    private final ObjectMapper mapper;
    private final CustomOAuth2UserService customOAuth2UserService;
    private final CustomAuthenticationEntryPoint customAuthenticationEntryPoint;
    private final CustomAccessDeniedHandler customAccessDeniedHandler;
    private final OAuth2SuccessHandler oAuth2SuccessHandler;
    private final OAuth2FailureHandler oauth2FailureHandler;
    private final CustomOAuth2AuthorizationRequestResolver customOAuth2AuthorizationRequestResolver;
    private final HttpCookieOAuth2AuthorizationRequestRepository httpCookieOAuth2AuthorizationRequestRepository;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .headers(headers -> headers.referrerPolicy(policy ->
                        policy.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER)))
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/health").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/v1/estimates/*/callback").access(callbackAuthorization)
                        .requestMatchers(HttpMethod.POST, "/api/v1/users/reissue", "/api/v1/auth/oauth/register").permitAll()
                        .requestMatchers(WHITELIST).permitAll()
                        .requestMatchers("/api/v1/auth/agree-terms", "/api/v1/auth/logout", "/api/v1/users/withdrawal")
                            .authenticated()
                        .requestMatchers("/api/v1/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/v1/partner/**").hasRole("PARTNER")
                        .requestMatchers("/api/v1/partner-credits/**").hasRole("PARTNER")
                        .anyRequest().hasAnyRole("USER", "PARTNER", "ADMIN"))
                .oauth2Login(configurer -> configurer
                        .authorizationEndpoint(endpoint -> endpoint
                                .authorizationRequestRepository(
                                        httpCookieOAuth2AuthorizationRequestRepository)
                                .authorizationRequestResolver(
                                        customOAuth2AuthorizationRequestResolver))
                        .userInfoEndpoint(config -> config
                                .userService(customOAuth2UserService))
                        .successHandler(oAuth2SuccessHandler)
                        .failureHandler(oauth2FailureHandler))
                .addFilterBefore(new JwtAuthenticationFilter(jwtProvider, mapper), UsernamePasswordAuthenticationFilter.class)
                .exceptionHandling(configurer -> configurer
                        .authenticationEntryPoint(customAuthenticationEntryPoint)
                        .accessDeniedHandler(customAccessDeniedHandler));

        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(redirects.webOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS"));
        configuration.setMaxAge(600L);
        configuration.setAllowedHeaders(List.of("Authorization", "Cache-Control", "Content-Type"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
