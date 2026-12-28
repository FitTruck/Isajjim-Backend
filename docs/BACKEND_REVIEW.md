# 백엔드 보안 점검과 성능 측정

기준은 `be80050`, 점검일은 2026-12-16(UTC)이다. 로컬 MySQL과 Redis에는 합성 데이터만 넣었다. 운영 DB, 클라우드 리소스, 외부 결제와 푸시 발송은 변경하지 않았다.

## 배포 순서

[배포 전 필수 사항](RUNBOOK.md)에서 환경별 설정과 중단 조건을 확인한다. 웹·AI 호환성 확인 → 쓰기 중지와 DB 백업 → 스키마 이관 → 서비스 전환 → 기능 확인과 쓰기 재개 순으로 진행한다. 기존 사용자는 한 번 다시 로그인해야 한다.

## 요청 처리와 보호 범위

| 흐름 | 처리 방식 |
| --- | --- |
| 로그인과 권한 | 브라우저는 3분짜리 일회용 Redis 기록과 Secure·HttpOnly 쿠키로 로그인 요청, state, 반환 주소를 연결한다. 앱의 Google·Kakao 토큰은 서명, 발급자, 대상, 만료, 계정 ID를 검증한다. Naver는 사용자 정보 응답을 확인한다. 약관 동의 전에는 일반 기능에 접근할 수 없다. HTTP 요청은 Redis의 세션과 DB의 현재 권한·상태를 확인한다. 갱신 토큰은 원자적으로 한 번만 교체한다. |
| 업로드와 견적 | 서버가 용도와 사용자별로 S3 키를 만들고 이미지 형식에 맞는 Content-Type을 서명한다. 유효 시간은 2분이다. 견적당 사진은 최대 20장이다. 견적 커밋 후 별도 작업자가 분석을 요청한다. 콜백은 해당 견적의 사진과 일치할 때만 결과를 한 번 저장한다. 소유자에게만 완료 또는 실패를 SSE로 알린다. |
| 채팅과 푸시 | STOMP 연결 시 인증한다. 본인의 알림과 참여한 채팅방만 구독할 수 있다. 만료·로그아웃 뒤에는 송수신을 차단한다. 메시지 저장 후 푸시를 별도 처리한다. 기기 토큰은 사용자별로 관리하고 FCM이 등록 해제를 확인한 토큰만 삭제한다. |
| 파트너와 결제 | 관리자의 승인·거절과 파트너 권한을 함께 변경한다. 충전은 주문 소유자·금액·결제 키와 결제사 응답을 대조한 뒤 원장에 한 번 반영한다. 환불은 먼저 사용 가능 잔액에서 해당 크레딧을 예약한다. 외부 응답을 기다리는 동안 DB 잠금을 유지하지 않는다. |
| 관리자와 배포 | 관리자 API는 서버 권한으로 보호한다. 웹 화면은 세션 저장소를 쓰고 외부 입력을 이스케이프한다. Nginx 접근 로그에서 쿼리와 Referer를 제외했다. DB·Redis와 애플리케이션 준비 상태가 확인돼야 트래픽을 전환한다. |

