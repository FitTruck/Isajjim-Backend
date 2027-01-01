# 업체 앱 백엔드 안내

업체 앱은 고객 앱과 같은 백엔드를 쓴다. 요청·응답의 전체 필드는 Swagger의 `Partner Quote`, `Partner Service Info`, `Partner Settlement`, `Quote Request`, `Moving Payment`를 본다.

## 업체 앱 화면과 API

| 화면 | API |
| --- | --- |
| 업체 신청·심사 상태 | `GET·PATCH·DELETE /api/v1/partner-applications/me`, `POST /api/v1/partner-applications` |
| 지역·트럭·쉬는 날 수정 | `PUT /api/v1/partner/service-info` |
| 이사 규모 수정 | `PUT /api/v1/partner/service-info/moving-scales` |
| 받은 요청·보낸 견적·완료 목록 | `GET /api/v1/partner/quote-requests?status=` |
| 예약 일정 | `GET /api/v1/partner/schedule?from=&to=` |
| 요청 상세 | `GET /api/v1/partner/quote-requests/{id}` |
| 견적 보내기·수정, 거두기 | `PUT·DELETE /api/v1/partner/quote-requests/{id}/quote` |
| 요청 거절 | `POST /api/v1/partner/quote-requests/{id}/decline` |
| 금액 변경 요청 | `PUT /api/v1/partner/quote-requests/{id}/price-change` |
| 이사 완료 확인 요청 | `POST /api/v1/partner/quote-requests/{id}/completion-request` |
| 정산 내역 | `GET /api/v1/partner/settlements?status=` |
| 정산 계좌 | `GET·PUT /api/v1/partner/settlement-account` |
| 예약 취소 | `POST /api/v1/partner/quote-requests/{id}/cancel` |
| 채팅 목록 | `GET /api/v1/chat/rooms?role=PARTNER` |
| 고객과 채팅 | `POST /api/v1/chat/rooms`에 견적을 보낸 뒤 받는 `customerId`를 `targetId`로 전달 |

`/api/v1/partner/**`는 승인된 업체만 쓸 수 있다.

## 고객 앱 화면과 API

| 화면 | API |
| --- | --- |
| 업체에 견적 요청 | `POST /api/v1/estimates/{estimateId}/quote-requests` |
| 요청 목록, 견적 비교 | `GET /api/v1/quote-requests`, `GET /api/v1/quote-requests/{id}` |
| 업체 선택 | `POST /api/v1/quote-requests/{id}/select` |
| 이사 비용 결제 | `POST /api/v1/quote-requests/{id}/payments`, 이어서 `.../payments/confirm` |
| 금액 변경에 답하기 | `POST /api/v1/quote-requests/{id}/price-change/answer` |
| 업체와 채팅 | `POST /api/v1/chat/rooms`에 견적의 `partnerId`를 `targetId`로 전달 |
| 취소, 이사 완료 | `POST /api/v1/quote-requests/{id}/cancel`(화면에서 본 상태를 `expectedStatus`로 보내면 그사이 바뀐 요청은 취소하지 않고 `QUOTE-008`), `POST /api/v1/quote-requests/{id}/complete` |

관리자는 `GET /api/v1/admin/settlements`로 정산할 내역과 계좌를 보고, `POST /api/v1/admin/settlements/{id}/paid`로 지급 완료를 표시한다. 고객이 완료를 누르지 않거나 업체가 오지 않은 예약은 `POST /api/v1/admin/quote-requests/{id}/complete` 또는 `/cancel`로 처리한다.

## 업체별 진행 상태

| 상태 | 뜻 |
| --- | --- |
| `RECEIVED` | 요청을 받음. `canSendQuote`가 `true`일 때 견적 가능 |
| `SENT` | 견적을 보내고 고객의 선택을 기다림 |
| `DECLINED` | 업체가 거절함. 기한 안에는 다시 견적을 보낼 수 있음 |
| `SELECTED` | 예약됨 |
| `COMPLETED` | 고객이 이사 완료를 확인함 |
| `CLOSED` | 다른 업체가 선택됐거나 예약 전에 요청이 취소됨 |
| `CANCELED` | 예약된 뒤 취소됨 |

