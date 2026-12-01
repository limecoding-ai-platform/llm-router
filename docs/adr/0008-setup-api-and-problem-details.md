# ADR-0008: 초기화 API와 관리 API 오류 계약

- 상태: 승인
- 영역: 공통
- 작성일: 2026-12-01
- 결정일: 2026-11-26
- 관련 이슈·PR: [#21](https://github.com/limecoding-ai-platform/llm-router/issues/21)
- 승인 근거: 2026-11-26까지의 작업 대화에서 사용자가 /api/setup 경로, 비밀번호 정책, 오류 구분과 ProblemDetails를 선택하고 직접 구현·확인했다. 공개 대화 링크는 없다.
- 대체하는 ADR: 없음. ADR-0003·0005의 미결 API 계약을 구체화한다.
- 이 ADR을 대체한 ADR: 없음

## 배경과 문제
코드 없는 최초 MASTER 초기화의 HTTP 계약과 프런트엔드 처리 방식이 필요하다. ADR-0005의 /setup/status 및 프록시 경로는 프런트엔드 선행 구현을 위한 가정이었다.

## 검토한 대안과 논의
- /api/setup/status 대신 간결한 GET /api/setup을 선택했다. 백엔드도 /api를 유지한다.
- 오류를 모두 400으로 처리하는 대신 읽을 수 없는 요청 400, 정책 위반 422, 이미 초기화됨 409로 구분했다.
- 비밀번호 특수문자 일부만 허용하려던 초기안에서 사용자가 ASCII punctuation 전체로 확장했다.
- 초기화 후 자동 로그인 대신 로그인 화면에서 인증한다. 불확실한 POST 결과는 상태 조회로 확인한다.

## 결정
- GET /api/setup: 200, {"initialized":boolean}. POST /api/setup: {"password":string}, 성공 204, 빈 본문. 모든 응답은 no-store.
- MASTER 존재 여부가 완료 기준이며 DB 고유 제약으로 동시 초기화를 보호한다. ADMIN은 자동 생성하지 않는다. 설정 코드는 ADR-0003에 따라 제외한다.
- 비밀번호는 8~20자, ASCII 대문자·소문자·숫자·특수문자를 각각 포함하며 공백과 비ASCII 문자는 금지한다. trim하지 않는다. 모든 위반을 함께 안내하고 null/빈 값에는 필수 오류만 반환한다.
- 관리 API 오류는 RFC 9457 Problem Details(application/problem+json)이며 type/title/status/detail, 현재 문맥이 있으면 traceId, 검증 오류에는 violations(field/code/message)를 사용한다. type은 docs/api/problems.md의 고정 URL이다.
- 서비스 검증이 정책의 권위이며 컨트롤러 외부 호출에도 적용한다. /v1 OpenAI 오류·SSE 계약은 유지한다.
- POST 응답이 불확실하면 GET 상태 조회를 한 번 수행한다. 완료 시 중립적 안내 후 MASTER 로그인으로 이동한다. 미완료 시 수동 재시도, 조회 실패 시 상태 조회 재시도만 제공하며 POST를 자동 재전송하지 않는다.

## 결과와 영향
프런트엔드의 이전 /api/setup/status 호출과 일괄 /api 제거 프록시를 수정한다. 운영자는 공개 전 초기화와 로그인을 확인한다. 상세 계약은 [API 문서](../api/setup-auth.md)와 [오류 목록](../api/problems.md)에 기록한다.

## 미결 사항과 가정
### 미결 사항
계정 복구와 비밀번호 재설정은 #21의 후속 범위다.
### 가정
유효한 비밀번호는 ASCII이므로 Java 문자열 길이와 사용자에게 안내한 길이가 일치한다. 정상 경로에서 MASTER는 삭제·강등되지 않는다.
