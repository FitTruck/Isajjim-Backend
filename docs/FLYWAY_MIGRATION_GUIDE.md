# Flyway 마이그레이션 작성 가이드

테이블, 컬럼, 인덱스, 제약, enum 값이 바뀌는 PR에는 마이그레이션 SQL을 함께 작성합니다. 배포할 때 앱이 시작되면서 아직 적용하지 않은 SQL을 자동으로 적용합니다.

| 프로필 | `ddl-auto` | Flyway | 스키마를 바꾸는 주체 |
| --- | --- | --- | --- |
| `local` | `update` | 꺼짐 | Hibernate |
| `test`(H2) | `create-drop` | 꺼짐 | Hibernate |
| `dev`(배포) | `validate` | 켜짐 | Flyway |

## 작성 규칙

- 위치와 이름은 `src/main/resources/db/migration/V{번호}__{설명}.sql`입니다. 예: `V2__add_user_phone.sql`
- 번호는 `dev`의 마지막 번호에 1을 더합니다. 다른 PR과 겹칠 수 있으므로 병합 직전에 다시 확인합니다.
- 파일 하나에는 하나의 변경만 작성합니다.
- `dev`에 병합한 파일은 수정하지 않습니다. (체크섬이 달라져 앱이 시작되지 않음) 잘못된 부분은 새 버전으로 추가 작성하여 변경합니다.
- 이전 버전의 앱도 동작하게 작성합니다. 배포할 때 두 버전이 잠시 함께 실행됩니다. 새 `NOT NULL` 컬럼에는 기본값을 주고, 컬럼 삭제와 이름 변경은 그 컬럼을 쓰지 않는 버전을 배포한 다음 PR에서 합니다.
- enum 값은 기존 목록의 끝에 추가합니다. 먼저 배포 DB에서 `SHOW CREATE TABLE`로 현재 순서를 확인합니다.

```sql
ALTER TABLE users
    ADD COLUMN phone VARCHAR(20) NULL;
```

## 작성 후 확인

자동 테스트는 마이그레이션을 실행하지 않습니다. 병합 전에 비어 있는 별도의 MySQL 8.4 DB에 연결하고 다음 환경 변수로 앱을 실행합니다.

```bash
SPRING_FLYWAY_ENABLED=true
SPRING_JPA_HIBERNATE_DDL_AUTO=validate
```

앱이 시작되면 모든 마이그레이션이 적용되고 엔티티와 맞는 상태입니다. `validate`는 테이블과 컬럼의 누락, 타입 불일치만 찾습니다. 인덱스, FK, 기본값은 직접 확인합니다.

## V1과 기존 DB

`V1__init.sql`은 Flyway 도입 시점의 스키마입니다. 빈 DB에서만 실행됩니다. 이미 테이블이 있는 DB에서는 실행하지 않고 `flyway_schema_history`에 버전 1로만 기록합니다. 따라서 기존 DB의 제약 이름은 V1과 다를 수 있습니다. 제약이나 인덱스를 지우기 전에 `SHOW CREATE TABLE`로 실제 이름을 확인합니다.

## 배포 중 실패했을 때

1. 이력에서 실패한 버전을 찾습니다. `SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;`
2. 그 파일에서 이미 반영된 문장을 직접 되돌립니다.
3. `success`가 0인 행을 삭제하고, SQL을 고쳐 다시 배포합니다. 이 파일은 아직 적용에 성공한 적이 없으므로 수정해도 됩니다.
