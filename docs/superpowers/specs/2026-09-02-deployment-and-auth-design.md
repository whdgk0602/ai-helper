# 배포 및 최소 인증/인가 계층 설계

- 작성일: 2026-09-02
- 상태: 승인됨 (구현 계획 수립 단계로 진행)
- 관련 문서: [PRD](../../PRD.md), [MVP 설계](./2026-08-23-remote-eldercare-medication-design.md)

## 1. 배경 및 목적

PRD 마일스톤 5 "통합 테스트 및 배포"에 해당하는 작업이다. 백엔드(카카오
연동 포함)와 프론트엔드 구현이 모두 끝난 상태에서, 포트폴리오로 공개
접근 가능한 URL에 실제로 띄우는 것이 목적이다.

배포를 준비하면서 다음 두 가지 기존 공백이 드러났고, 둘 다 이번 설계에
포함한다:

- 백엔드가 H2 파일 DB만 사용하고 있어(PostgreSQL/MySQL 드라이버, Dockerfile
  모두 없음) 그대로는 대부분의 PaaS에 배포할 수 없다.
- 백엔드 API에 인증/인가가 전혀 없다 — 로그인은 되지만 이후 요청은 URL의
  `userId`/`parentId` 등을 그대로 신뢰한다. 로컬 전용일 때는 문제가
  없었지만, 공개 URL이 되는 순간 누구나 타인의 부모님 정보를 조회·조작할
  수 있는 상태가 된다. 포트폴리오 데모라 해도 실제 사람의 이름/전화번호가
  들어갈 수 있으므로, 배포와 동시에 최소한의 보호장치를 넣는다.

## 2. 범위

**이번 설계에 포함:**
- 백엔드 프로덕션 DB 프로파일(PostgreSQL) + Dockerfile
- 백엔드 CORS 설정
- 프론트엔드 배포용 API base URL 설정 + SPA 라우팅 설정
- 최소 인증/인가 계층 (자체 서명 토큰 + 소유권 검사)
- GitHub Actions 기반 CI/CD
- Render(백엔드) + Neon(PostgreSQL) + Vercel(프론트) 배포

**이번 설계에서 제외 (Out-of-scope):**
- 카카오 비즈니스 채널(알림톡) 전환, 리프레시 토큰 발급/재발급 흐름을 갖춘
  본격적인 세션 관리, 소셜 로그인 이외의 인증 수단 — 모두 CLAUDE.md의
  기존 범위 규칙을 따른다
- Flyway/Liquibase 등 스키마 마이그레이션 도구 도입 (MVP 규모상
  `ddl-auto: update` 유지)
- 무중단 배포, 다중 리전, 오토스케일링 등 프로덕션급 인프라
- 슬립/콜드스타트를 없애기 위한 유료 플랜 전환이나 uptime 핑 봇 구축
  (사용자가 이번엔 완전 무료 우선으로 결정, 아래 8장에 리스크로만 명시)

## 3. 배포 아키텍처

```
GitHub (master push)
   │
   ▼
GitHub Actions ── 백엔드 Gradle 테스트 + 프론트 vitest 테스트
   │ 통과 시
   ├──▶ Render 배포 훅 호출 (백엔드, Dockerfile 빌드)
   └──▶ Vercel은 자체 GitHub 연동으로 별도 트리거 없이 자동 배포

[Render: Spring Boot 컨테이너] ──JDBC──▶ [Neon: PostgreSQL]
[Render 백엔드] ──REST(카카오 로그인/메시지 API)──▶ [카카오 서버]
[Vercel: React 정적 빌드] ──HTTPS REST /api──▶ [Render 백엔드 공개 URL]
[카카오톡 메시지 내 "복용 완료" 버튼] ──웹링크 콜백──▶ [Render 백엔드 공개 URL]
```

- **백엔드**: Render 무료 Web Service, Dockerfile 기반 빌드
- **DB**: Neon 무료 PostgreSQL (90일 만료 없음, 유휴 시 컴퓨트만 자동 정지)
- **프론트엔드**: Vercel 무료 플랜, Vite 정적 빌드
- 프론트(Vercel)와 백엔드(Render)는 서로 다른 origin이므로, 로컬 개발에서
  쓰던 Vite 프록시(`/api` → `localhost:8080`) 방식은 프로덕션에 그대로
  쓸 수 없다. 빌드 시점에 프론트에 백엔드 공개 URL을 주입하고, 백엔드는
  Vercel origin만 허용하는 CORS 설정을 추가한다.

## 4. 백엔드 변경 사항

1. **`build.gradle`**: `runtimeOnly 'org.postgresql:postgresql'` 추가
   (H2는 로컬 개발/테스트용으로 유지)
