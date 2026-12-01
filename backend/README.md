# Backend

Spring Boot 기반 LLM Router입니다. 아래 명령은 저장소 루트에서 실행합니다.
먼저 [공통 실행 안내](../README.md)에 따라 PostgreSQL을 실행하세요.
프런트엔드까지 함께 실행하려면 [로컬 통합 실행 가이드](../docs/local-development.md)를 참고하세요.

## Spring Boot DB 연결 및 실행

애플리케이션은 다음 환경 변수를 사용합니다. `.env.local`은 Spring Boot가 자동으로 읽지 않으므로 CLI에서 환경 변수로 불러온 뒤 실행합니다.

| 변수 | 용도 |
|---|---|
| `DB_NAME` | PostgreSQL 초기 DB 이름 및 URL에서 참조할 이름 |
| `DB_USERNAME` | PostgreSQL 초기 사용자 및 애플리케이션 접속 사용자 |
| `DB_PASSWORD` | PostgreSQL 초기 비밀번호 및 애플리케이션 접속 비밀번호 |
| `DB_URL` | JDBC 접속 주소. 로컬에서는 `jdbc:postgresql://localhost:5432/${DB_NAME}` |

Router 실행에는 `ROUTER_API_KEY`, `OPENAI_API_KEY`, `ANTHROPIC_API_KEY`도 필요합니다. 실제 제공업체 호출 시 유효한 키를 사용합니다.

Java 25를 준비하고, 위 절차로 PostgreSQL을 실행한 뒤 프로젝트 루트에서 다음 명령을 실행합니다.

**Windows PowerShell**

아래 명령은 예시 파일처럼 따옴표 없이 작성한 `KEY=value` 형식을 읽습니다. `${DB_NAME}` 참조는 Spring이 해석합니다.

```powershell
foreach ($line in Get-Content -LiteralPath .env.local) {
    if ($line -match '^([A-Za-z_][A-Za-z0-9_]*)=(.*)$') {
        [Environment]::SetEnvironmentVariable($Matches[1], $Matches[2], 'Process')
    }
}
.\backend\gradlew.bat -p backend bootRun
```

**Linux / macOS / WSL (Bash)**

직접 작성한 `.env.local`을 셸에서 읽습니다. 값에 공백이나 셸 특수문자가 있으면 Bash 문법에 맞게 인용합니다.

```bash
set -a
source ./.env.local
set +a
./backend/gradlew -p backend bootRun
```

환경 변수는 현재 터미널에 적용됩니다. 새 터미널에서는 다시 불러와야 합니다. Docker Compose의 `--env-file`은 별도로 실행하는 Spring Boot나 Gradle에 환경 변수를 전달하지 않습니다.

전체 테스트는 Docker를 실행한 뒤 `./backend/gradlew -p backend test`(Windows: `.\backend\gradlew.bat -p backend test`)로 실행합니다. 컨텍스트 시작 및 JPA 테스트는 Testcontainers가 PostgreSQL 18.6 컨테이너를 자동으로 생성하고 종료합니다. DB 환경변수나 실제 API 키를 설정할 필요가 없습니다. 처음 실행할 때는 의존성과 Docker 이미지 다운로드에 시간이 걸릴 수 있습니다.

통합 테스트의 `@ActiveProfiles("test")`가 `src/test/resources/application-test.yml`의 더미 API 키를 적용합니다. `PostgresTestConfiguration`의 `@ServiceConnection`은 임의 포트로 실행된 DB 접속 정보를 Flyway와 JPA에 제공합니다. 컨테이너는 Spring 테스트 컨텍스트 수명에 맞춰 관리하며 같은 컨텍스트를 사용하는 테스트들이 공유합니다. 각 테스트의 롤백·데이터 정리는 계속 필요합니다.

IntelliJ에서도 Docker 실행 후 테스트를 바로 실행할 수 있습니다. `Could not find a valid Docker environment` 오류가 나면 Docker Desktop의 Linux 컨테이너 엔진이 실행 중인지 확인하세요. CI도 Docker가 사용 가능한 실행 환경에서 같은 명령을 사용합니다. 운영 실행에는 기존 DB 환경변수 설정이 계속 필요합니다.

### 계정 테스트

최초 계정 구성은 [ADR-0002](../docs/adr/0002-master-only-initial-setup.md)와 [ADR-0003](../docs/adr/0003-master-initialization-without-setup-code.md)에 따라 초기 설정 코드 없이 MASTER만 생성합니다. 내부 `InitialAccountService.initialize()`는 평문 비밀번호를 검증하고 Argon2id로 해싱한 뒤 MASTER가 없을 때 생성하며, MASTER가 있으면 재초기화를 거부합니다. 초기화 완료 여부는 MASTER 존재 여부로 판단합니다. 초기 설정·MASTER/ADMIN 로그인·ADMIN 생성 API와 운영 절차는 [설치·로그인 안내](../docs/api/setup-auth.md)를 참고하세요.

