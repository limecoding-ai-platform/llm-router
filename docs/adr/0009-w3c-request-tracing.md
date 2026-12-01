# ADR-0009: W3C 요청 추적과 응답 상관관계

- 상태: 승인
- 영역: 백엔드
- 작성일: 2026-12-01
- 결정일: 2026-11-26
- 관련 이슈·PR: [#21](https://github.com/limecoding-ai-platform/llm-router/issues/21)
- 승인 근거: 작업 대화에서 사용자가 Micrometer/OpenTelemetry와 traceparent 도입, 응답의 일관성, 프런트엔드·수집 서버 연기를 선택하고 2026-11-26 헤더와 로그를 확인했다. 공개 대화 링크는 없다.
- 대체하는 ADR: 없음
- 이 ADR을 대체한 ADR: 없음

## 배경과 문제
관리 API 오류를 해당 요청의 서버 로그와 연결하고 외부 제공업체 호출과 비동기 스트리밍에서도 추적을 유지해야 한다.

## 검토한 대안과 논의
독자 요청 UUID 대신 W3C trace-context를 사용하기로 했다. 직접 ID 생성·문자열 조합 대신 Micrometer Tracing과 OpenTelemetry SDK의 문맥·전파 기능을 선택했다. 현재는 로그 상관관계만 제공하고 collector/exporter/UI는 추후 추가한다.

## 결정
- 유효한 traceparent는 traceId를 이어받고 서버 span을 새로 생성한다. 누락·무효 헤더는 요청을 거부하지 않고 새 trace를 만든다.
- 정상·오류·204 응답에 현재 서버 문맥의 traceparent를 반환한다. 이는 W3C가 의무화한 응답 헤더가 아닌 애플리케이션 정책이다. 입력 헤더를 그대로 반사하지 않는다.
- 관리 오류 본문 traceId는 응답 헤더와 일치한다. /v1 본문은 변경하지 않는다. 로그는 traceId/spanId를 포함한다.
- 추적 시작 → 응답 헤더 설정 → API 키 인증 순서로 필터를 실행하여 인증 실패도 연결한다.
- OTel과 Micrometer 관측 문맥, MDC는 가상 스레드와 콜백 실행 동안만 연결하고 종료 시 복원한다. 완료·오류·시간 초과 시 스트리밍 작업을 중단 요청한다.
- 외부 클라이언트는 자동 설정 RestClient.Builder를 사용하며 전파 헤더는 traceparent만 내보낸다. opaque tracestate·baggage는 전달하지 않는다.
- 현재 sampler는 parent-based-always-off. 상위 샘플링을 따르며 신규 root는 샘플링하지 않아도 ID 생성·전파는 유지한다. 플래그 전체를 00/01로 가정하지 않는다.
- Actuator HTTP 엔드포인트는 공개하지 않는다. 추적용 collector/exporter는 추가하지 않는다.

## 결과와 영향
클라이언트가 응답 ID로 로그를 찾을 수 있다. 추적 ID는 서버 인스턴스 식별자가 아니다. 수집 서버가 없으므로 로그 영구 보관과 인스턴스 식별은 배포에서 별도로 구성해야 한다. upstream 오류 응답 원문은 로그에 출력하지 않는다.

## 미결 사항과 가정
### 미결 사항
collector, sampling 비용 조정, 분산 로그 보관, 프런트엔드 span은 후속 범위다. heartbeat 없는 유휴 SSE 연결은 즉각적인 끊김 감지를 보장하지 않는다.
### 가정
기존 provider stream 콜백은 작업 스레드에서 실행한다. 별도 callback executor를 도입할 경우 같은 문맥 전파 규칙을 적용한다.
