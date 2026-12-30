# 백엔드 성능 변경 사항

기준 커밋은 `be80050`이다. 2026-12-16(UTC)에 같은 합성 데이터로 변경 전후를 비교했다. 배포 절차는 [배포 전 필수 사항](RUNBOOK.md)에서 확인한다.

**사용자 견적 32건을 조회하고 JSON을 만드는 시간은 138.89ms에서 18.70ms로 86.5% 줄었다.** 이때 요청을 처리한 스레드의 메모리 할당량은 59.6% 줄었다. 프로세스 전체 상주 메모리(RSS)의 감소는 확인되지 않았다.

## 조회 성능

각 값은 변경 전 → 변경 후 순서다. 시간은 서비스 호출부터 JSON 생성까지 측정했다. 인증, HTTP 전송, 모바일 네트워크 시간은 제외했다.

| 조회 대상 | SQL 횟수 | 처리 시간 중앙값 | 시간 감소율 | 요청 스레드 할당량 | JSON 크기 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 사용자 견적 | 257 → 4 | 138.89 → 18.70 ms | 86.5% | 8.49 → 3.43 MB | 134,801 → 77,578 B |
| 관리자 견적 | 51 → 2 | 21.49 → 3.66 ms | 83.0% | 1.22 → 0.24 MB | 8,136 → 6,278 B |
| 파트너 잔액 | 34 → 2 | 39.60 → 3.63 ms | 90.8% | 1.52 → 0.09 MB | 4,076 → 2,894 B |
| 크레딧 거래 내역 | 35 → 2 | 17.42 → 3.80 ms | 78.2% | 0.95 → 0.21 MB | 10,160 → 7,633 B |

### 조회 방식 변경

| GET 경로 | 변경 내용 |
| --- | --- |
| `/api/v1/estimates` | [견적과 출발·도착 주소](../src/main/java/kr/co/isajjim/domains/estimate/persistence/repository/EstimateRepository.java)를 한 번에 읽는다. 사진·가구·품목은 응답에 필요한 필드만 각각 한 번씩 읽고 [ID로 묶는다](../src/main/java/kr/co/isajjim/domains/estimate/domain/service/EstimateService.java). 빈 목록이면 첫 조회에서 끝난다. |
| `/api/v1/admin/estimates` | 견적과 사용자를 조인해 [목록 응답](../src/main/java/kr/co/isajjim/domains/estimate/application/response/AdminEstimateResponse.java)을 바로 만든다. 각 견적의 상세 정보와 사진을 별도로 불러오지 않는다. |
| `/api/v1/admin/credits/balances` | [승인된 파트너와 잔액](../src/main/java/kr/co/isajjim/domains/credit/persistence/repository/CreditBalanceRepository.java)을 함께 읽는다. 총잔액에서 환불 예약분을 빼서 사용 가능 잔액을 구한다. 잔액 행이 없으면 0을 반환한다. |
| `/api/v1/admin/credits/transactions` | [거래와 사용자](../src/main/java/kr/co/isajjim/domains/credit/persistence/repository/CreditTransactionRepository.java)를 함께 읽고 검색어가 있으면 `EXISTS`로 파트너 조건을 확인한다. |

관리자 목록의 2회는 페이지 데이터와 전체 건수 조회를 합한 값이다. 사용자 견적은 기존 응답 형식을 유지해 한 사용자의 전체 목록을 반환한다. SQL 횟수가 일정해도 견적·사진 수에 따라 응답 크기와 메모리 사용량은 늘어난다. JSON 크기 감소에는 [들여쓰기 제거](../src/main/java/kr/co/isajjim/global/config/jackson/JacksonConfig.java)도 반영됐다.

## 서버 기동과 메모리

| 항목 | 변경 전 | 변경 후 | 해석 |
| --- | ---: | ---: | --- |
| 실행 JAR | 154.5 MiB | 107.0 MiB | 미사용 모듈과 Cloud SQL 소켓 팩터리를 제외했다. |
| Spring 기동 시간 | 8.20초 | 7.59초 | Spring 기동 로그 기준이다. 배포 전환은 내부 준비 상태로 판단한다. |
| GC 직후 사용 힙 | 54.0 MiB | 51.2 MiB | 같은 요청을 보낸 뒤 강제 GC를 실행한 시점이다. |
| 같은 시점의 RSS | 421.7 MiB | 427.9 MiB | 중앙값은 6.2 MiB 증가했다. 실행별 변동이 커서 컨테이너 메모리 한도를 낮출 근거로 쓰기 어렵다. |

