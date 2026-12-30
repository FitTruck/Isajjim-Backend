# 백엔드 배포 전 필수 사항

`be80050`에서 [이번 버전](PERFORMANCE.md)으로 전환할 때 사용한다. [로컬 검증](BACKEND_REVIEW.md#검증과-재현)은 끝났으며 아래 체크박스는 대상 환경에서 확인할 항목이다.

[공통 준비](#1-공통-준비) → [배포 경로](#2-배포-경로-선택) → [웹·AI](#3-웹과-ai-호환성) → [DB 이관](#4-mysql-이관) → [전환](#5-전환과-쓰기-재개) · [중단과 복구](#6-전환-중단과-복구)

> **기존 데이터의 암호화 키, DB 백업과 스키마, 웹·AI 호환성 중 하나라도 확인하지 못하면 배포를 보류한다.** 다른 저장소의 패치 적용은 배포 스크립트가 수행하지 않는다.

## 1. 공통 준비

- [ ] **배포 버전과 복구 기준을 기록한다.** 현재 앱 이미지와 설정 버전, 활성 컨테이너, 대상 DB, 백업 위치를 남긴다. 비밀 값은 기록하지 않는다. GitHub Actions 배포는 `dev` 푸시에서 자동으로 시작하므로 그 전에 준비한다.
- [ ] **기존 `APP_ENCRYPTION_KEY`를 보존한다.** 기존 소셜 토큰을 읽을 수 있는지 이관용 복사본에서 확인한다. 키를 바꾸려면 이전 키로 복호화하고 새 키로 재암호화하는 이관이 필요하다.
- [ ] **`JWT_SECRET`을 교체한다.** 독립적인 32바이트 이상의 난수로 준비한다. 이전 배포 파일에 노출된 자격 증명을 사용했다면 폐기·교체한다. 새 JWT에 발급자·토큰 종류·세션 ID가 필요하므로 사용자에게 **한 번의 재로그인**을 공지한다.
- [ ] **MySQL 8과 Redis 6.2 이상을 확인한다.** 새 앱에서 두 저장소에 접속할 수 있어야 한다. Compose에서 두 앱 인스턴스가 같은 Redis를 사용하도록 설정한다. 기존 세션 키를 일괄 삭제하지 않는다.
- [ ] **Java 17과 [배포 환경 변수](CONTRIB.md#환경-변수)를 확인한다.** [전용 Redis를 연결한 테스트](CONTRIB.md#빌드와-테스트)가 실패나 건너뛴 항목 없이 통과했는지 확인한다.
- [ ] **서버의 S3 키로 집 사진을 읽을 수 있는지 확인한다.** 집 사진은 짧게 유효한 서명 주소로만 내려주므로 키에 `room/*`의 `s3:GetObject` 권한이 필요하다. 버킷의 공개 읽기 정책은 새 서버와 앱에서 사진 표시와 분석을 확인한 뒤에 없앤다.
- [ ] **스테이징에서 외부 연동을 검증한다.** 실제 운영 결제나 고객 푸시가 발생하지 않도록 공급자 테스트 설정과 전용 계정을 사용한다. 소셜 로그인, S3 업로드·삭제, 분석, 채팅·푸시, Gemini 요약, Toss 승인·환불을 확인한다.

## 2. 배포 경로 선택

사용하는 경로의 항목만 확인한다.

### GitHub Actions와 Docker Compose

- [ ] [CI](../.github/workflows/ci.yml)와 [CD](../.github/workflows/cd.yml)의 대상을 확인한다. `dev` 푸시만 AWS EC2 서버 한 대에 배포하고, 릴리스 태그는 이미지만 만든다. AWS 권한과 배포 명령은 `Isajjim-Infra` 저장소의 Terraform이 만든다. 저장소 변수 `AWS_DEPLOY_ROLE_ARN`, `AWS_INSTANCE_ID`, `ECR_REPOSITORY_URL`에 Terraform 출력값을 등록해야 배포가 켜진다. 등록 전에는 건너뛴다.
- [ ] 서버의 배포 폴더에 `.env`와 `configs/firebaseKey.json`을 직접 준비하고 Nginx를 켜 둔다. 비밀 값은 서버에만 두며, 설정을 바꿀 때도 서버에서 고친다. `.env`와 `server.env`에서 `$`가 들어간 값은 작은따옴표로 감싼다. 감싸지 않으면 배포가 시작 전에 멈춘다. [배포 스크립트](../scripts/deploy-ec2.sh)는 `.env`에서 `BACKEND_IMAGE`만 바꾸고, 실패하면 이전 설정 파일로 되돌린다. API 도메인은 Terraform 변수로 정한다.
- [ ] [Compose](../docker-compose.yml)와 [Nginx](../configs/nginx/default.conf)의 TLS 인증서, 읽기 전용 마운트, 루프백 포트, 기존 `service-url.inc`의 활성 대상을 확인한다. 기존 Nginx의 마운트가 바뀌었다면 별도로 반영한다. [전환 스크립트](../scripts/deploy.sh)는 기존 Nginx 설정을 다시 읽고 공용 Redis는 교체하지 않는다.

### EC2 한 대에 함께 두기

앱, MySQL, Redis, Nginx를 메모리 2GB 서버 한 대(`t4g.small`, Ubuntu 24.04, 스왑 2GB)에 둔다. 위의 GitHub Actions 경로로 배포하며 처음 한 번만 아래를 준비한다.

- [ ] API 도메인의 DNS A 레코드가 서버의 고정 IP를 가리키고, 보안 그룹이 80·443 포트를 연다.
- [ ] 배포 폴더의 `server.env`에 `AI_MODE=gemini`, `DEV_DB_URL=jdbc:mysql://mysql:3306/isajjim`, `JAVA_TOOL_OPTIONS=-Xmx512m`을 설정한다. 이 서버만의 설정을 두는 파일이며, `.env`에 같은 이름이 있으면 이 파일이 우선한다. 배포할 때는 두 앱이 잠시 함께 돌기 때문에 힙 크기를 고정한다.
- [ ] 같은 `server.env`에 `DEV_DB_USERNAME`과 `DEV_DB_PASSWORD`도 정하고 `docker compose --env-file .env --env-file server.env --profile db up -d mysql`로 DB를 켠다. DB 계정은 이때 한 번만 만들어진다. 빈 DB의 테이블은 [첫 배포에서](#4-mysql-이관) Flyway가 만든다.
- [ ] 인증서를 `configs/certbot/conf`에 발급한다. 최초 발급은 Nginx를 켜기 전에 `certbot certonly --standalone`으로 한다. Nginx 설정이 읽는 `options-ssl-nginx.conf`와 `ssl-dhparams.pem`도 같은 폴더에 둔다.
- [ ] API 주소가 둘 이상이면 `Isajjim-Infra`의 Terraform 변수 `nginx_aliases`에 추가 주소를 적고 적용한다. Nginx는 `nginx_host` 이름의 인증서 하나만 읽으므로, 추가 주소의 DNS가 이 서버를 가리킨 뒤 `certbot certonly --webroot -w /var/www/certbot --cert-name <nginx_host> --expand -d <nginx_host> -d <추가 주소>`로 같은 인증서에 넣고 Nginx를 다시 읽힌다. 소셜 로그인 콜백도 주소마다 등록한다. `kro.kr`은 모든 사용자가 Let's Encrypt 발급 한도(주 50개)를 나눠 쓰므로 새 발급이 몇 시간 밀릴 수 있다.
- [ ] MySQL 데이터는 이 서버의 `mysql-data` 볼륨에만 있다. 정기적으로 `mysqldump`를 서버 밖에 보관한다.

### Cloud Build와 단일 VM

- [ ] [Cloud Build 설정](../cloudbuild.yaml)에서 대상 VM·리전·저장소·포트, `_DB_PRIVATE_IP`, `_FRONTEND_URL`, `_API_DOMAIN`, `_AWS_REGION`, `_AWS_S3_BUCKET`, `_GEMINI_MODEL`을 확인한다. 현재 스크립트는 MySQL TCP와 **`AI_MODE=mock`**을 사용한다. 실제 AI 분석이 필요한 환경에서는 현재 설정 그대로 배포하지 않는다.
- [ ] VM 계정이 [배포 스크립트](../scripts/deploy-cloud.sh)의 `append_secret` 16개와 Firebase ADC에 접근할 수 있는지 확인한다. AI가 꺼져도 `auth-token`이 필요하다. `aws-access-key`, `aws-secret-key`, `toss-client-key`, `toss-secret-key`도 비어 있으면 안 된다.
- [ ] VM 앱 포트는 신뢰하는 프록시에서만 접근하도록 제한한다. 이전 복구용 `<인스턴스명>-previous` 컨테이너가 남아 있으면 먼저 상태를 확인한다. 새 컨테이너가 준비될 때까지 서비스가 잠시 중단될 수 있다.

## 3. 웹과 AI 호환성

**웹과 AI 패치는 백엔드 저장소에만 준비했으며 다른 두 저장소에는 적용하지 않았다.** 아래 명령은 저장소가 나란히 있을 때 백엔드 루트에서 **적용 가능 여부만** 검사한다. 각 서비스에 이미 동등한 변경이 있는지 확인한 뒤 필요한 패치를 해당 저장소의 절차에 따라 반영한다.

```bash
git -C ../Isajjim-Frontend apply --check "$PWD/docs/frontend-oauth-fragment.patch"
# 외부 AI 서버를 사용할 때만 검사한다.
git -C ../Isajjim-AI apply --check "$PWD/docs/ai-internal-token.patch"
```

- [ ] **웹을 먼저 배포한다.** [로그인 콜백 패치](frontend-oauth-fragment.patch) 또는 같은 기능을 반영해 `/oauth2/callback`에서 기존 쿼리와 새 프래그먼트(`#`)를 모두 읽고 주소에서 토큰을 지운다. 구버전 웹이 남은 동안에만 `OAUTH2_LEGACY_WEB_QUERY=true`를 임시로 허용한다. 쿼리는 로그에 남을 수 있으므로 전환 후 `false`로 복원한다. 모바일 `isajjim://oauth2/callback`은 기존 쿼리를 유지한다.
- [ ] **외부 AI 서버의 인증을 맞춘다.** `AI_MODE=server`이면 [AI 패치](ai-internal-token.patch) 또는 같은 인증 처리가 필요하다. 두 서버에 같은 32~256자 난수를 전용 `AUTH_TOKEN`으로 설정한다. 분석 요청과 콜백에 `X-Internal-Token`을 각각 하나만 보낸다. `AI_BASE_URL`과 AI의 `CALLBACK_URL_TEMPLATE`은 신뢰하는 HTTPS 주소로 설정한다. 콜백 경로는 `/api/v1/estimates/{estimateId}/callback`이다.
- [ ] **진행 중인 분석을 마친다.** 신규 분석 요청을 멈추고 기존 작업의 완료·실패를 확인한다. DB 이관을 마친 뒤 AI와 백엔드를 함께 전환한다. 구버전 콜백이 거부되면 `PROCESSING`에 남을 수 있다. `gemini`와 `mock` 모드는 외부 콜백을 거부한다. `gemini` 모드에서는 분석이 백엔드 안에서 돌기 때문에, 분석 중에 컨테이너를 바꾸면 그 견적은 10분 뒤 실패로 바뀌고 사용자가 다시 제출해야 한다.

## 4. MySQL 이관

**스키마 변경은 앱이 시작될 때 [Flyway](FLYWAY_MIGRATION_GUIDE.md)가 적용한다.** 아래 항목은 Flyway가 포함된 버전을 처음 배포할 때만 확인한다. 이후에는 배포 전 백업만 한다.

- [ ] **기존 DB**에서는 결제·환불과 다른 쓰기를 중단하고 진행 중인 요청을 마친다. 백업과 복원 가능 여부를 확인한다. Flyway는 기존 DB가 V1과 같은 상태라고 보고 이력만 남기므로, Flyway 도입 전의 SQL이 모두 반영되어 있어야 한다. [이관 SQL](https://github.com/FitTruck/Isajjim-Backend/blob/d9fa9a0/docs/mysql-upgrade.sql), [업체 앱 SQL](https://github.com/FitTruck/Isajjim-Backend/blob/d9fa9a0/docs/partner-app.sql), [알림 SQL](https://github.com/FitTruck/Isajjim-Backend/blob/d9fa9a0/docs/notification.sql), [사진 관측 SQL](https://github.com/FitTruck/Isajjim-Backend/blob/d9fa9a0/docs/photo-observations.sql) 중 반영하지 않은 변경이 있으면 먼저 적용한다. 테이블이나 컬럼이 없으면 앱이 시작되지 않는다.
- [ ] **반영하지 않은 변경만 한 번 적용한다.** MySQL DDL은 문장별로 커밋된다. 중간 실패 시 아래 조회로 반영된 항목부터 확인한다. 전체 파일을 다시 실행하지 않는다.
- [ ] **빈 DB**에는 위 SQL을 적용하지 않는다. 첫 배포에서 Flyway가 모든 테이블을 만든다. `SPRING_JPA_HIBERNATE_DDL_AUTO`는 설정하지 않고 `dev` 프로필의 `validate`를 유지한다. `local` 프로필은 Hibernate가 스키마를 갱신하므로 운영 DB에 연결하지 않는다.

변경 전후에 아래 읽기 전용 명령으로 대상과 결과를 확인한다.

```sql
SELECT DATABASE();
SHOW COLUMNS FROM credit_balances LIKE 'reserved_credits';
SHOW COLUMNS FROM credit_charge_orders LIKE 'status';
SHOW COLUMNS FROM users LIKE 'social_refresh_token';
SHOW INDEX FROM chat_message WHERE Key_name = 'idx_chat_message_room_created';
SHOW INDEX FROM chat_room WHERE Key_name = 'idx_chat_room_target';
SHOW INDEX FROM device_token WHERE Key_name = 'idx_device_token_user';
SHOW INDEX FROM estimate WHERE Key_name = 'idx_estimate_ai_status_created';
```

| 확인 대상 | 전환 가능한 상태 |
| --- | --- |
| `credit_balances.reserved_credits` | `BIGINT NOT NULL DEFAULT 0` |
| `credit_charge_orders.status` | 기존 `DONE`, `FAILED`, `READY`, `REFUNDED` 순서 뒤에 `CONFIRMING`, `REFUNDING`이 추가됨 |
| `users.social_refresh_token` | `TEXT NULL` |
| 채팅 메시지·채팅방·기기 토큰 인덱스 | `Seq_in_index` 순서로 각각 `(chat_room_id, created_date, chat_message_id)`, `(target_id, last_message_at)`, `(user_id, device_token_id)` |

## 5. 전환과 쓰기 재개

- [ ] **사전 확인을 마친 뒤 배포를 시작한다.** GitHub Actions에서는 [대상 브랜치나 태그](ONBOARDING.md#3-배포-전략)를 확인한다. Cloud Build에서는 대상 VM과 커밋 SHA를 확인한다. 외부 AI를 쓰면 이때 AI 서버도 함께 전환한다.

- [ ] **내부 준비 상태를 확인한다.** 두 배포 스크립트는 `GET /api/health`가 200일 때만 성공으로 판단한다. 애플리케이션, DB, Redis가 모두 준비되어야 한다. 각 시도는 최대 5초, 재시도 간격은 3초, 최대 30회다.
- [ ] **실제 서비스 대상을 확인한다.** Compose는 CI가 전달한 이미지 다이제스트를 사용한다. `spring-blue`는 호스트 8080, `spring-green`은 8081이다. VM은 커밋 SHA 태그와 `_PORT`를 사용한다. 아래 예시에서 포트를 새 인스턴스에 맞춘다.

```bash
app_port=8080
curl --silent --show-error --max-time 5 --output /dev/null --write-out '%{http_code}\n' \
  "http://127.0.0.1:$app_port/api/health"
```

- [ ] **공개 경로를 확인한다.** 저장소의 HTTPS Nginx를 거치면 `GET /api/health`는 404, 인증 없는 `GET /api/v1/users/me`는 401이다. VM의 별도 프록시에서도 내부 상태 경로가 공개되지 않는지 확인한다.
- [ ] **기능을 확인하고 쓰기를 재개한다.** 전용 계정으로 로그인·갱신·로그아웃, 서명과 같은 `Content-Type`의 S3 업로드, 견적 완료와 SSE 재연결, 채팅 수신을 확인한다. 결제·환불은 스테이징의 테스트 주문에서 원장에 각각 한 번만 반영되는지 확인한다.
- [ ] **전환 후 지표를 비교한다.** 유사한 트래픽에서 견적·관리자 목록의 응답 시간과 SQL 횟수, JVM 힙·RSS, 429·5xx 비율, 분석 대기 건수와 승인·환불 미확정 주문을 확인한다. [로컬 측정값](PERFORMANCE.md)은 운영 경보 임계값으로 사용하지 않는다.

## 6. 전환 중단과 복구

| 상황 | 조치 |
| --- | --- |
| 준비 상태가 503이거나 시간 초과 | 쓰기 중지를 유지하고 스키마, DB 연결, Redis 연결을 확인한다. 로컬 장애 시험에서 Redis는 약 2초, MySQL은 약 30초 뒤에 503을 반환했다. 스크립트는 5초 안에 200을 받지 못하면 해당 시도를 실패로 처리한다. |
| Compose 전환 실패 | 준비 실패 시 기존 대상이 유지된다. 실행 중인 Nginx가 새 대상을 쓰지 않으면 스크립트가 대상 파일을 복원하고 새 컨테이너를 끈다. 실제 트래픽 대상과 기존 컨테이너 상태를 다시 확인한다. 최초 설치에는 이전 대상이 없다. |
| VM 전환 실패 | 스크립트는 새 컨테이너를 제거하고 기존 컨테이너가 있으면 이름을 복원하고 시작한다. 성공 후에는 이전 컨테이너를 제거하므로 이후 복구에는 기록한 이미지와 설정이 필요하다. |
| 승인·환불 결과 불명 또는 예약 잔액 존재 | 결제 쓰기를 멈추고 [미확정 주문 조회와 재처리 기준](BACKEND_REVIEW.md#결제-대사)을 따른다. 확인 없이 예약을 해제하지 않는다. |

**앱을 복구해도 DB는 자동 복원되지 않는다.** 구버전은 새 주문 상태나 예약 잔액을 해석하지 못한다. 전환 후 쓰기가 있었다면 DB와 결제사 내역을 먼저 대조하고 데이터 호환성을 확인한 뒤 복구 버전을 결정한다.
