package kr.co.isajjim.global.exception;

import kr.co.isajjim.global.common.ApiResponse;
import kr.co.isajjim.global.common.ResponseCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authorization.AuthorizationDeniedException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String APPLICATION_PACKAGE = "kr.co.isajjim.";
    private static final int MAX_CAUSE_DEPTH = 10;
    private static final int MAX_APPLICATION_FRAMES = 5;

    @ExceptionHandler(BaseException.class)
    public ResponseEntity<ApiResponse<Void>> handleBaseException(BaseException e) {
        ResponseCode responseCode = e.getResponseCode();
        return new ResponseEntity<>(ApiResponse.ofFail(responseCode), responseCode.getStatus());
    }

    @ExceptionHandler({DataAccessResourceFailureException.class, QueryTimeoutException.class,
            CannotCreateTransactionException.class})
    public ResponseEntity<ApiResponse<Void>> handleResourceUnavailable(RuntimeException e) {
        log.warn("저장소에 연결할 수 없습니다. type={}", e.getClass().getSimpleName());
        ResponseCode code = ResponseCode.SERVICE_UNAVAILABLE;
        return new ResponseEntity<>(ApiResponse.ofFail(code), code.getStatus());
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleDataIntegrityViolationException(DataIntegrityViolationException e) {
        log.warn("데이터 무결성 제약 위반. type={}", e.getMostSpecificCause().getClass().getSimpleName());
        ResponseCode responseCode = ResponseCode.DATA_INTEGRITY_VIOLATION;
        return new ResponseEntity<>(ApiResponse.ofFail(responseCode), responseCode.getStatus());
    }

    @ExceptionHandler(AuthorizationDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthorizationDeniedException(AuthorizationDeniedException e) {
        ResponseCode responseCode = ResponseCode.FORBIDDEN;
        return new ResponseEntity<>(ApiResponse.ofFail(responseCode), responseCode.getStatus());
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleException(Exception e) {
        // 예외 메시지에는 입력값과 자격 증명이 담길 수 있어 원인 예외 타입과 코드 위치만 기록한다.
        log.error("요청 처리 실패. {}", describe(e));
        ResponseCode responseCode = ResponseCode.INTERNAL_SERVER_ERROR;
        return new ResponseEntity<>(ApiResponse.ofFail(responseCode), responseCode.getStatus());
    }

    @Override
    protected ResponseEntity<Object> handleNoResourceFoundException(NoResourceFoundException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ResponseCode responseCode = ResponseCode.NOT_FOUND;
        return new ResponseEntity<>(ApiResponse.ofFail(responseCode), status);
    }

    @Override
    protected ResponseEntity<Object> handleHttpRequestMethodNotSupported(HttpRequestMethodNotSupportedException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ResponseCode responseCode = ResponseCode.METHOD_NOT_ALLOWED;
        return new ResponseEntity<>(ApiResponse.ofFail(responseCode), status);
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ResponseCode responseCode = ResponseCode.INVALID_METHOD_ARGUMENT;
        return new ResponseEntity<>(ApiResponse.ofFail(responseCode, e.getBindingResult().getFieldErrors()), status);
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException e, HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        ResponseCode responseCode = findResponseCode(e);
        return new ResponseEntity<>(ApiResponse.ofFail(responseCode), responseCode.getStatus());
    }

    // 본문을 읽는 도중 발생한 BaseException은 역직렬화 예외에 감싸여 오므로 원래 응답 코드를 찾는다.
    private static ResponseCode findResponseCode(HttpMessageNotReadableException e) {
        Throwable cause = e.getCause();
        for (int depth = 0; cause != null && depth < MAX_CAUSE_DEPTH; depth++) {
            if (cause instanceof BaseException baseException) {
                return baseException.getResponseCode();
            }
            cause = cause.getCause();
        }
        return ResponseCode.BAD_REQUEST;
    }

    static String describe(Throwable e) {
        List<String> causes = new ArrayList<>();
        Throwable root = e;
        for (Throwable cause = e; cause != null && causes.size() < MAX_CAUSE_DEPTH; cause = cause.getCause()) {
            causes.add(cause.getClass().getName());
            root = cause;
        }
        return "causes=" + causes + ", frames=" + applicationFrames(root);
    }

    private static List<StackTraceElement> applicationFrames(Throwable e) {
        StackTraceElement[] trace = e.getStackTrace();
        List<StackTraceElement> frames = Arrays.stream(trace)
                .filter(frame -> frame.getClassName().startsWith(APPLICATION_PACKAGE))
                .limit(MAX_APPLICATION_FRAMES)
                .toList();
        return frames.isEmpty() ? Arrays.stream(trace).limit(1).toList() : frames;
    }
}
