# 백엔드 빌드와 환경 변수

[로컬 설정과 브랜치 운영](ONBOARDING.md) · [성능 비교](PERFORMANCE.md) · [배포 전 필수 사항](RUNBOOK.md)

## 빌드와 테스트

Java 17을 준비하고 백엔드 저장소 루트에서 [Gradle Wrapper](../gradle/wrapper/gradle-wrapper.properties)를 실행한다. `16379`는 예시다. 로그인·견적 통합 테스트에 사용하는 **루프백의 테스트 전용 Redis 포트**로 바꾼다.

| 목적 | 명령 |
| --- | --- |
| 개발 서버 실행 | `./gradlew bootRun` |
| 기본 H2 테스트 | `./gradlew test` |
| Redis 통합 테스트와 JAR 빌드 | `ISAJJIM_REDIS_TEST_PORT=16379 ./gradlew clean build` |
| 조회 결과와 SQL 횟수 확인 | `./gradlew test --tests '*ReadQueryTest'` |
| 실행·패키징 의존성 목록 생성 | `./gradlew -I gradle/runtime-inventory.gradle runtimeInventory` |

[빌드 설정](../build.gradle)에 따라 JAR은 `build/libs/isajjim.jar`에 생성된다. 테스트 결과는 `build/reports/tests/test/index.html`에서 확인한다. `ISAJJIM_REDIS_TEST_PORT`를 생략하면 Redis 통합 검사를 건너뛴다.

## 테스트 데이터베이스

기본 [테스트 프로필](../src/test/resources/application-test.yml)은 H2를 사용한다. 테스트 작업은 셸의 `SPRING_*`, `INFRA_*`, `OAUTH2_*`를 제외한다. 로컬 MySQL 비교 시에는 **데이터가 없는 별도 테스트 스키마와 그 스키마에만 접근하는 계정**을 사용한다.

Gradle 테스트 JVM에 다음 시스템 속성을 별도 초기화 스크립트로 전달한다. `create-drop`은 테이블을 삭제하므로 공유 DB나 운영 DB에는 사용하지 않는다.

| 속성 | 로컬 성능 비교 설정 |
| --- | --- |
| `spring.datasource.url`, `spring.datasource.username`, `spring.datasource.password` | 테스트 전용 JDBC URL과 계정 |
| `spring.datasource.driver-class-name` | `com.mysql.cj.jdbc.Driver` |
| `spring.test.database.replace` | `none` |
| `spring.jpa.hibernate.ddl-auto` | 측정용 빈 DB는 `create-drop`, 이관한 테스트 복사본의 스키마 검증은 `validate` |

## 환경 변수

[환경 변수 예시](../.env.example)를 복사해 필요한 값을 실행 프로세스에 전달한다. Gradle은 `.env`를 자동으로 읽지 않는다. 실제 키와 서비스 계정 JSON은 저장소에 올리지 않는다.

### 실행 환경과 로그인