- `AccountTest`: 역할별 생성 결과, 초기 상태, 필수값의 null·빈 문자열·공백 거부를 확인합니다. DB 없이 실행할 수 있습니다.
- `InitialAccountServiceTest`: MASTER 단독 생성, 완료 여부 조회, 재설정 거부, 잘못된 입력 시 데이터 미생성, 동시 초기 구성에서 한 요청만 성공하는지 확인합니다. 실제 커밋을 검증하고 테스트 전후 JPA로 계정 데이터를 비웁니다.
- `InitialAccountServiceFailureTest`: 사전 조회 이후 MASTER 중복 충돌은 서비스 예외로 변환하고 다른 제약 오류는 보존하는지 확인합니다. DB 없이 실행할 수 있습니다.
- `AccountRepositoryTest`: Flyway가 만든 PostgreSQL 스키마에 역할별 계정을 저장하고, 영속성 컨텍스트를 비운 뒤 다시 조회합니다. ID·생성 시각의 DB 생성과 필드 매핑을 확인합니다.
- `AccountConcurrencyTest`: 두 연결의 독립된 트랜잭션으로 동일 이메일·MASTER 동시 생성을 시도합니다. 하나만 커밋되고 다른 하나는 해당 UNIQUE 제약으로 실패하는지, 최종 저장 건수가 한 건인지 확인합니다. 실제 커밋하므로 테스트 전후 `repository.deleteAllInBatch()`로 계정 데이터를 비웁니다. 테스트 메서드의 순차 실행을 전제로 하며, 테스트 내부의 저장 작업만 동시에 실행합니다.

저장소 루트에서 특정 테스트만 실행하려면 다음 명령을 사용합니다.

```powershell
.\backend\gradlew.bat -p backend test --tests 'com.limecoding.llmrouter.account.AccountTest'
# Docker 실행 후 사용 (DB 접속 설정 불필요)
.\backend\gradlew.bat -p backend test --tests 'com.limecoding.llmrouter.account.AccountRepositoryTest'
```

`AccountRepositoryTest`의 계정 데이터는 테스트마다 롤백됩니다. `AccountConcurrencyTest`는 실제 커밋 후 테스트 데이터를 삭제합니다. Flyway 마이그레이션과 ID 시퀀스 증가는 롤백 대상이 아니므로 테스트 전용 DB를 사용합니다. `ConsoleAuthIntegrationTest`는 비밀번호 해싱, 세션 로그인·로그아웃, CSRF와 MASTER 전용 ADMIN 생성 권한을 실제 PostgreSQL로 검증합니다.

`password authentication failed`가 발생하면 최초 DB 생성 시 비밀번호와 실행 설정을 비교합니다. `database "{DB_NAME}" does not exist`는 URL의 변수 표기가 `${DB_NAME}`인지 확인합니다. 애플리케이션도 Compose 안에서 실행하는 경우 호스트는 `localhost` 대신 서비스명 `postgres`를 사용합니다.

## DB 마이그레이션

Flyway는 애플리케이션 시작 시 아직 적용하지 않은 마이그레이션을 실행합니다. DB 연결에는 `spring.datasource` 설정을 사용합니다.

SQL 파일은 Git으로 변경 과정을 관리하고, Flyway는 각 DB에 적용한 이력을 관리합니다. 마이그레이션은 당시의 데이터를 보관하는 백업이나 스냅샷을 대신하지 않습니다.

### 파일 위치와 이름

- 위치: `backend/src/main/resources/db/migration`
- 형식: `V버전__설명.sql`
- 예: `V1__create_users.sql`
- 버전과 설명 사이에는 밑줄 두 개를 사용합니다.

### 작성 원칙

- 버전은 중복되지 않도록 순서대로 증가시킵니다.
- 공유 환경에 적용한 파일은 수정하거나 삭제하지 않습니다.
- 스키마 수정은 새로운 버전의 파일로 추가합니다.
- 데이터 삭제 등 파괴적인 변경은 영향과 복구 방법을 PR에 명시합니다.
- 새 DB에서의 전체 적용과 기존 DB에서의 추가 적용을 확인합니다.

Git 커밋을 되돌려도 DB는 자동으로 되돌아가지 않습니다. 적용한 변경을 취소하려면 취소하는 SQL을 새 버전으로 작성합니다. 삭제된 데이터는 반대 SQL만으로 복구되지 않으므로 별도의 백업이 필요합니다.

### 적용 확인

`flyway_schema_history` 테이블에서 버전과 적용 결과(`success`)를 확인합니다. 애플리케이션을 재시작해도 이미 적용한 버전은 다시 실행되지 않습니다.

## Docker 이미지 빌드

저장소 루트에서 `docker build -t llm-router:local ./backend`를 실행합니다.
빌드 context는 `backend/`이며 해당 폴더의 Dockerfile과 .dockerignore를 사용합니다.
