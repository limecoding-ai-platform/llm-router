# Frontend

React·TypeScript·Vite 기반 LLM Router 관리 콘솔입니다.
현재는 공통 레이아웃의 시각적 프로토타입과 개발 도구가 구성되어 있습니다.
사이드바 메뉴 전환·검색·접기, 모바일 메뉴, 계정 팝오버와 시스템·라이트·다크 테마를 확인할 수 있습니다.
테마 선택은 브라우저에 저장하며, 시스템 모드는 OS 테마 변경을 따릅니다.
메뉴는 React Router의 BrowserRouter로 이동하며 URL 직접 접근·새로고침·뒤로/앞으로 이동을 지원합니다.
공통 API 요청 모듈과 개발 프록시는 구성되어 있습니다.
홈의 연결 확인 영역에서 Router API 키로 실제 모델 목록을 조회할 수 있습니다.
콘솔 로그인·프로젝트 선택·기타 관리 API 연동은 후속 작업입니다.

## 개발 환경

- Node.js 24.14.0 (`.nvmrc` 기준, CI에서도 동일 버전 사용)
- npm 11 (기준 버전 11.9.0)
- React 19, TypeScript 6.0, Vite 8
- ESLint: 코드 규칙과 React Hooks 검사
- Prettier: 코드 포맷

TypeScript는 typescript-eslint의 지원 범위에 맞춰 6.0 계열을 사용합니다.
`.npmrc`의 `engine-strict` 설정으로 지원 범위를 벗어난 Node.js·npm 설치를 차단합니다.
패키지 매니저는 npm을 사용하며 `package-lock.json`을 함께 커밋합니다.

## 설치 및 실행

DB·백엔드를 포함한 실행 순서와 연결 확인은 [로컬 통합 실행 가이드](../docs/local-development.md)를 참고하세요.

저장소 루트에서 실행합니다.

```bash
cd frontend
npm ci
npm run dev
```

터미널에 표시된 로컬 주소로 접속합니다. 기본 주소는 `http://localhost:5173`이며,
해당 포트가 사용 중이면 Vite가 다른 포트를 선택합니다.
개발 서버 자체는 백엔드 없이 실행할 수 있지만, 앱 진입에는 초기화 상태 조회 API가 필요합니다.
현재 백엔드에 조회 HTTP API가 없어 실제 접속 시 오류·재시도 화면이 표시됩니다.

## 초기 앱 진입

`AppEntryGate`가 화면 렌더링 전에 초기화 상태를 조회합니다.
`src/api/setup.ts`는 fetch 기반 공통 클라이언트로 응답을 검증하고,
`src/hooks/useSetupStatus.ts`는 로딩·성공·실패와 재시도, 15초 타임아웃을 관리합니다.
언마운트·재시도 시 이전 요청을 취소하며 늦게 도착한 결과는 무시합니다.

- 프런트엔드 선행 구현을 위한 임시 계약: `GET /api/setup/status` → `{ "initialized": boolean }`.
- 기존 개발 프록시는 `/api`를 제거하므로 백엔드로는 `/setup/status`가 전달됩니다.
- 초기화 미완료면 `/setup`으로 이동하고, 완료 상태에서 `/setup`에 접근하면 `/login`으로 이동합니다.
- 실패 시 현재 URL을 유지하며 재시도 화면을 표시합니다. 실패를 초기화 미완료로 처리하지 않습니다.
- 초기화 완료 시 다른 경로는 유지합니다. 로그인 여부 검사·인증 가드는 아직 구현하지 않았습니다.
- `/setup`과 `/login`은 임시 안내 화면입니다. 실제 입력 폼과 인증은 후속 작업입니다.
- 설정 저장 성공 후에는 설정 화면에서 `useSetupRefresh()`로 받은 함수를 호출해 상태를 재조회할 수 있습니다.

초기화 상태는 로그인 상태가 아닙니다. 접근 정책은 [ADR-0005](../docs/adr/0005-initial-setup-access-and-public-release.md)를 따르며,
위 URL과 응답은 백엔드의 최종 계약이 아닌 프런트엔드 구현 가정입니다.

## 명령

아래 명령은 모두 `frontend/`에서 실행합니다.

