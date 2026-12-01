package com.limecoding.llmrouter.api;

import com.limecoding.llmrouter.account.AlreadyInitializedException;
import com.limecoding.llmrouter.account.InitialAccountCommand;
import com.limecoding.llmrouter.account.InitialAccountService;
import com.limecoding.llmrouter.account.PasswordValidationException;
import io.micrometer.tracing.Tracer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Arrays;
import java.util.List;

import static com.limecoding.llmrouter.account.PasswordViolation.DIGIT_REQUIRED;
import static com.limecoding.llmrouter.account.PasswordViolation.UPPERCASE_REQUIRED;
import static org.hamcrest.Matchers.*;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.*;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@DisplayName("SetupController")
class SetupControllerTest {

    private static final String SETUP_URL = "/api/setup";
    private static final String PROBLEM_TYPE_BASE =
            "https://github.com/limecoding-ai-platform/llm-router/blob/main/docs/api/problems.md";
    private static final String VALID_PASSWORD = "Abcdef1!";

    private InitialAccountService service;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        service = mock(InitialAccountService.class);
        mockMvc = MockMvcBuilders
                .standaloneSetup(new SetupController(service))
                .setControllerAdvice(new SetupExceptionHandler(mock(Tracer.class)))
                .build();
    }

    @Nested
    @DisplayName("GET /api/setup")
    class GetStatus {

        @DisplayName("초기화 전후 상태를 200과 JSON으로 반환한다")
        @ParameterizedTest(name = "initialized = {0}")
        @ValueSource(booleans = {false, true})
        void returns_200_with_initialization_status(boolean initialized) throws Exception {
            // Given
            given(service.isInitialized()).willReturn(initialized);

            // When & Then
            getSetup()
                    .andExpect(status().isOk())
                    .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                    .andExpect(noStore())
                    .andExpect(jsonPath("$.initialized").value(initialized));

            then(service).should().isInitialized();
            then(service).shouldHaveNoMoreInteractions();
        }

        @DisplayName("초기화 상태 조회 중 발생한 내부 오류도 500으로 반환한다")
        @Test
        void returns_500_when_status_lookup_fails() throws Exception {
            // Given
            given(service.isInitialized()).willThrow(new RuntimeException("내부 조회 오류"));

            // When & Then
            getSetup()
                    .andExpect(internalError())
                    .andExpect(doesNotExpose("내부 조회 오류"));

            then(service).should().isInitialized();
            then(service).shouldHaveNoMoreInteractions();
        }
    }

    @Nested
    @DisplayName("POST /api/setup")
    class Initialize {

        @DisplayName("초기화에 성공하면 비밀번호를 서비스에 전달하고 빈 204 응답을 반환한다")
        @Test
        void returns_204_with_empty_body_when_initialization_succeeds() throws Exception {
            // When & Then
            postSetupWithPassword(VALID_PASSWORD)
                    .andExpect(status().isNoContent())
                    .andExpect(noStore())
                    .andExpect(content().string(""));

            then(service).should().initialize(new InitialAccountCommand(VALID_PASSWORD));
            then(service).shouldHaveNoMoreInteractions();
        }

        @DisplayName("읽을 수 없는 요청은 400을 반환하고 서비스를 호출하지 않는다")
        @ParameterizedTest(name = "[{index}] body = \"{0}\"")
        @ValueSource(strings = {"", "{\"password\":", "null", "{\"password\":{}}"})
        void returns_400_without_calling_service_when_body_is_unreadable(String body) throws Exception {
            // When & Then
            postSetup(body)
                    .andExpect(problem(400, "invalid-request",
                            "잘못된 요청",
                            "요청 본문을 읽을 수 없습니다. JSON 형식을 확인해주세요."))
                    .andExpect(noViolations());

            then(service).shouldHaveNoInteractions();
        }

        @DisplayName("이미 초기화된 경우 원인 예외 유무와 무관하게 409를 반환한다")
        @ParameterizedTest(name = "hasCause = {0}")
        @ValueSource(booleans = {false, true})
        void returns_409_when_already_initialized(boolean hasCause) throws Exception {
            // Given
            var exception = hasCause
                    ? new AlreadyInitializedException(new RuntimeException("내부 DB 충돌 정보"))
                    : new AlreadyInitializedException();
            willThrow(exception).given(service).initialize(any(InitialAccountCommand.class));

            // When & Then
            postSetupWithPassword(VALID_PASSWORD)
                    .andExpect(problem(409, "already-initialized",
                            "초기 설정 완료",
                            "이미 초기 설정이 완료되었습니다. 로그인해주세요."))
                    .andExpect(noViolations())
                    .andExpect(doesNotExpose("내부 DB 충돌 정보"));

            then(service).should().initialize(new InitialAccountCommand(VALID_PASSWORD));
            then(service).shouldHaveNoMoreInteractions();
        }

        @DisplayName("비밀번호 검증에 실패하면 422와 위반 목록을 반환한다")
        @Test
        void returns_422_with_violations_when_password_validation_fails() throws Exception {
            // Given
            willThrow(new PasswordValidationException(List.of(UPPERCASE_REQUIRED, DIGIT_REQUIRED)))
                    .given(service).initialize(any(InitialAccountCommand.class));

            // When & Then
            postSetupWithPassword("abcdefg!")
                    .andExpect(problem(422, "validation-failed",
                            "입력값 검증 실패",
                            "비밀번호가 요구 조건을 충족하지 않습니다."))
                    .andExpect(jsonPath("$.violations[*].field").value(everyItem(is("password"))))
                    .andExpect(jsonPath("$.violations[*].code").value(contains(
                            "UPPERCASE_REQUIRED",
                            "DIGIT_REQUIRED")))
                    .andExpect(jsonPath("$.violations[*].message").value(contains(
                            "영문 대문자를 하나 이상 포함해주세요.",
                            "숫자를 하나 이상 포함해주세요.")));

            then(service).should().initialize(new InitialAccountCommand("abcdefg!"));
            then(service).shouldHaveNoMoreInteractions();
        }

        @DisplayName("초기화 중 예기치 않은 예외가 발생하면 500을 반환한다")
        @Test
        void returns_500_when_unexpected_exception_occurs_during_initialization() throws Exception {
            // Given
            willThrow(new RuntimeException("테스트용 내부 오류"))
                    .given(service).initialize(any(InitialAccountCommand.class));

            // When & Then
            postSetupWithPassword(VALID_PASSWORD)
                    .andExpect(internalError())
                    .andExpect(doesNotExpose("테스트용 내부 오류", VALID_PASSWORD));

            then(service).should().initialize(new InitialAccountCommand(VALID_PASSWORD));
            then(service).shouldHaveNoMoreInteractions();
        }
    }

    // ── 요청 헬퍼 ────────────────────────────────────────────

    private ResultActions getSetup() throws Exception {
        return mockMvc.perform(get(SETUP_URL));
    }

    private ResultActions postSetup(String body) throws Exception {
        return mockMvc.perform(post(SETUP_URL)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    /**
     * 비밀번호에 " 나 \ 가 들어가면 JSON이 깨지므로, 그런 입력이 필요해지면 ObjectMapper로 바꿀 것.
     */
    private ResultActions postSetupWithPassword(String password) throws Exception {
        return postSetup("""
                {"password":"%s"}
                """.formatted(password));
    }

    // ── 응답 검증 헬퍼 ────────────────────────────────────────

    /**
     * 여러 ResultMatcher를 하나로 묶는다. 앞에서부터 차례로 검사하고 첫 실패에서 멈춘다.
     */
    private static ResultMatcher allOf(ResultMatcher... matchers) {
        return result -> {
            for (ResultMatcher matcher : matchers) {
                matcher.match(result);
            }
        };
    }

    private static ResultMatcher noStore() {
        return header().string(HttpHeaders.CACHE_CONTROL, "no-store");
    }

    private static ResultMatcher problem(int status, String typeAnchor, String title, String detail) {
        return allOf(
                status().is(status),
                content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON),
                noStore(),
                jsonPath("$.status").value(status),
                jsonPath("$.type").value(PROBLEM_TYPE_BASE + "#" + typeAnchor),
                jsonPath("$.title").value(title),
                jsonPath("$.detail").value(detail),
                // 이 테스트의 Tracer에는 활성 span이 없다. 가짜 ID를 생성하지 않는다.
                jsonPath("$.traceId").doesNotExist()
        );
    }

    private static ResultMatcher internalError() {
        return allOf(
                problem(500, "internal-error", "서버 내부 오류", "요청 처리 중 오류가 발생했습니다."),
                noViolations()
        );
    }

    private static ResultMatcher noViolations() {
        return jsonPath("$.violations").doesNotExist();
    }

    private static ResultMatcher doesNotExpose(String... secrets) {
        return allOf(Arrays.stream(secrets)
                .map(secret -> content().string(not(containsString(secret))))
                .toArray(ResultMatcher[]::new));
    }
}