## 정책

- 승인된 업체는 이사 규모를 직접 바꿀 수 있다. 단, 가정 이사(`FAMILY`)는 허가 확인이 필요해 새로 추가할 수 없고(`PARTNER-005`), 관리자가 `PUT /api/v1/admin/partner-applications/{id}/moving-scales`로 추가한다.
- 규모, 출발 지역, 보유 트럭이 맞고 그날 쉬거나 예약이 없는 업체를 최대 20곳 고른다. 트럭은 적재량 합이 아니라 견적에 나온 크기 이상을 대수만큼 가졌는지 본다. 도착 지역도 다니는 업체, 출발지와 같은 시·군·구 업체, 최근 7일간 요청을 적게 받은 업체 순이다.
- 적재량 합이 2톤 이하면 소형 이사, 넘으면 가정 이사다.
- 견적은 이사 이틀 전까지 요청할 수 있고, 요청한 뒤 24시간 동안 최대 5개 받는다. 견적을 보낸 업체가 그날 다른 이사를 예약하면 그 견적은 고를 수 없고(`dayBooked`) 5개에도 세지 않는다. 기한이 지나도 고객은 받은 견적을 고를 수 있다.
- 요청한 뒤에는 고객이 견적서를 수정할 수 없다. 취소하면 수정하고 다시 요청할 수 있으며, 하루 10번까지다.
- 정확한 주소와 업체 연락처는 예약된 동안만 서로에게 보인다. 고객 이름도 예약 뒤 공개하지만, 그 전에 채팅방을 열면 채팅에 표시된다.
- 업체는 하루에 한 건만 예약된다. 당일에 마친 이사도 그날의 한 건으로 센다. 그날 예약이 생기면 이미 받은 요청에도 견적을 보내거나 고칠 수 없고(`dayBooked`, `QUOTE-017`), 고객도 그 업체를 고를 수 없다(`QUOTE-014`).
- 매주 쉬는 요일은 `availableDays`에서 빠진 요일이고, 임시 휴무일은 `closedDates`다. 생략하면 저장된 값을 유지한다. 쉬는 날은 예약이 있는 날과 같이 다루며 업체에는 `dayClosed`, `QUOTE-018`로 구분해 알린다. 예약된 날은 임시 휴무일로 지정할 수 없고(`PARTNER-006`), 쉬는 요일을 바꿔도 예약은 유지된다.
- 요청을 받은 뒤 트럭을 줄여 조건에 모자라면 견적을 보낼 수 없다(`shortOfTrucks`, `QUOTE-019`).
- 업체가 견적을 거두거나 탈퇴하거나 승인이 취소되면(`QUOTE_WITHDRAWN`), 그날 예약이 생기거나 쉬는 날로 바꾸거나 트럭을 줄여 견적을 고를 수 없게 되면(`QUOTE_UNAVAILABLE`) 고객에게 알린다.
- 앱 결제가 켜져 있으면 예약한 뒤 24시간과 이사 전날 18시 중 빠른 때까지 첫 결제를 마쳐야 한다. 최소 2시간을 주고, 이사 당일로 넘어가는 기한은 두지 않는다. 마감 3시간 전에 알리고(`PAYMENT_DUE_SOON`), 기한이 지나면 예약을 취소해 업체 일정을 비운다. 결제 결과를 기다리는 중이거나 이사 당일이 됐으면 취소하지 않는다. 서버가 멈췄거나 앱 결제가 꺼져 있어 미리 알리지 못했으면 알린 때부터 2시간을 새로 준다. 금액이 올라 남은 차액에는 기한을 두지 않는다.
- 앱 결제가 켜져 있으면 업체가 완료를 요청하고 3일 동안 고객의 답이 없을 때 이사를 자동으로 완료한다(`AUTO_COMPLETED`). 그동안 하루에 한 번 고객에게 알린다. 업체가 다시 요청해도 미뤄지지 않고, 완료 요청보다 늦게 결제를 마쳤으면 결제한 때부터 3일을 센다. 답하지 않은 금액 변경 제안은 인하면 적용해 차액을 환불하고, 인상이면 적용하지 않는다. 결제를 마치지 않은 이사는 자동으로 완료하지 않는다.
- 고객이 문제를 알리면(`POST /api/v1/quote-requests/{id}/issue`) 자동 완료를 멈춘다. 관리자는 `GET /api/v1/admin/quote-requests/issues`에서 확인하고 완료하거나 취소한다.
- 업체 승인이 취소되면 이사 전날까지의 예약도 취소되고 고객에게 알린다.
- 예약 뒤 금액은 고객이 동의해야 바뀐다.
- 예약된 이사가 있으면 고객도 업체도 탈퇴할 수 없다.

