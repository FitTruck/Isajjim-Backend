# 사진별 관측과 수량

## 저장 규칙

한 견적 안에서 실물 한 개가 `furniture` 한 행을 갖는다. 같은 이름의 가구라도 행과 치수를 분리한다. 콜백의 `object_id`는 해당 견적에서만 쓰는 키다. 사진 ID는 해당 견적에 포함되어야 하고, 모든 사진의 결과가 정확히 한 번씩 도착해야 한다. 기존 키가 없는 응답에서는 탐지 한 건을 실물 한 개로 취급한다.

같은 키의 관측 중 `ORIGINAL`은 하나다. 동일 사진의 두 물건이 같은 키를 갖거나 서로 다른 종류를 한 키로 합치면 트랜잭션을 취소한다. 조명은 겹치는 장면에서 `LAMP`와 `TABLE_LAMP`가 서로 바뀔 수 있다. 관측마다 `detectedLabel`에 원래 분류를 보존하고 대표 관측의 분류를 물건에 쓴다. 여러 사진에 보였다는 이유로 개수를 늘리지 않는다.

- `MEASURED`에는 양수인 가로·깊이·높이(mm)가 모두 있다.
- `UNMEASURED`의 운반 치수는 비워 둔다. 관측에서 받은 원래 값과 위치는 남긴다.
- `ESTIMATED`는 의류 포장량이다. `clothing.model`, `dan5`와 선택적인 `post5`를 저장한다. 실측 무게는 포함하지 않는다.

측정이나 추정에 성공한 관측 중 탐지 신뢰도가 가장 높은 사진을 대표로 정한다. 동점이면 사진 ID가 작은 쪽을 쓴다. 모든 측정이 실패했어도 물건은 남긴다.

## 고정 시설물

새 견적에서 같은 실물의 관측을 합친 뒤 [품목 분류](../src/main/java/kr/co/isajjim/domains/furniture/domain/constant/FurnitureLabel.java)에 따라 초기 수량을 정한다. 욕조, 변기, 세면대, 싱크대, 주방 싱크대, 온수기, 벽난로는 측정 여부와 관계없이 0개로 시작한다. 세탁기, 선반, 에어컨처럼 옮길 수 있는 품목은 1개로 시작한다. 제외된 시설물의 사진별 위치와 치수도 보존한다.

상세와 목록 응답의 `fixedFixture`는 품목의 고정 시설물 분류를 나타낸다. 견적에는 `quantity`가 양수인 짐만 포함한다. 사용자가 세면대를 1개로 변경하면 `fixedFixture`는 계속 `true`이고 1개를 싣는다. 기존 견적과 사용자가 수정한 수량은 조회할 때 그대로 유지한다.

## 조회와 수정

상세 조회와 목록 조회 모두 대표 사진의 `furnitureList`에만 물건을 넣는다. 다른 사진의 표시는 `evidence.observations`에서 해당 `imageId`의 `centerX`, `centerY`를 사용한다. 첫 관측이 대표값이다. `bboxXyxy`는 EXIF 방향을 적용한 원본의 픽셀 좌표다.

수량을 바꾸는 요청은 기존 `PATCH /api/v1/estimates/{id}/furniture`를 쓴다. 어느 사진에서 수정하든 같은 `furnitureId`가 대상이다. 예전 견적은 `evidence`가 비어 있으며 이미 합쳐진 가구의 원래 치수는 복원할 수 없다.

## 적용 순서

1. 기존 MySQL 8 스키마에는 [변경 SQL](https://github.com/FitTruck/Isajjim-Backend/blob/d9fa9a0/docs/photo-observations.sql)을 적용한다. `furniture.evidence`는 nullable TEXT다. `label`이 ENUM이면 기존 순서와 NULL 허용 여부, 기본값, 문자 집합, 정렬 규칙과 주석을 보존하고 `CLOTHING`을 끝에 추가한다. VARCHAR는 그대로 둔다. MySQL DDL은 자동 커밋된다.
2. 새 필드를 받는 백엔드와 사진별 기록을 표시하는 앱을 먼저 적용한다. 구형 AI의 콜백도 처리할 수 있다.
3. AI에 사진 연결 기능을 적용한다. 의류 기능은 앱이 해당 추정량을 지원할 때만 선택적으로 켠다. 모델 파일은 서버 저장소에 포함하지 않는다.

다음 테스트는 가구의 개별 치수와 수량, 대표 사진 선택, 잘못된 키, 기존 콜백 형식과 목록 조회를 검증한다.

```sh
./gradlew test --tests '*EstimateAnalysisTest' --tests '*ReadQueryTest' --tests '*IsajjimApplicationTests'
```