| 명령                   | 용도                                 |
| ---------------------- | ------------------------------------ |
| `npm run dev`          | 개발 서버와 HMR 실행                 |
| `npm run typecheck`    | 앱·Vite 설정 TypeScript 타입 검사    |
| `npm run build`        | 타입 검사 후 `dist/`에 프로덕션 빌드 |
| `npm run preview`      | 빌드 결과 로컬 미리보기              |
| `npm run lint`         | ESLint 검사, 경고도 실패로 처리      |
| `npm run lint:fix`     | 자동 수정 가능한 린트 항목 수정      |
| `npm run format`       | Prettier 포맷 적용                   |
| `npm run format:check` | 파일을 수정하지 않고 포맷 검사       |
| `npm test`             | API·화면·프록시 테스트 실행          |
| `npm run check`        | 린트·포맷·테스트·타입 검사·빌드 실행 |

빌드 결과를 확인하려면 `npm run build` 이후 `npm run preview`를 실행합니다.
preview 서버는 로컬 확인용이며 운영 서버가 아닙니다.

## API 요청 및 환경 변수

`frontend/.env.example`을 `frontend/.env.local`로 복사해 필요에 맞게 수정합니다.
기본값으로 실행한다면 복사하지 않아도 됩니다. 환경 변수 변경 후 개발 서버를 재시작하세요.
루트 `.env.local`은 백엔드·Compose용이며, 프런트엔드에서는 읽지 않습니다.

| 변수                | 기본값                  | 용도                             |
| ------------------- | ----------------------- | -------------------------------- |
| `VITE_API_BASE_URL` | `/api`                  | 브라우저가 요청할 API 기본 주소  |
| `BACKEND_URL`       | `http://localhost:8080` | Vite 프록시가 연결할 백엔드 주소 |

개발 시 `apiRequest('/v1/models')`는 `/api/v1/models`로 요청하고,
프록시가 `/api`를 제거해 `http://localhost:8080/v1/models`로 전달합니다.
`VITE_API_BASE_URL`을 별도 서버의 절대 URL로 지정하면 개발 프록시를 거치지 않으며,
해당 서버에 별도의 CORS 설정이 필요합니다.

`VITE_*` 값은 빌드 시 브라우저 코드에 포함됩니다. API 키·DB 비밀번호를 넣지 마세요.
`BACKEND_URL`은 Vite 설정에서만 사용합니다. 환경 예시에는 비밀 값을 넣지 않고,
실제 `.env.local` 파일은 Git에서 제외합니다.

공통 요청은 `src/api/client.ts`를 사용합니다.

```ts
import { apiRequest, ApiError } from '@/api/client'

const controller = new AbortController()

try {
  const result = await apiRequest<{ object: string; data: unknown[] }>(
    '/v1/models',
    { signal: controller.signal }, // 호출 측에서 만든 AbortController
  )
  // result를 화면에서 사용
} catch (error) {
  if (error instanceof ApiError) {
    // kind: http | network | invalid_response
    // status: HTTP 응답 코드, code: 백엔드 오류 코드(있는 경우)
  }
  // 사용자 취소는 AbortError 또는 signal.reason으로 구분
}
```

- 경로는 `/`로 시작하며, `/api` 접두사는 호출 시 다시 붙이지 않습니다.
- JSON 전송은 `{ method: 'POST', json: payload }`처럼 지정합니다.
- `headers`로 인증 헤더 등을 전달할 수 있습니다. 공통 모듈은 API 키를 저장하거나 자동 삽입하지 않습니다.
- 기존 `/v1/*`는 `Authorization: Bearer ...`가 필요합니다. 키 없이 호출하면 401이 반환됩니다.
- 기존 Router 키 인증과 향후 콘솔 로그인은 별개입니다. 홈에 연결 검증용 키 입력 UI가 있으며, 로그인 연동은 아직 구현하지 않았습니다.
- 204·205 응답은 `undefined`를 반환하므로 해당 호출에서는 `<void>` 타입을 사용합니다.
- JSON이 아닌 성공 응답은 `invalid_response`, HTML 등 비JSON 오류 응답은 상태 코드 기반 `http` 오류로 처리합니다.
- 제네릭 타입은 TypeScript 타입 지정이며, 응답 필드의 런타임 검증은 각 API 모듈에서 담당합니다.
- 자동 재시도·로그인 화면 이동·알림 표시는 수행하지 않습니다. 화면에서 오류 유형에 맞게 처리합니다.
- 기본 타임아웃은 없으며 `signal`로 취소 또는 타임아웃을 전달할 수 있습니다.
- 현재 모듈은 JSON API용입니다. 파일 업로드·다운로드·SSE는 별도 구현 대상입니다.

운영 빌드에는 Vite 프록시가 포함되지 않습니다. `/api`를 사용하려면 운영 웹 서버에
백엔드 전달 규칙을 설정해야 합니다. SPA fallback보다 API 규칙을 먼저 적용하세요.
환경 변수는 빌드 시 반영되므로 운영 API 주소를 변경하면 다시 빌드해야 합니다.

