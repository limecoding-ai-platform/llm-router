# 관리 API Problem Details

`Content-Type: application/problem+json`, `Cache-Control: no-store`.
기본 필드는 type/title/status/detail. 활성 추적 문맥이 있으면 traceId를 추가하며 응답 traceparent의 trace-id와 일치한다. 비밀번호 정책 오류는 violations 배열(field/code/message)을 포함한다. 비밀번호·해시·내부 예외 원문은 응답에 넣지 않는다. /v1은 기존 OpenAI 오류 형식을 유지한다.

## invalid-request
400. JSON을 읽을 수 없거나 허용하지 않는 필드/타입이다. 요청 본문을 고쳐야 한다.
## validation-failed
422. 입력 정책 위반. 비밀번호 오류 코드는 PASSWORD_REQUIRED, LENGTH_OUT_OF_RANGE, LOWERCASE_REQUIRED, UPPERCASE_REQUIRED, DIGIT_REQUIRED, SPECIAL_CHARACTER_REQUIRED, INVALID_CHARACTER. 위반 사항을 한 번에 안내한다.
## already-initialized
409. MASTER가 이미 존재한다. 초기화를 재시도하지 말고 로그인한다.
## email-already-exists
409. 정규화한 이메일이 이미 존재한다. 다른 이메일을 사용한다.
## authentication-required
401. 관리 API에 유효한 세션이 없다. 다시 로그인한다.
## invalid-credentials
401. 계정이 없거나 비밀번호·역할·계정 상태가 인증 조건을 만족하지 않는다. 사유를 세분화해 계정 존재 여부를 노출하지 않는다.
## access-denied
403. 인증된 계정에 해당 기능 권한이 없다.
## csrf-invalid
403. CSRF 토큰이 없거나 유효하지 않다. GET /api/auth/csrf로 토큰을 갱신하고 사용자가 작업을 다시 요청한다. 변경 요청을 자동 재전송하지 않는다.
## too-many-requests
429. 로그인 요청 제한에 도달했다. 잠시 후 다시 시도한다.
## internal-error
500. 예상하지 못한 서버 오류. 응답 traceId로 운영 로그를 확인한다. 초기화 결과가 불확실하면 GET /api/setup을 확인한다.
