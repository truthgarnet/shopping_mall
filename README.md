# shopping_mall

주문 API 를 직접 만들어보면서 백엔드 기술을 학습하는 프로젝트입니다.

## 목적

기능을 빠르게 완성하는 것보다, **왜 그렇게 구현했는지 설명할 수 있는 것**을 목표로 합니다.
그래서 이 저장소에는 코드뿐 아니라 학습 기록(`docs/journal`)과
학습 방식을 정의한 가이드(`CLAUDE.md`)가 함께 들어 있습니다.

작은 기능부터 시작해서, 실제로 문제가 발생한 뒤에 해결하는 순서로 진행합니다.

```
기능 구현 → 트랜잭션 → 동시성 → 성능 측정 → 대규모 트래픽
```

문제가 생기지 않은 상태에서 미리 기술을 도입하지 않는 것을 원칙으로 합니다.

## 기술 스택

| 구분 | 사용 기술 |
|---|---|
| 언어 | Java 17 |
| 프레임워크 | Spring Boot 4.2.0-SNAPSHOT |
| 데이터 접근 | Spring Data JPA (Hibernate) |
| 웹 | Spring Web MVC, Bean Validation |
| DB | MariaDB (기본), H2 (주문 서비스 테스트) |
| 빌드 | Maven (`mvnw`) |
| 기타 | Lombok, DevTools |

> Spring Boot 버전은 정식 릴리스가 아닌 **개발 스냅샷**입니다.
> 최신 기능을 확인하려는 목적이며, 시점에 따라 동작이 달라질 수 있습니다.

## 실행 방법

> 설정 파일(`application.properties`)이 프로젝트 루트에 있으므로
> **반드시 프로젝트 루트에서 실행**해야 합니다.

### 기본 실행 (MariaDB)

`127.0.0.1:3306`의 `shopping_mall` DB에 `root`로 접속합니다.
`.env.example`을 `.env`로 복사하고 `DB_PASSWORD`를 채워주세요.

```bash
./mvnw spring-boot:run
```

포트는 9091입니다. 애플리케이션이 뜰 때마다 테이블이 새로 생성됩니다(`ddl-auto=create`).

### 테스트

```bash
./mvnw test
```

> `OrderServiceTest`는 H2를 사용하고 `OrderValidationTest`는 DB가 필요 없습니다.
> 나머지 테스트는 설정 파일의 DB에 접속하며 **테이블을 새로 만듭니다.**

```bash
./mvnw test -Dtest=OrderServiceTest,OrderValidationTest
```

### MySQL(MariaDB) 로 실행

성능 측정처럼 실제 네트워크 왕복이 필요한 경우에 사용합니다.

1. 스키마 생성

```sql
CREATE DATABASE shopping_mall_test DEFAULT CHARACTER SET utf8mb4;
```

2. 프로젝트 루트에 `application-mysql.properties` 생성
   (접속 정보가 들어가므로 저장소에 포함하지 않습니다)

```properties
spring.datasource.url=jdbc:mariadb://127.0.0.1:3306/shopping_mall_test
spring.datasource.username=<사용자명>
spring.datasource.password=<비밀번호>
spring.datasource.driver-class-name=org.mariadb.jdbc.Driver
spring.jpa.hibernate.ddl-auto=create
```

3. 프로파일 지정 후 실행

```bash
./mvnw test -Dspring.profiles.active=mysql
```

## 프로젝트 구조

```
com.truthgarnet.shopping
├── order        주문      Controller, Service, Entity, Repository, DTO
├── orderItem    주문 항목  Entity, Repository, DTO
└── product      상품      Entity, Repository
```

```
docs/journal    날짜별 학습 기록
CLAUDE.md       학습 방식 가이드
```

## 학습 기록

날짜별 기록: [docs/journal](docs/journal)

| 날짜 | 주제 |
|---|---|
| [2026-08-28](docs/journal/2026-08-28.md) | API 메서드 네이밍, 단건 조회 vs `IN` 절 조회 |
| [2026-09-02](docs/journal/2026-09-02.md) | `@OneToMany` vs FK 필드, `GenerationType` 전략 |
| [2026-09-03](docs/journal/2026-09-03.md) | `@Transactional` 적용 범위, 롤백 정책, 프록시와 CGLIB |
| [2026-09-04](docs/journal/2026-09-04.md) | `@Transactional` import, `@NoArgsConstructor`, `record` |
| [2026-09-05](docs/journal/2026-09-05.md) | `@Valid` 요청 검증 |
| [2026-09-07](docs/journal/2026-09-07.md) | 동시성과 격리 수준 |
| [2026-09-08](docs/journal/2026-09-08.md) | 비관적 락, 락 순서, 트랜잭션 프록시 |
| [2026-09-09](docs/journal/2026-09-09.md) | 락 성능 측정, 커넥션 풀 |
| [2026-09-14](docs/journal/2026-09-14.md) | 예외 처리, 에러 응답 구조 |
| [2026-09-16](docs/journal/2026-09-16.md) | 없는 상품 예외 처리 |
| [2026-09-17](docs/journal/2026-09-17.md) | 생성자 주입, SLF4J 자리표시자 |
| [2026-09-20](docs/journal/2026-09-20.md) | 커스텀 에러 코드 설계 |
| [2026-09-21](docs/journal/2026-09-21.md) | `feat`, `fix`, `refactor` 구분 |
| [2026-09-27](docs/journal/2026-09-27.md) | `Exception` 핸들러, 상태 코드 |
| [2026-09-28](docs/journal/2026-09-28.md) | 예외의 HTTP 상태 코드 |
| [2026-12-29](docs/journal/2026-12-29.md) | 표준 예외 응답 통일, 로그 레벨, 중복 상품 재고 버그 |

## 진행 상황

- [x] 주문 생성 API (재고 차감, DTO 응답)
- [x] `@Transactional` 적용 및 롤백 검증 테스트
- [x] 반복 조회 vs `IN` 절 일괄 조회 성능 비교 (H2 / MariaDB)
- [x] 요청 검증과 에러 응답 형식 통일 (`ErrorCode`, 4xx/5xx 로그)
- [x] 같은 상품 중복 주문 시 재고 초과 판매 수정
- [x] 동시성 제어 — 재고 차감 시 lost update 재현 후 비관적 락 적용
- [ ] 동시성 테스트 재확인, 조건부 `UPDATE`와 비교
- [ ] 부하 테스트 — RPS 를 올려가며 병목 지점 확인
