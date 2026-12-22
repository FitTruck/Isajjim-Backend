package kr.co.isajjim.global.security.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import kr.co.isajjim.global.common.ResponseCode;
import kr.co.isajjim.global.exception.BaseException;
import kr.co.isajjim.global.security.token.JwtProvider;
import kr.co.isajjim.global.utils.ResponseUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;

import static kr.co.isajjim.global.common.Constants.BEARER;

@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtProvider jwtProvider;
    private final ObjectMapper mapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var headers = request.getHeaders(HttpHeaders.AUTHORIZATION);
        if (headers.hasMoreElements()) {
            String value = headers.nextElement();
            if (headers.hasMoreElements() || value.contains(",") || !value.startsWith(BEARER)) {
                ResponseUtil.responseError(response, mapper, ResponseCode.INVALID_HEADER);
                return;
            }
            try {
                var auth = jwtProvider.getAuthentication(value.substring(BEARER.length()));
                var context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(auth);
                SecurityContextHolder.setContext(context);
            } catch (BaseException e) {
                ResponseUtil.responseError(response, mapper, e.getResponseCode());
                return;
            } catch (DataAccessException | CannotCreateTransactionException unavailable) {
                // 저장소 장애를 로그인 만료로 응답하면 클라이언트가 토큰 재발급을 반복한다.
                ResponseUtil.responseError(response, mapper, ResponseCode.SERVICE_UNAVAILABLE);
                return;
            }
        }
        chain.doFilter(request, response);
    }
}