2. **프로덕션 프로파일 분리**: 기존 `application.yml`(H2 기본값)은 그대로
   두고 `application-prod.yml` 신설:
   ```yaml
   spring:
     datasource:
       url: ${DATABASE_URL}
       username: ${DATABASE_USERNAME}
       password: ${DATABASE_PASSWORD}
       driver-class-name: org.postgresql.Driver
     jpa:
       hibernate:
         ddl-auto: update
   cors:
     allowed-origin: ${FRONTEND_ORIGIN}
   ```
   Render에서 `SPRING_PROFILES_ACTIVE=prod` 환경변수로 활성화한다.
3. **CORS 설정**: `cors.allowed-origin` 값(Vercel URL) 하나만 허용하는
   최소 `WebMvcConfigurer` 빈 추가. 쿠키/세션 기반 인증이 아니므로
   `allowCredentials`는 불필요하다.
4. **Dockerfile 신규 작성**: 멀티스테이지(Gradle 빌드 → JRE 실행 이미지).
5. **`kakao.confirm-base-url`**: 이미 `${KAKAO_CONFIRM_BASE_URL}` 환경변수로
   빠져 있으므로 코드 변경 없이 Render 배포 시 값만 Render 공개 URL로
   설정한다.

## 5. 프론트엔드 변경 사항

1. **`src/api/client.ts`**: `API_BASE_URL = '/api'` 하드코딩을
   `import.meta.env.VITE_API_BASE_URL ?? '/api'`로 변경. 로컬 개발은
   기존처럼 프록시를 타고, 프로덕션 빌드는 Vercel 환경변수로 Render URL을
   주입받는다.
2. **`vercel.json` 신규 작성**: 모든 경로를 `index.html`로 rewrite하는
   SPA 라우팅 설정. 없으면 `/oauth/callback` 같은 경로를 새로고침하거나
   직접 접속할 때 404가 난다.
3. **카카오 개발자 콘솔 설정 (코드 변경 아님, 수동 1회 작업)**: Redirect
   URI 목록에 배포된 Vercel URL의 `/oauth/callback`, `/parents/kakao-callback`
   을 추가 등록한다.

## 6. 최소 인증/인가 계층

### 6.1 토큰 발급 및 저장

- 로그인/회원가입(`POST /api/users`) 응답에 `userId`와 만료시각을
  HMAC-SHA256으로 서명한 자체 서명 토큰을 포함한다. 별도 저장 테이블 없이
  stateless로 검증 가능하다.
- 토큰 형식: `base64url(userId:expiresAtEpochSeconds)` + `.` +
  `base64url(HMAC-SHA256(secret, payload))`
- 서명 비밀키는 `AUTH_TOKEN_SECRET` 환경변수로 관리한다 (로컬 개발은
  `application.yml`에 개발용 기본값을 둔다).
- 프론트는 로그인 응답의 토큰을 기존 `chaenggyeodeurim.currentUser`
  localStorage 객체에 `token` 필드로 함께 저장하고, `apiRequest`가 매
  요청에 `Authorization: Bearer <token>` 헤더를 붙인다.

### 6.2 검증

- Spring `HandlerInterceptor`가 `/api/**` 요청 대부분에서 토큰을 검증해
  인증된 `userId`를 request attribute로 추출한다. 토큰이 없거나
  형식이 틀리거나 만료됐거나 서명이 안 맞으면 401을 반환한다.
- **예외 (인증 인터셉터를 타지 않는 공개 엔드포인트)**:
  - `POST /api/users` — 최초 로그인/회원가입 자체는 토큰이 있을 수 없다.
  - `GET /api/logs/{logId}/confirm` — 부모님이 카카오톡 메시지에서
    클릭하는 링크로, 부모님은 로그인 상태가 아니다. 이미 별도의
    `confirmToken` 메커니즘으로 보호되어 있으므로 로그인 토큰과는
    무관하게 그대로 공개로 둔다.

### 6.3 소유권 검사 (엔드포인트별)

인터셉터는 "로그인했는가"만 확인하고, "그 리소스가 실제로 이 사용자의
것인가"는 각 서비스 레이어에서 확인한다.

| 대상 | 확인 방법 |
|---|---|
| `GET/POST /api/users/{userId}/parents` | 경로의 `userId`와 인증된 `userId` 일치 확인 |
| `DELETE /api/parents/{parentId}` | `parent.user.id`와 인증된 `userId` 일치 확인 |
| `POST /api/parents/{parentId}/kakao-link` | 〃 |
| `POST/GET /api/parents/{parentId}/schedules` | `parent.user.id`와 인증된 `userId` 일치 확인 |
| `PATCH/DELETE /api/schedules/{scheduleId}/...` | `schedule.parent.user.id`와 인증된 `userId` 일치 확인 |
| `GET /api/schedules/{scheduleId}/logs` | `schedule.parent.user.id`와 인증된 `userId` 일치 확인 |
| `GET /api/users/{userId}/missed-logs-count` | 경로의 `userId`와 인증된 `userId` 일치 확인 |
| `GET /api/users/{id}` | 경로의 `id`와 인증된 `userId` 일치 확인 |