| 변수 | 용도와 형식 |
| --- | --- |
| `SPRING_PROFILES_ACTIVE` | `local`은 로컬 개발용, `dev`는 배포용이다. Compose에서 `SPRING_PROFILE`이 지정되면 그 값이 우선한다. |
| `LOCAL_DB_URL`, `LOCAL_DB_USERNAME`, `LOCAL_DB_PASSWORD` | `local`의 MySQL JDBC URL, 사용자명, 암호 |
| `DEV_DB_URL`, `DEV_DB_USERNAME`, `DEV_DB_PASSWORD` | `dev`의 MySQL JDBC URL, 사용자명, 암호 |
| `LOCAL_REDIS_HOST`, `LOCAL_REDIS_PORT` | 로컬 Redis 호스트와 TCP 포트 |
| `DEV_REDIS_HOST`, `DEV_REDIS_PORT` | 배포 Redis 호스트와 TCP 포트. Compose는 `redis:6379`를 사용한다. |
| `FRONTEND_URL`, `DEV_BASE_URL`, `DEV_SWAGGER_URL` | 관리자 페이지(`Isajjim-Admin` 저장소)의 허용 주소, 백엔드 자신의 허용 주소, Swagger에서 호출할 API 주소. 배포 환경은 HTTPS를 사용한다. |
| `OAUTH2_ALLOWED_REDIRECT_URIS` | 로그인 뒤 돌아갈 수 있는 웹과 앱 주소. 선택. 쉼표로 구분하며 기본 목록을 통째로 바꾸므로, 계속 쓸 주소도 모두 넣는다. |
| `OAUTH2_LEGACY_WEB_QUERY` | 기본 `false`. 구버전 웹과 함께 쓸 때만 임시로 `true`로 바꾼다. |
| `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `NAVER_CLIENT_ID`, `NAVER_CLIENT_SECRET` | 각 제공자에 등록한 OAuth 클라이언트 ID와 비밀 값 |
| `KAKAO_CLIENT_ID`, `KAKAO_CLIENT_SECRET`, `KAKAO_ADMIN_KEY` | 카카오 로그인 클라이언트 ID와 비밀 값, 연결 해제에 쓰는 관리자 키 |
| `KAKAO_NATIVE_APP_KEYS` | 카카오톡 앱으로 로그인하는 사용자앱과 업체앱의 네이티브 앱 키. 쉼표로 구분한다. 비어 있으면 서버는 켜지지만 카카오톡 앱 로그인이 거부된다. 앱 안에 들어가는 공개 값이라 `.env.example`에 적어 두었다. |
| `APPLE_TEAM_ID`, `APPLE_KEY_ID`, `APPLE_PRIVATE_KEY` | Apple 로그인 회원이 탈퇴할 때 Apple 연결을 끊는 데 쓰는 팀 ID, 키 ID, 비밀 키(`.p8` 내용을 한 줄로). 비어 있어도 로그인은 되지만 탈퇴할 때 연결이 끊기지 않는다 |
| `JWT_SECRET` | 독립적인 난수 서명 키. UTF-8 기준 최소 32바이트 |
| `JWT_ACCESS_TOKEN_EXPIRATION_TIME`, `JWT_REFRESH_TOKEN_EXPIRATION_TIME` | 밀리초 단위 유효 기간. 예시는 각각 `900000`과 `604800000`이다. |
| `JWT_REFRESH_TOKEN_REISSUE_LIMIT_DAYS` | 갱신 때 만료일도 연장하는 잔여 일수 기준. 예시는 2일이며 갱신 토큰은 매번 교체한다. |
| `APP_ENCRYPTION_KEY` | Base64로 인코딩한 AES 키. 디코딩하면 16·24·32바이트 중 하나여야 한다. 기존 DB의 키는 보존한다. |

### 외부 서비스

| 변수 | 용도와 형식 |
| --- | --- |
| `AI_MODE` | 사진을 분석하는 곳. `gemini`는 백엔드가 Gemini API를 직접 호출하고, `server`는 외부 AI 서버에 요청하고, `mock`은 고정된 가구를 돌려준다. 지정하지 않으면 `server`다. 이전의 `AI_USE_SERVER`는 더 이상 읽지 않는다. |
| `AI_GEMINI_MODEL`, `AI_GEMINI_FALLBACK_MODEL` | `gemini` 모드의 분석 모델과, 첫 모델이 답하지 못한 사진에만 쓰는 모델. 기본값은 `gemini-4-hydrogen`과 `gemini-3.1-flash-lite`다. |
| `AI_GEMINI_CONCURRENCY` | `gemini` 모드에서 동시에 분석하는 사진 수(1~16). 기본값은 4이며 모든 견적이 나눠 쓴다. |
| `AI_BASE_URL` | `server` 모드에서 쓰는 AI 서버의 HTTPS 주소 |
| `AUTH_TOKEN` | `server` 모드에서 AI 서버와 공유하는 32~256자 난수. 예를 들어 `openssl rand -hex 32`로 생성한다. |
| `GEMINI_API_KEY`, `GEMINI_MODEL` | Gemini API 키와 대화 요약용 모델명. 키는 사진 분석에도 쓴다. |
| `GEMINI_FALLBACK_API_KEY` | 선택. 첫 키의 크레딧이나 한도가 떨어졌거나 키가 막혔을 때 쓰는 두 번째 키. 유료 키를 `GEMINI_API_KEY`에, 무료 키를 여기에 두면 크레딧이 떨어져도 무료 한도 안에서 계속 동작한다. 무료 등급에 보낸 사진과 대화는 Google 제품 개선에 쓰일 수 있다. |
| `AWS_ACCESS_KEY`, `AWS_SECRET_KEY`, `AWS_REGION`, `AWS_S3_BUCKET` | S3 업로드·조회 서명과 삭제에 쓰는 접근 키 쌍, 리전, 버킷 이름. 키에는 집 사진(`room/*`)의 `s3:GetObject` 권한이 있어야 한다. |
| `AWS_S3_READ_URL_TTL` | 선택. 집 사진 조회 주소의 유효 시간. 기본값은 `10m`이다. |
| `TOSS_CLIENT_KEY`, `TOSS_SECRET_KEY`, `TOSS_BASE_URL` | 같은 환경의 결제 키 쌍과 API 기본 HTTPS URL |
| `TOSS_SUCCESS_URL`, `TOSS_FAIL_URL`, `TOSS_KRW_PER_CREDIT` | 결제 성공·실패 시 돌아갈 URL과 크레딧당 원화 금액. 양의 정수이며 기본값은 1이다. |
| `MOVING_FEE_RATE_PERCENT`, `MOVING_PAYMENT_SUCCESS_URL`, `MOVING_PAYMENT_FAIL_URL` | 이사 비용 결제 수수료율(%)과 돌아갈 URL. 수수료율이 비어 있으면 결제가 꺼진다. |

Firebase는 `configs/firebaseKey.json`을 읽는다.

### 요청과 세션 한도

| 변수 | 기본값과 적용 범위 |
| --- | --- |
| `LIMITS_SESSIONS_PER_USER` | 계정당 세션 32개. 초과하면 만료가 가장 가까운 세션부터 정리한다. |
| `LIMITS_ANALYSIS_IMAGES_PER_MINUTE` | 사용자별 60초 동안 분석 사진 100장 |
| `LIMITS_UPLOADS_PER_MINUTE` | 사용자별 60초 동안 업로드 URL 200개 |
| `LIMITS_SUMMARIES_PER_MINUTE` | 사용자별 60초 동안 대화 요약 10건 |
| `LIMITS_CONCURRENT_SUMMARIES` | 인스턴스당 동시 요약 8건 |
