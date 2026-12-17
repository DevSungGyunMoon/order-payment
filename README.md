# Order-Payment

[![CI](https://github.com/DevSungGyunMoon/order-payment/actions/workflows/ci.yml/badge.svg)](https://github.com/DevSungGyunMoon/order-payment/actions/workflows/ci.yml)

주문·결제 백엔드. **같은 결제 요청이 두 번 들어와도 돈은 한 번만 빠져나가게 하려면 어떻게 해야 하는가**를 주제로 만들고 있습니다.

핵심 개념은 **멱등성(idempotency)** 하나입니다. 먼저 중복 결제가 실제로 일어나는 코드를 만들고, 테스트로 재현한 다음, 멱등성 키로 고칩니다.

> 7일 일정으로 진행 중인 프로젝트입니다. 현재 **2일차**까지 반영되어 있습니다.

## 진행 상황

| 일차 | 내용 | 상태 |
|---|---|---|
| 1 | 프로젝트 뼈대, 주문·결제 API, 모의 PG, 기준선 테스트 | 완료 |
| 2 | 문제 재현: 중복 요청으로 인한 이중 결제, PG 타임아웃 뒤 재시도 | 완료 |
| 3 | 멱등성 키 구현 (요청 키 저장, 응답 재사용) | 예정 |
| 4 | 같은 키의 동시 요청, 본문이 다른 재사용, 키 만료 | 예정 |
| 5 | PG 타임아웃 처리: 결과를 모르는 결제의 확인과 확정 | 예정 |
| 6 | MySQL 전환, 부하 측정 | 예정 |
| 7 | 문서 정리, 트러블슈팅 기록 | 예정 |

날짜별 작업 기록은 [`docs/`](docs/)에 있습니다.

## 재현한 문제 (2일차)

손님의 의도는 네 경우 모두 "키보드 1개, 89,000원"입니다. 지금 코드에서는 이렇게 됩니다.

| # | 상황 | 우리 DB | PG 청구 | 결과 |
|---|---|---|---|---|
| 1 | 같은 요청을 두 번 보냄 (재시도) | 주문 2건 | 2건, 178,000원 | 이중 주문, 이중 결제 |
| 2 | 같은 요청이 동시에 들어옴 (버튼 연타) | 주문 2건 | 2건, 178,000원 | 이중 주문, 이중 결제 |
| 3 | PG 가 돈을 뺀 뒤 응답이 늦음 | 주문 0건, 결제 0건 | 1건, 89,000원 | 물건 없이 돈만 빠짐 |
| 4 | 3번 뒤에 손님이 다시 주문 | 주문 1건, 결제 1건 | 2건, 178,000원 | 물건 하나에 두 번 결제 |

원인과 테스트 방법은 [`docs/day-02.md`](docs/day-02.md)에 적었습니다. 아직 고치지 않은 상태이며, 3일차부터 멱등성 키로 해결합니다.

## 기술 스택

| 분류 | 사용 기술 |
|---|---|
| 언어 / 런타임 | Java 21 |
| 프레임워크 | Spring Boot 3.5.16, Spring Data JPA |
| 데이터베이스 | H2 (MySQL 호환 모드) — 6일차에 MySQL 8 로 전환 예정 |
| 테스트 | JUnit 5, AssertJ |
| CI | GitHub Actions |

## 구조

```
클라이언트 ──POST /api/orders──▶ 주문 서비스 ──HTTP──▶ 모의 PG (/mock-pg)
                                   │
                                   ▼
                                  DB (상품 · 주문 · 결제)
```

- **주문 서비스**: 재고 차감 → 주문 저장 → PG 결제 → 결제 기록을 한 트랜잭션에서 처리합니다. 1일차 기준선이라 일부러 가장 단순하게 짰습니다.
- **모의 PG**: 실제 결제 대행사 대신 씁니다. 결제 거절과 "돈은 뺐는데 응답이 늦는" 상황을 설정으로 켤 수 있습니다. 같은 애플리케이션 안에 있지만 HTTP 로만 호출해서 타임아웃이 실제로 발생합니다.
- 모의 PG 의 청구 기록은 "실제로 빠져나간 돈"에 해당합니다. **우리 DB 의 결제 기록과 PG 청구 기록이 어긋나는지**가 모든 실험의 판정 기준입니다.

## API

| 기능 | Method | URL | 응답 |
|---|---|---|---|
| 상품 목록 | GET | `/api/products` | 200 |
| 주문 + 결제 | POST | `/api/orders` | 결제 승인 201 / 결제 거절 402 / 재고 부족 409 / PG 통신 실패 502 |
| 주문 조회 | GET | `/api/orders/{orderId}` | 200 / 404 |
| (모의 PG) 결제 | POST | `/mock-pg/payments` | 200 |
| (모의 PG) 청구 기록 | GET | `/mock-pg/payments` | 200 |
| (모의 PG) 장애 설정 | PUT | `/mock-pg/config` | 200 |

## 실행

```bash
./gradlew bootRun
```

```bash
curl -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -d '{"memberId":1,"productId":1,"quantity":2}'
```

## 테스트

```bash
./gradlew test
```

프로젝트를 한글이 들어간 경로(예: OneDrive 의 `바탕 화면`)에 두면 Windows 에서 테스트 워커가 클래스를 찾지 못합니다. 그럴 때는 빌드 산출물 위치만 영문 경로로 바꿉니다.

```bash
./gradlew test -PlocalBuildDir=C:/Users/<이름>/.build/order-payment
```

## 범위에서 뺀 것

회원 인증, 실제 PG 연동, 프런트엔드는 다루지 않습니다. 재고 차감의 락 방식은 [ticketing](https://github.com/DevSungGyunMoon/ticketing)에서 비교했으므로 여기서는 비관적 락을 그대로 씁니다.
