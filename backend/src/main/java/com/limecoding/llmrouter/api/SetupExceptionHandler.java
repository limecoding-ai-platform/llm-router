package com.limecoding.llmrouter.api;

import com.limecoding.llmrouter.account.AlreadyInitializedException;
import com.limecoding.llmrouter.account.PasswordValidationException;
import io.micrometer.tracing.Tracer;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;

@Slf4j
@RestControllerAdvice(assignableTypes = {SetupController.class, ConsoleAuthController.class, AdminController.class})
public class SetupExceptionHandler {

    private final Tracer tracer;

    public SetupExceptionHandler(Tracer tracer) {
        this.tracer = tracer;
    }

    @ExceptionHandler(PasswordValidationException.class)
    public ResponseEntity<ProblemDetail> handlePasswordValidation(
            PasswordValidationException exception
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.UNPROCESSABLE_CONTENT,
                exception.getMessage()
        );

        problem.setType(URI.create(
                "https://github.com/limecoding-ai-platform/llm-router"
                        + "/blob/main/docs/api/problems.md#validation-failed"
        ));

        problem.setTitle("입력값 검증 실패");

        var violations = exception.getViolations().stream()
                .map(violation -> new Violation(
                        "password",
                        violation.name(),
                        violation.getMessage()
                ))
                .toList();

        problem.setProperty("violations", violations);

        return toResponse(problem);
    }

    @ExceptionHandler(AlreadyInitializedException.class)
    public ResponseEntity<ProblemDetail> handleAlreadyInitialized(
            AlreadyInitializedException exception
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.CONFLICT,
                "이미 초기 설정이 완료되었습니다. 로그인해주세요."
        );

        problem.setType(URI.create(
                "https://github.com/limecoding-ai-platform/llm-router"
                        + "/blob/main/docs/api/problems.md#already-initialized"
        ));
        problem.setTitle("초기 설정 완료");

        return toResponse(problem);
    }

    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleUnreadableRequest(
            HttpMessageNotReadableException exception
    ) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.BAD_REQUEST,
                "요청 본문을 읽을 수 없습니다. JSON 형식을 확인해주세요."
        );

        problem.setType(URI.create(
                "https://github.com/limecoding-ai-platform/llm-router"
                        + "/blob/main/docs/api/problems.md#invalid-request"
        ));
        problem.setTitle("잘못된 요청");

        return toResponse(problem);
    }

    @ExceptionHandler(RuntimeException.class)
    public ResponseEntity<ProblemDetail> handleRuntimeException(
            RuntimeException exception
    ) {

        log.error("초기 설정 요청 처리 중 예기치 않은 오류가 발생했습니다.", exception);

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "요청 처리 중 오류가 발생했습니다."

        );

        problem.setType(URI.create(
                "https://github.com/limecoding-ai-platform/llm-router"
                        + "/blob/main/docs/api/problems.md#internal-error"
        ));
        problem.setTitle("서버 내부 오류");

        return toResponse(problem);
    }

    private ResponseEntity<ProblemDetail> toResponse(ProblemDetail problem) {
        return new ProblemResponses(tracer).response(problem);
    }

    @ExceptionHandler(ManagementException.class)
    public ResponseEntity<ProblemDetail> handleManagement(ManagementException exception) {
        var problems = new ProblemResponses(tracer);
        return problems.response(problems.create(exception.status(), exception.type(), exception.getMessage()));
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAccessDenied() {
        var problems = new ProblemResponses(tracer);
        return problems.response(problems.create(403, "access-denied", "접근 권한이 없습니다."));
    }

    public record Violation(
            String field,
            String code,
            String message
    ) {
    }
}