검증은 요청 모듈 단위 테스트와 로컬 HTTP 서버를 대상으로 한 Vite 프록시 통합 테스트로 수행합니다.
화면 테스트는 로딩·성공·빈 목록·오류·재시도·취소·초기화·타임아웃을 검증합니다.

### 홈에서 실제 연결 확인

1. [백엔드 실행 안내](../backend/README.md)에 따라 로컬 DB와 Spring Boot를 실행합니다.
2. `frontend/`에서 `npm run dev`를 실행하고 홈으로 접속합니다.
3. **백엔드 연결 확인**에 백엔드의 `ROUTER_API_KEY`와 일치하는 키를 입력합니다.
4. **연결 확인**을 누르면 `/v1/models`를 조회해 모델 ID·소유자·종료 예정일을 표시합니다.

키는 해당 컴포넌트 메모리에만 유지하며 localStorage·sessionStorage·URL에 기록하지 않습니다.
**초기화**, 다른 페이지 이동, 새로고침 시 키와 조회 결과가 지워집니다.
브라우저 비밀번호 관리자의 동작은 별개이며 앱에서 키를 저장하지 않습니다.
키는 요청 시 백엔드로 전송되므로 운영 연결에는 HTTPS를 사용합니다.

진행 중에는 중복 요청을 막고 취소할 수 있습니다. 15초 내 응답이 없으면 타임아웃 안내가 표시됩니다.
401·403·429·서버 오류·네트워크 오류·잘못된 응답을 구분하며, 키를 고치거나 **다시 시도**할 수 있습니다.
조회는 모델 카탈로그만 읽고 실제 LLM 생성 API를 호출하지 않습니다.
빈 목록은 연결 성공 상태로 표시하며, 프로젝트 사용량·비용 통계와는 별개입니다.

## 페이지 경로

| 경로         | 화면                        |
| ------------ | --------------------------- |
| `/`          | 홈                          |
| `/projects`  | 프로젝트                    |
| `/keys`      | API 키                      |
| `/usage`     | 사용량                      |
| `/logs`      | 요청 기록                   |
| `/providers` | 제공업체 연결               |
| `/settings`  | 설정                        |
| 그 외 경로   | 공통 레이아웃 안의 404 화면 |

홈 외 관리 페이지는 준비 중 화면입니다. 존재하지 않는 하위 경로도 404로 처리합니다.
`src/App.tsx`에서 경로를 구성하고, `src/layouts/ConsoleLayout.tsx`의 `Outlet`에 페이지를 표시합니다.
메뉴와 페이지 제목은 `src/navigation.ts`에서 함께 관리합니다.

개발 서버와 `npm run preview`는 SPA fallback을 제공합니다.
운영 정적 서버에서도 페이지 URL 요청에 `index.html`을 반환하는 SPA fallback이 필요합니다.
API 요청과 정적 파일 요청은 이 fallback에서 제외해야 합니다.
화면의 404는 클라이언트 라우팅 결과이며 HTTP 응답 상태 404를 의미하지 않습니다.
운영 서버 설정은 배포 작업에서 적용합니다.

`npm test`는 실제 Router와 DOM 환경에서 메뉴 이동, URL 직접 접근, 뒤로/앞으로 이동,
같은 URL로 재진입, 404 복귀를 검증합니다. `npm run check` 및 CI에도 포함됩니다.

## 경로 별칭과 협업 규칙

`@/`는 `frontend/src/`를 가리키는 경로 별칭입니다.
예를 들어 `import App from '@/App'`처럼 사용합니다.
TypeScript의 `paths`와 Vite의 `resolve.alias`에 동일하게 설정되어 있습니다.
같은 폴더 내에서는 상대 경로도 사용할 수 있습니다.
`src/` 내부 폴더는 레이아웃·라우팅 등 기능을 구현하면서 추가합니다.

- 의존성 추가·변경 시 `package.json`과 `package-lock.json`을 함께 반영합니다.
- 다른 개발 환경과 CI에서는 `npm ci`로 lockfile 기준 설치를 수행합니다.
- 편집기의 ESLint·Prettier·EditorConfig 지원을 활성화하면 저장 시 규칙을 적용할 수 있습니다.
- PR 생성 전 `npm run check`를 실행합니다. CI의 `Build and Test`에서도 동일 검사를 실행합니다.
- `node_modules/`와 `dist/`는 커밋하지 않습니다.

전체 프로젝트 구성과 백엔드 실행 방법은 [루트 README](../README.md)를 참고하세요.