검증 기준으로 [JWT 보안 권고](https://datatracker.ietf.org/doc/html/rfc8725), [OAuth URL 노출 위험](https://www.rfc-editor.org/rfc/rfc9700.html#section-4.3), [URI 프래그먼트 전송 규칙](https://developer.mozilla.org/en-US/docs/Web/URI/Reference/Fragment), [Spring STOMP 인증](https://docs.spring.io/spring-framework/reference/web/websocket/stomp/authentication-token-based.html)을 참고했다. 프래그먼트도 브라우저 스크립트와 방문 기록에는 노출될 수 있어 콜백에서 토큰을 읽은 직후 주소를 정리해야 한다.

## 운영 한도와 복구

- 세션은 계정당 기본 32개까지 유지한다. 한도를 넘으면 만료가 가장 가까운 기존 세션을 정리한다. 로그인 만료는 401, 세션 저장소 장애는 503이다. `LIMITS_SESSIONS_PER_USER`로 상한을 조절한다. 이전 버전의 Redis 키는 인증에 쓰지 않는다.
- 사용자별 60초 한도는 분석 사진 100장, 업로드 URL 200개, 대화 요약 10건이다. 인스턴스당 동시 요약은 기본 8건이다. 초과 시 429를 반환한다. [Nginx의 요청 제한](https://nginx.org/en/docs/http/ngx_http_limit_req_module.html)도 로그인·재발급 경로에 적용했다. 프록시 앞에 다른 로드 밸런서가 있다면 신뢰하는 프록시의 실제 IP 설정을 확인한다.
- 일반 HTTP 본문은 128KiB, AI 콜백은 2MiB로 제한한다. SSE는 견적당 8개, 10분이다. STOMP는 연결당 구독 64개, 메시지 16KiB다. 분석 작업자와 알림 작업자의 최대 스레드 수는 각각 12개와 8개, 대기열은 64개와 128개다. [Gemini HTTP 옵션](https://googleapis.github.io/java-genai/javadoc/com/google/genai/types/HttpOptions.html)과 외부 클라이언트의 대기 시간을 제한했다.

### 결제 대사

> 이 절은 제거된 크레딧 충전 기능의 기록이다. 남은 주문을 정리할 때만 참고한다. 이사 비용 결제는 `PaymentScheduler`가 자동으로 확인한다.

결제사 응답을 확인하지 못하면 `CREDIT-005` 또는 `CREDIT-007`과 HTTP 502를 반환한다. 주문은 `CONFIRMING` 또는 `REFUNDING`에 남는다. 환불 결과가 확정될 때까지 해당 크레딧은 예약 상태다.

1. 아래 주문을 [Toss 결제 내역](https://docs.tosspayments.com/reference) 및 크레딧 원장과 대조한다.
2. 재시도가 필요하면 승인은 기존 주문·금액·결제 키, 환불은 기존 주문·사유를 그대로 사용한다. [멱등 키](https://docs.tosspayments.com/reference/using-api/authorization)는 작업별로 고정된다.
3. 자동 대사와 예약 자동 해제는 없다. 대사 전에 잔액 또는 주문 상태를 직접 변경하지 않는다.

```sql
SELECT order_id, status, amount, credit_amount, updated_at
FROM credit_charge_orders
WHERE status IN ('CONFIRMING', 'REFUNDING')
ORDER BY updated_at;

SELECT COUNT(*) AS balances_with_reservations
FROM credit_balances
WHERE reserved_credits <> 0;
```

구버전으로 되돌리기 전에는 [전환 중단과 복구](RUNBOOK.md#6-전환-중단과-복구) 기준을 확인한다.

## 측정 결과

### MySQL 조회와 JSON 직렬화

견적 32건의 SQL 횟수는 257회에서 4회로, 요청 스레드 할당량은 8.49 MB에서 3.43 MB로 줄었다. [경로별 변경 내용과 측정 결과](PERFORMANCE.md#조회-성능)에서 관리자 견적, 파트너 잔액, 거래 내역도 확인할 수 있다.

### 서버 기동과 메모리

[기동·메모리 측정](PERFORMANCE.md#서버-기동과-메모리)에서 GC 직후 사용 힙은 줄었지만 프로세스 전체 RSS 감소는 확인되지 않았다.

## 검증과 재현

- Spring Boot를 3.5.9에서 4.1.3으로 올리고 Java 17을 유지했다. 업그레이드 판단에는 [Spring의 보안 공지](https://spring.io/security/cve-2026-47890), [Java와 Gradle 지원 범위](https://docs.spring.io/spring-boot/4.1/system-requirements.html), [Guava 보안 공지](https://github.com/advisories/GHSA-xxph-c9ww-hj94)를 참고했다. 미사용 Redisson, Firebase의 Storage·Firestore 의존성, AWS의 비동기 HTTP 전송 모듈을 기본 JAR에서 제외했다.
- OSV-Scanner 2.7.1과 같은 날 내려받은 Maven DB를 사용해 버전이 일치하는 고유 공지 ID 수를 비교했다. 실행 의존성은 280개 중 30개 모듈에서 114건이었고, 변경 후 212개 모듈에서 0건이었다. JAR에 들어간 라이브러리만 추리면 268개 중 29개 모듈에서 113건이었고, 변경 후 198개 모듈에서 0건이었다. Cloud SQL 옵션도 246개 포함 모듈에서 0건이었다. 실제로 악용할 수 있는 취약점 개수와는 구별해야 하며 OS·컨테이너 이미지나 미공개 취약점은 이 검사에 포함되지 않는다.
- H2와 스키마를 이관한 MySQL 각각에서 전용 Redis 7.4.12를 연결해 테스트 105개를 모두 통과했다. 별도 Redis가 없으면 해당 통합 테스트를 건너뛴다. MySQL 실행의 JaCoCo 라인 커버리지는 2,021/2,435줄(83.0%)이다. 이전 코드로 생성한 암호문의 복호화, 콜백 재사용 차단, 16개 동시 갱신 중 1개 성공, 타인 견적·채팅 차단, 중복 승인·환불, S3 URL 서명, 로컬 OAuth 제공자 세 곳을 검증했다.
- 내부 준비 상태는 Redis 중단 후 약 2초 만에 503을 반환했고 Redis를 복구하자 앱 재시작 없이 200으로 돌아왔다. MySQL 중단 시 DB 연결 풀의 대기 시간 때문에 503까지 약 30초 걸렸다. [전환 스크립트](../scripts/deploy.sh)는 5초가 지나면 해당 시도를 실패로 보고 재시도한다. 두 장애 모두 응답 본문에 내부 정보가 없었다.
- 로컬 실행 JAR과 HTTPS Nginx를 연동하고 Chromium에서 관리자 화면 6개를 검증했다. Compose 설정, 셸과 GitHub Actions 문법, 모의 배포 전환·복구도 검사했다. 같은 입력의 클린 빌드 두 번에서 JAR SHA-256이 일치했다. AI 호환 패치는 별도 복사본에서 외부 연동을 대체한 테스트 16개를 통과했다. 웹 패치는 프래그먼트·쿼리·모바일 콜백으로 확인했다.

```bash
# OSV의 Maven 데이터베이스가 로컬에 준비된 경우
./gradlew -I gradle/runtime-inventory.gradle runtimeInventory
osv-scanner scan source --offline -L build/reports/dependencies/runtime/gradle.lockfile
osv-scanner scan source --offline -L build/reports/dependencies/packaged/gradle.lockfile
```

[빌드와 테스트](CONTRIB.md#빌드와-테스트) 및 [성능 재현 절차](PERFORMANCE.md#측정-방법과-재현)를 함께 참고한다. [목록 생성 스크립트](../gradle/runtime-inventory.gradle)는 기본 빌드에 포함되지 않으며 프로젝트 잠금 파일을 변경하지 않는다.

## 운영에서 추가로 확인할 사항

- 실제 Docker 데몬, 클라우드 배포와 외부 계정은 사용하지 않았다. 실제 소셜 로그인, S3 PUT과 객체 삭제, GPU 분석, Gemini, FCM, Toss는 스테이징에서 각 공급자의 테스트 설정으로 확인한다. iOS 앱의 Expo 푸시 토큰과 백엔드 FCM 토큰 간 호환성도 별도 확인이 필요하다.
- S3 서명은 전송한 파일의 실제 내용·크기까지 검증하지 않는다. 저장소 정책과 업로드 후 검사를 확인한다. 기존 프로필 이미지의 소유자를 증명할 수 없으면 연결만 해제한다.
- SSE와 STOMP 구독은 인스턴스 메모리에 있다. 여러 인스턴스나 배포 전환 중에는 연결을 다시 열고 견적 상세 상태를 재조회한다. 외부 분석이 접수된 뒤 콜백이 영구 누락되면 `PROCESSING`이 남을 수 있다. SSE 연결 종료는 분석 작업의 취소가 아니다.
- 탈퇴 시 거래·파트너 등 참조 무결성 제약이 남아 있으면 삭제를 확정하지 않는다. 실제 데이터 보존 정책과 계정 정리 절차는 운영자가 확인한다.
