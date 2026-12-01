package com.limecoding.llmrouter.api;

import io.micrometer.tracing.Tracer;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.*;
import tools.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;

/** 공통 관리 API 오류. /v1의 OpenAI 오류 계약과는 분리한다. */
public final class ProblemResponses {
    private final Tracer tracer;
    public ProblemResponses(Tracer tracer) { this.tracer = tracer; }

    public ProblemDetail create(int status, String type, String detail) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatusCode.valueOf(status), detail);
        problem.setType(URI.create("https://github.com/limecoding-ai-platform/llm-router/blob/main/docs/api/problems.md#" + type));
        problem.setTitle(switch (status) {
            case 400 -> "잘못된 요청";
            case 401 -> "인증 필요";
            case 403 -> "접근 거부";
            case 409 -> "요청 충돌";
            case 422 -> "입력값 검증 실패";
            case 429 -> "요청 횟수 초과";
            default -> "서버 내부 오류";
        });
        return problem;
    }

    public ResponseEntity<ProblemDetail> response(ProblemDetail problem) {
        var span = tracer.currentSpan();
        if (span != null) problem.setProperty("traceId", span.context().traceId());
        return ResponseEntity.status(problem.getStatus()).contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .cacheControl(CacheControl.noStore()).body(problem);
    }

    public void write(HttpServletResponse response, ObjectMapper mapper, int status, String type, String detail) throws IOException {
        var entity = response(create(status, type, detail));
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        mapper.writeValue(response.getOutputStream(), entity.getBody());
    }
}
