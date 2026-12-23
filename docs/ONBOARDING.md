# Onboarding

이삿찜 백엔드에 처음 합류한 팀원을 위한 시작 가이드입니다. 코드/컨벤션 자체는 아래 문서들이 이미 정리되어 있으니 여기서는 "어디서 시작해서 어디를 봐야 하는지"만 안내합니다.

- [프로젝트 구조](../CLAUDE.md) · [백엔드 요청 처리와 권한](BACKEND_REVIEW.md#요청-처리와-보호-범위) · [성능 변경 사항](PERFORMANCE.md)
- 코드 컨벤션(레이어별 명명 규칙, 디렉토리 구조, 에러 코드, Swagger 규칙): [`docs/CODE_CONVENTION.md`](./CODE_CONVENTION.md)
- Git/PR/커밋 컨벤션: [`docs/GIT_CONVENTION.md`](./GIT_CONVENTION.md)

---

## 1. 로컬 환경 세팅

JDK 17과 저장소의 Gradle Wrapper를 사용합니다. [빌드 옵션과 환경 변수](CONTRIB.md)를 먼저 확인합니다. 일반 테스트는 H2와 가짜 외부 서비스 설정을 사용합니다. 별도의 Redis 테스트 인스턴스를 연결하면 로그인, 세션 교체, 사용량 제한, 견적 통합 테스트도 실행됩니다.

```bash
# macOS에서 Homebrew의 JDK 17을 기본 java가 찾지 못할 때만 지정합니다.
export JAVA_HOME="$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home"
```

```bash
./gradlew clean build
# 예시는 테스트 전용 Redis가 루프백의 16379 포트에서 실행 중인 경우입니다.
ISAJJIM_REDIS_TEST_PORT=16379 ./gradlew test
```

서버를 실행할 때는 다음과 같이 준비합니다.

1. `cp .env.example .env`로 환경 파일을 만들고 개발용 자격 증명을 채웁니다. 기존 데이터가 있으면 [업그레이드 순서](./RUNBOOK.md#4-mysql-이관)를 먼저 확인합니다.
2. PC에서 직접 실행하려면 `SPRING_PROFILES_ACTIVE=local`로 바꾸고 MySQL 8과 Redis 6.2 이상의 접속 정보를 `LOCAL_DB_*`, `LOCAL_REDIS_*`에 설정합니다. 기본 예시의 `dev`는 `DEV_DB_*`와 `DEV_REDIS_*`를 사용합니다. `local`은 스키마를 자동으로 갱신하므로 전용 개발 DB를 사용합니다. `dev`는 기존 스키마를 검증합니다.
3. Firebase 서비스 계정을 `configs/firebaseKey.json`에 두거나 권한을 부여한 환경에서 `INFRA_FIREBASE_USE_ADC=true`를 설정합니다. 사진을 실제로 분석하지 않고 개발할 때는 `AI_MODE=mock`을 설정합니다. 이 경우 고정된 테스트 가구가 반환됩니다. `AI_MODE=gemini`로 실행하거나 전체 테스트를 돌리는 컴퓨터가 리눅스이면 `libgtk2.0-0t64` 패키지가 필요합니다.
4. IntelliJ의 EnvFile 플러그인 등으로 환경 변수를 실행 프로세스에 전달합니다. Gradle은 `.env`를 자동으로 읽지 않습니다. 환경 변수를 전달한 뒤 `./gradlew bootRun`으로 시작합니다.
5. 로컬 [Swagger UI](http://localhost:8080/swagger-ui/index.html)에서 API를 확인합니다. `GET /api/health`가 200을 반환하려면 DB와 Redis에 모두 연결되어야 합니다.

---

## 2. 브랜치 전략 & GitHub 사용법

전체 규칙은 [`docs/GIT_CONVENTION.md`](./GIT_CONVENTION.md) 참고. 핵심만 요약하면:

- 브랜치 구조: `main`(실서버, tag 기반 배포) ← `dev`(QA/통합) ← `feature/*` / `hotfix/*`
- `main`, `dev`에는 직접 커밋하지 않습니다. 모든 작업은 `feature/*` 또는 `hotfix/*` 브랜치에서 시작합니다.

**작업 흐름 예시:**
```bash
# 1. 이슈 확인 후 dev에서 브랜치 생성
git checkout dev
git pull origin dev
git checkout -b "feat/mail-function"

# 2. 작업 & 커밋 (커밋 메세지 컨벤션은 GIT_CONVENTION.md 참고)
git add ...
git commit -m "#12 :sparkles: feat: 메일 발송 기능 추가"

# 3. 푸시 후 dev로 PR 생성 (.github/pull_request_template.md 양식 사용)
git push origin feat/mail-function
```
- PR 제목 형식: `<이슈번호> :emoji: <type>: <subject>` — 허용된 type/emoji 목록은 GIT_CONVENTION.md 표 참고
- 팀원 절반의 승인 후 병합, 병합 후 작업 브랜치는 삭제
- `main`으로의 반영은 `dev → main` PR + 버전 태그(`v{Major}.{Minor}.{Patch}`)로 이루어집니다

---

## 3. 배포 전략

**`dev` 푸시 또는 릴리스 태그 발행 전에 [배포 전 필수 사항](RUNBOOK.md)을 완료합니다.** 웹·AI 호환 패치와 DB 이관은 자동으로 수행되지 않습니다.

아래는 GitHub Actions의 배포 흐름입니다. [Cloud Build와 단일 VM 배포](RUNBOOK.md#cloud-build와-단일-vm)는 별도의 설정을 사용합니다.

- `ci.yml`은 대상 커밋을 체크아웃하고 릴리스 태그의 main 포함 여부를 검사합니다. JDK 17과 테스트용 Redis로 빌드한 뒤 멀티플랫폼 이미지를 GHCR에 올리고 다이제스트를 전달합니다.
- `cd.yml`은 `dev` 브랜치 또는 `v*.*.*` 태그를 푸시할 때 시작합니다.
  - `ci.yml`에서 전달한 이미지 다이제스트로 배포 버전을 고정합니다.
  - `dev` 푸시는 GitHub 환경 `dev`에, `main`에 포함된 릴리스 태그 푸시는 GitHub 환경 `main`에 배포합니다. 두 환경 모두 Spring 프로필은 `SPRING_PROFILE`로 지정하며 기본값은 `dev`입니다.
  - 배포 시 `.env`/`firebaseKey.json`을 GitHub Secrets(`ENV`, `FIREBASE_KEY`, base64 인코딩)에서 복원해 서버로 SCP 전송 후 `scripts/deploy.sh` 실행 (docker-compose 기반)

**릴리즈 절차 (main 배포):**
```bash
git checkout main
git pull origin main
git tag -a v1.0.0 -m "Release version 1.0.0"
git push origin v1.0.0
# cd.yml이 태그를 감지해 GitHub 환경 main에 배포

# 이후 dev에 main 변경사항 sync
git checkout dev
git merge main
git push origin dev
```
버전 규칙: `Major`(하위 호환 깨지는 변경), `Minor`(하위 호환되는 기능 추가), `Patch`(버그 픽스).


---
