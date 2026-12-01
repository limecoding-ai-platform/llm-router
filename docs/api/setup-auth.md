# 설치·로그인·ADMIN 생성

관련: [#21](https://github.com/limecoding-ai-platform/llm-router/issues/21), [ADR-0005](../adr/0005-initial-setup-access-and-public-release.md), [ADR-0008](../adr/0008-setup-api-and-problem-details.md), [ADR-0010](../adr/0010-console-session-authentication.md).

## 설치 절차
1. 서버와 PostgreSQL을 시작한다. 외부 공개 전 설치 담당자가 접근 가능한 환경에서 진행한다. 운영은 HTTPS와 prod 프로필을 사용한다.
2. 콘솔을 열면 MASTER가 없을 때 /setup으로 이동한다. MASTER 비밀번호와 확인 값을 입력한다. 설정 코드는 필요하지 않고 ADMIN도 자동 생성하지 않는다.
3. 완료하면 /master/login으로 이동한다. 자동 로그인은 하지 않는다. 비밀번호로 로그인한다.
4. MASTER로 바로 콘솔을 사용하거나 '관리자 생성' 메뉴에서 email/displayName/password로 ADMIN을 만든다. ADMIN은 /login에서 이메일로 로그인한다. 일반 화면에는 MASTER 로그인 링크가 없다. 설치 담당자는 /master/login 경로를 별도로 보관한다.
5. 계정 메뉴에서 로그아웃하고 보호된 화면/API 접근이 차단되는지 확인한다. 초기화 API가 다시 열리지 않는지 확인한 뒤 외부 공개한다.

세션은 30분 미사용 시 만료되며 서버 재시작 시 재로그인이 필요하다. 계정은 DB에 저장되므로 서버 재시작이나 ADMIN 부재로 초기화가 다시 열리지 않는다. 계정 복구·비밀번호 재설정·ADMIN 삭제는 이 이슈의 범위가 아니다.

prod 프로필은 기본적으로 `127.0.0.1`에 바인딩한다. 호스트에서 직접 실행할 때는 이 기본값을 유지하고 HTTPS 프록시를 앞에 둔다. 컨테이너에서는 컨테이너 내부 수신을 위해 `SERVER_ADDRESS=0.0.0.0`을 명시해야 한다. 호스트의 HTTPS 프록시를 사용할 경우 Compose 공개 포트는 `127.0.0.1:8080:8080`으로 제한한다. 같은 컨테이너 네트워크의 프록시를 사용한다면 백엔드 호스트 포트를 공개하지 않고 내부 네트워크로 연결한다. 저장소의 기본 Compose 파일은 이 운영 구성을 자동 적용하지 않는다.

기본 UI 연결은 같은 출처의 `/api` 프록시다. 별도 출처의 API 주소를 `VITE_API_BASE_URL`로 지정하면 서버의 `CONSOLE_ALLOWED_ORIGINS`에 정확한 UI 출처(예: `http://localhost:5173`)를 설정한다. 여러 출처는 쉼표로 구분하며 와일드카드는 사용하지 않는다. 인증 요청은 쿠키를 포함하고 서버는 지정한 출처에만 credentialed CORS를 허용한다. 기본 SameSite=Lax 쿠키 정책상 UI와 API는 같은 사이트여야 한다(동일 호스트의 다른 포트는 가능). 서로 다른 사이트에 배포하려면 같은 출처 프록시를 사용한다.

## API
모든 관리 응답은 no-store. JSON 오류는 [오류 목록](problems.md)을 따른다.

| 메서드/경로 | 입력 | 성공 | 접근 |
|---|---|---|---|
| GET /api/setup | 없음 | 200 {initialized:boolean} | 공개 |
| POST /api/setup | {password} | 204 빈 본문 | MASTER가 없을 때 |
| GET /api/auth/csrf | 없음 | 200 {headerName,token} | 공개, 세션 생성 |
| POST /api/auth/master/login | {password} | 200 계정 | CSRF |
| POST /api/auth/login | {email,password} | 200 계정 | CSRF, ACTIVE ADMIN |
| GET /api/auth/me | 없음 | 200 계정 | MASTER 또는 ADMIN 세션 |
| POST /api/auth/logout | 없음 | 204 빈 본문 | CSRF, 세션 폐기 |
| POST /api/admins | {email,displayName,password} | 201 계정 | MASTER 세션 + CSRF |

계정 응답: `{id,email,displayName,role}`. MASTER email은 null. 역할은 DB에서 정하며 요청에 role을 받지 않는다. MASTER 삭제·강등·추가 생성 API는 없다.

CSRF 토큰을 응답의 headerName(기본 X-CSRF-TOKEN)에 담고 쿠키를 함께 보낸다. 로그인·로그아웃 후 토큰이 교체되므로 다시 조회한다. UI는 변경 요청마다 토큰을 먼저 읽고, 비밀번호를 localStorage/sessionStorage에 저장하지 않는다. /api/setup은 세션 권한을 사용하지 않는 최초 설치 API로 CSRF 예외지만 중복·동시 생성 방지는 DB에서 적용된다.

개발 프록시는 /api/setup 및 /api/auth/...를 그대로 전달한다. 기존 LLM 접근 /api/v1/...만 /v1/...로 바꾼다. 운영 프록시도 같은 경계를 적용해야 한다. /v1은 콘솔 세션 대신 기존 Router API 키를 요구한다.

## 입력과 실패 처리
- 비밀번호: 8~20 ASCII 문자, 영문 대문자·소문자·숫자·특수문자 필수, 공백 금지. 비밀번호 자체는 trim하지 않는다.
- 이메일: 소문자화·주변 공백 제거, 최대 254자. 표시 이름: 공백 제거 후 1~100자.
- 초기화 POST 결과가 불확실하면 상태 조회를 한 번 한다. 미완료 시 사용자 수동 재시도, 조회 실패 시 조회 재시도 버튼만 제공한다. POST 자동 재시도는 없다.
- 로그인 실패는 공통 문구, IP별 분당 10회 제한. 이 제한은 단일 인스턴스 메모리에 있으며 프록시 IP 신뢰 설정에 주의한다.

## 추적
응답 traceparent와 오류 traceId로 로그를 연결한다. 유효한 입력 traceId는 유지하고 서버 spanId는 새로 생성된다. 입력 헤더가 없거나 무효면 새로운 trace를 만든다. 외부 제공업체에 tracestate/baggage를 전달하지 않는다. 수집 서버는 미구성이고 Actuator HTTP 엔드포인트는 비공개다.

## 검증 및 이슈 완료 기준 대응
- ConsoleAuthIntegrationTest: 실제 PostgreSQL로 초기화, 세션 ID 교체, CSRF, MASTER/ADMIN 로그인·로그아웃·현재 계정, ADMIN 생성·중복·입력·권한 검사, disabled/USER 인증 거부, 로그인 제한, 인증 실패 traceparent 및 외부 헤더 검증.
- InitialAccountServiceTest / AccountConcurrencyTest / AccountRepositoryTest: DB 단일 MASTER, 동시 생성·중복 방지, 영속 데이터와 해시 저장 검증.
- SetupControllerTest / SetupTracingTest: 정상·오류 응답, 헤더/본문 추적 ID, 유효/무효 전파, 요청 간 문맥 분리.
- StreamingTraceTest: Responses와 Chat Completions 가상 스레드 추적 전파.
- frontend `npm run check`: 로그인·콘솔 진입·설치 폼, API와 개발 프록시, 정적 타입·린트·프로덕션 빌드.
- 이슈 본문의 설정 코드 생성·보관·검증·재시작 유지·폐기 항목은 ADR-0003/0005로 대체되어 구현하지 않는다.
- 이 문서는 구현 계약과 검증 위치를 설명한다. GitHub 이슈 상태 변경·배포 완료를 의미하지 않는다.

실행: backend `./gradlew.bat test` (Docker 필요), frontend `npm run check`.