## 채팅

| 할 일 | 방법 |
| --- | --- |
| 방 하나 조회 | `GET /api/v1/chat/rooms/{roomId}` |
| 이전 메시지, 읽음 처리 | `GET /api/v1/chat/rooms/{roomId}/messages`, `PUT /api/v1/chat/rooms/{roomId}/read` |
| 실시간 연결 | `/ws/chat`에 STOMP로 연결. `CONNECT`의 `Authorization` 헤더에 `Bearer` 토큰 |
| 메시지 보내기 | `/pub/chat/rooms/{roomId}/messages`로 `{"content": "...", "type": "TEXT"}` 전송 |
| 메시지 받기 | `/sub/chat/rooms/{roomId}` 구독 |
| 목록 갱신 받기 | `/sub/user/{내 유저 ID}` 구독. 두 역할의 방이 함께 오므로 `myRole`이 `PARTNER`인 것만 쓴다 |
| 차단, 해제 | `PUT·DELETE /api/v1/chat/rooms/{roomId}/block` |
| 신고 | `POST /api/v1/chat/rooms/{roomId}/reports` |
| 사진 보내기 | 고객 앱과 같이 `chat` 폴더에 올린 뒤 그 URL을 `content`에, `type`은 `IMAGE`로 전송 |

- 업체는 견적을 보낸 고객에게만 먼저 채팅할 수 있다(`CHAT-003`). 고객은 업체에 언제든 문의할 수 있고, 업체는 그 방에서 답할 수 있다.
- 고객에게는 업체 계정의 이름 대신 업체명이 보인다.
- 방의 `quote`는 두 사람 사이의 견적이다. 예약된 견적을 먼저 보여주고, 없으면 마감되지 않은 것 중 가장 최근 견적을 보여준다.
- 어느 한쪽이 차단하면 서로 메시지를 보낼 수 없고, 다음 견적 요청부터 그 업체는 추천에서 빠진다. 진행 중인 견적과 예약은 유지된다.
- 내가 차단했는지는 방의 `blockedByMe`로 확인한다. 상대가 차단한 경우에는 따로 알리지 않는다. 메시지가 저장되지 않으므로 앱은 전송 실패로 표시한다.
- 신고는 `GET /api/v1/admin/chat-reports`에 쌓인다. 관리자는 `.../{reportId}/messages`로 신고된 대화만 보고, `.../{reportId}/resolve`로 처리 내용을 남긴다.
- 업체와 고객의 메시지에서 전화번호, 계좌번호, 이메일, 카카오톡 주소와 아이디는 예약된 동안이 아니면 `[가려짐]`으로 바뀌어 저장된다. 원문은 남지 않는다. 견적 설명, 예약 전 업체 소개, 채팅에 보이는 이름 속 번호도 가린다.
- 사진 속 번호와 여러 메시지에 나눠 보낸 번호는 가리지 못한다.
- 두 사람 사이의 방은 하나다. 이사를 다시 의뢰해도 같은 방을 쓴다.

## 로그인과 알림