불일치 시 403을 반환한다 (`GlobalExceptionHandler`에 이미 있는 예외
매핑 패턴을 따라 전용 예외 타입 추가).

## 7. CI/CD 파이프라인

`.github/workflows/deploy.yml` (master push 시에만 동작):

1. `backend-test` job: JDK 21 셋업 → `./gradlew test`
2. `frontend-test` job: Node 셋업 → `npm ci && npm test`
3. 두 job 모두 통과하면 `deploy` job: `curl -X POST $RENDER_DEPLOY_HOOK_URL`
   로 Render 배포를 트리거한다.
4. Vercel은 GitHub 앱 연동을 통해 별도 Action 없이 자체적으로 push마다
   자동 배포한다 (Vercel 대시보드에서 리포 연결만 하면 됨).

## 8. 시크릿/환경변수 관리

- **GitHub Actions secrets**: `RENDER_DEPLOY_HOOK_URL` 1개만 필요하다.
- **Render 대시보드 환경변수**: `SPRING_PROFILES_ACTIVE=prod`,
  `DATABASE_URL`/`DATABASE_USERNAME`/`DATABASE_PASSWORD`(Neon 발급값),
  `KAKAO_REST_API_KEY`, `KAKAO_CONFIRM_BASE_URL`(Render 자기 자신 URL),
  `FRONTEND_ORIGIN`(Vercel URL), `AUTH_TOKEN_SECRET`
- **Vercel 대시보드 환경변수**: `VITE_API_BASE_URL`(Render URL),
  `VITE_KAKAO_REST_API_KEY`
- 실제 값은 모두 각 플랫폼 대시보드에만 입력하고, 리포에는 `.env.example`류
  플레이스홀더만 유지한다. 어떤 시크릿도 커밋하지 않는다.

## 9. 알려진 제약 및 리스크

- **콜드스타트/미발송 위험**: Render 무료 웹서비스는 유휴 시 슬립되며,
  다음 요청까지 30~50초가 걸린다. 슬립 중에는 예정된 리마인더도 발송되지
  않는다. 이번 배포에서는 완전 무료를 우선하기로 하고 이 리스크를
  감수하기로 결정했다 (필요해지면 유료 상시구동 플랜 전환이나 외부
  uptime 핑 봇 도입을 향후 과제로 남긴다).
- **Neon 자동 정지**: 유휴 시 컴퓨트가 자동 정지되고, 재접속 시 짧은
  지연(약 1초 내외)이 발생한다.
- **카카오 테스트 사용자 한정**: 배포 후에도 카카오 메시지 발송은
  "개발 단계 테스트 사용자"에게만 성공한다. 콘솔에 등록되지 않은
  카카오 계정은 로그인·부모님/스케줄 등록까지는 가능하지만, 실제
  리마인더 메시지는 받지 못한다. PRD 9장의 기존 리스크와 동일하다.
- **`ddl-auto: update`**: MVP 규모에서는 허용하지만, 스키마 변경이
  잦아지면 데이터 손실 위험이 있는 임시방편이다.

## 10. 테스트/검증 전략

- **백엔드**:
  - `TokenService` 단위 테스트: 발급, 검증, 만료, 서명 변조 감지
  - 인증 인터셉터 통합 테스트: 토큰 없음 → 401, 잘못된/만료된 토큰 → 401
  - 각 서비스의 소유권 검사 단위/통합 테스트: 다른 사용자의 리소스 접근 시
    403
  - **기존 컨트롤러 테스트 마이그레이션**: `ParentControllerTest`,
    `MedicationScheduleControllerTest`, `MedicationLogControllerTest` 등은
    지금 인증 헤더 없이 호출한다. 인터셉터 적용 후 그대로 두면 401로
    깨지므로, 테스트 헬퍼(예: 로그인 후 발급받은 토큰을 헤더에 붙이는
    유틸)를 추가하고 기존 테스트를 함께 업데이트한다.
- **프론트엔드**:
  - `apiRequest`가 저장된 토큰을 `Authorization` 헤더로 붙이는지 테스트
  - `AuthContext` 저장 포맷에 `token` 필드가 추가된 것을 반영한 테스트
    업데이트
- **배포 후 수동 스모크 체크리스트** (자동화 대상 아님):
  1. 카카오 테스트 계정으로 로그인
  2. 부모님 등록 → 카카오 계정 연동
  3. 복약 스케줄 등록
  4. 리마인더 발송/확인 링크 클릭 → 대시보드에 완료 상태 반영 확인
  5. 미응답 뱃지 정상 동작 확인
  6. 브라우저 콘솔에 CORS 에러 없음 확인
  7. Render 재배포 후에도 DB 데이터가 유지되는지 확인 (Neon 연동 검증)