- [기본 빌드](../build.gradle)에서 미사용 Redisson, Firebase Storage·Firestore, AWS 비동기 HTTP 전송 모듈과 사용하지 않는 Cloud SQL 소켓 팩터리를 제외했다.
- [dev 프로필](../src/main/resources/application-dev.yml)은 [Spring Data의 지연 초기화](https://docs.spring.io/spring-data/jpa/reference/repositories/create-instances.html)를 사용해 JPA와 다른 빈을 병렬로 준비한다. [S3 삭제 클라이언트](../src/main/java/kr/co/isajjim/global/config/s3/S3Config.java)는 처음 사용할 때 생성한다.
- [분석과 알림 작업](../src/main/java/kr/co/isajjim/global/config/async/AsyncConfig.java)을 분리했다. 최대 스레드 수와 대기열 크기는 분석 12개·64건, 알림 8개·128건이다. AI 요청과 결제사 응답을 기다리는 동안 DB 잠금을 유지하지 않는다. 이 변경의 동시 처리량은 별도로 측정하지 않았다.
- [채팅과 기기 토큰 인덱스 3개](https://github.com/FitTruck/Isajjim-Backend/blob/d9fa9a0/docs/mysql-upgrade.sql)를 추가했다. 인덱스에 따른 채팅·푸시 성능 변화는 따로 측정하지 않았다.

## 측정 방법과 재현

[조회 측정값 24건](measurements.csv)과 [기동·메모리 측정값 6건](startup-measurements.csv)에서 `before`는 `be80050`, `after`는 이번 변경이다. 기동 시간과 메모리는 각 버전을 세 번 실행한 중앙값이다. 조회 표는 각 실행의 중앙값 세 개에서 다시 중앙값을 구했다.

- **조회 환경**은 macOS arm64, Temurin 17.0.21.1, 로컬 MySQL 8.4.13 TCP, JVM 힙 256~512 MiB, CPU 3개다. 변경 전후를 번갈아 새 JVM에서 실행했다. 매 실행마다 15회 예열하고 31회 측정한 중앙값을 구했다.
- **표본**은 사용자 한 명의 견적 32건이다. 견적당 주소 2개, 사진 4장, 사진당 가구 4개, 견적당 품목 1개를 넣었다. 파트너 32명에게 각각 견적·잔액·거래를 추가했다. 관리자 조회는 첫 페이지 32건이며 거래 검색어는 `company`다.
- **측정 단위**는 Hibernate의 준비 문장 수, `System.nanoTime`으로 잰 시간, `ThreadMXBean`의 해당 스레드 할당 바이트 증가량이다. 매회 영속성 컨텍스트와 통계를 초기화했다. 감소율은 반올림 전 값으로 계산했다. 1 MB는 1,000,000바이트, 1 MiB는 1,048,576바이트다.
- **기동 측정**에는 `-Xms128m -Xmx384m -XX:ActiveProcessorCount=2`를 사용했다. 인증 없는 내 정보 요청과 관리자 정적 페이지 요청을 각 15회 보낸 뒤 `jcmd GC.run`, `GC.heap_info`, `ps`로 측정했다. RSS 범위는 변경 전 415~433 MiB, 변경 후 393~505 MiB였다.

저장소 루트에서 [조회 회귀 테스트](../src/test/java/kr/co/isajjim/ReadQueryTest.java)를 실행한다. 기본 DB는 H2다. SQL 상한은 사용자 견적 4회, 관리자 목록별 2회다. 별도 사례에서는 견적 66건과 사진 130장을 조회해 SQL 4회와 상세 응답 일치를 검사한다.

```bash
ISAJJIM_BENCHMARK=true ./gradlew test --tests '*ReadQueryTest' --rerun-tasks
grep 'MEASURE ' build/test-results/test/TEST-kr.co.isajjim.ReadQueryTest.xml
```

`MEASURE`의 `us`는 마이크로초, `bytes`는 스레드 할당량, `json`은 응답 크기다. 시간은 로컬 비교에만 쓴다. MySQL로 비교할 때는 [테스트 DB 설정](CONTRIB.md#테스트-데이터베이스)을 따른다.