- 웹 방식 로그인이 끝나면 돌아갈 주소로 `isajjim-partner://oauth2/callback`을 쓴다. 앱의 scheme도 `isajjim-partner`로 정한다.
- 푸시는 기존 기기 토큰 API로 등록한다. 고객 앱과 같은 Firebase 프로젝트에 업체 앱을 추가해야 한다.
- 지난 알림은 `GET /api/v1/notifications?target=PARTNER`로 조회한다. 채팅 메시지를 뺀 최근 90일 알림이 최신순으로 나온다. 안 읽은 개수는 `GET /api/v1/notifications/unread-count?target=PARTNER`, 읽음 처리는 `PUT /api/v1/notifications/{id}/read`를 쓴다. 고객 앱은 `target`을 생략한다.
- 견적 알림의 `data`에는 `type`, `target`, `quoteRequestId`가, 채팅 알림에는 `type`(`CHAT_MESSAGE`), `target`, `roomId`가 있다. 두 앱을 함께 쓰는 사람은 양쪽에서 알림을 받으므로, `target`이 `PARTNER`인 알림을 눌렀을 때만 업체 화면을 연다.

## 결제와 정산

1. 예약된 뒤 고객 앱이 결제 준비 API를 호출해 주문을 받고 토스 결제창을 연다.
2. 인증이 끝나면 결제 승인 API를 호출한다. `CREDIT-005`(결과 확인 불가)를 받으면 같은 값으로 다시 호출한다.
3. 고객이 전액을 결제해야 `이사 완료`를 누를 수 있다. 완료하면 수수료를 뺀 정산 내역이 생긴다.
4. 관리자가 업체 계좌로 돈을 보낸 뒤 지급 완료로 표시한다. 서버가 돈을 보내지는 않는다.

- 금액이 오르면 차액만 더 결제하고, 내리면 차액을 자동으로 환불한다.
- 예약이 취소되면 낸 돈을 모두 환불한다. 이사 당일부터는 고객이 취소할 수 없고 업체만 취소할 수 있다.
- 정산 예정일은 이사 완료 뒤 3영업일이다. 주말만 빼고 공휴일은 반영하지 않는다.
- 결제가 켜져 있으면 정산 계좌를 등록해야 견적을 보낼 수 있다.
- 이사 날짜가 된 예약이 있으면 관리자가 그 예약을 완료하거나 취소한 뒤 업체 승인을 취소할 수 있다.
- 정산이 남은 업체는 탈퇴할 수 없다.
- 가상계좌는 지원하지 않으므로 토스 결제창에서 꺼 둔다.

### 결제를 켜는 방법

| 환경 변수 | 설명 |
| --- | --- |
| `MOVING_FEE_RATE_PERCENT` | 수수료율(%). 소수 둘째 자리까지. 비어 있으면 결제가 꺼지고, 결제 없이도 이사를 완료할 수 있다 |
| `MOVING_PAYMENT_SUCCESS_URL`, `MOVING_PAYMENT_FAIL_URL` | 결제창에서 돌아올 주소. 앱이 직접 정하면 비워 둔다 |

토스 키는 기존 `TOSS_CLIENT_KEY`, `TOSS_SECRET_KEY`를 쓴다. 실제 돈을 받으려면 토스 라이브 키가 필요하다. 결제사가 돈을 보관하고 업체에 직접 지급하게 하려면 [토스 지급대행](https://docs.tosspayments.com/guides/v2/payouts)을 신청한 뒤 4번을 자동 지급으로 바꿔야 한다.

## 아직 없는 것

- 신고당한 고객의 이용 정지. 업체는 승인을 취소할 수 있다.
- 토스 지급대행을 통한 자동 정산. 별도 신청이 필요하다.
- 완료를 요청한 뒤 오른 금액의 차액을 고객이 내지 않는 이사. 자동으로도 관리자도 완료할 수 없어 처리 기준이 필요하다.
- 이사가 완료된 뒤의 환불과 취소 위약금. 규칙이 정해지지 않았다.
