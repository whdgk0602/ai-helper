# 배포 및 최소 인증/인가 구현 계획

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 백엔드에 최소 인증/인가 계층을 추가하고, 백엔드(Render)·DB(Neon)·프론트(Vercel)를 GitHub Actions CI/CD로 자동 배포되게 만든다.

**Architecture:** 자체 서명(HMAC-SHA256) stateless 토큰을 로그인 시 발급하고, 전역 인터셉터로 인증을 강제한 뒤 각 서비스 레이어에서 리소스 소유권을 검사한다. 배포는 Dockerfile 기반 Render 백엔드 + Neon PostgreSQL + Vercel 정적 프론트로 구성하고, GitHub Actions가 테스트 통과 후 Render 배포를 트리거한다.

**Tech Stack:** Spring Boot 3.2.5 / Java 17, React + Vite + TypeScript, PostgreSQL(Neon), Docker, GitHub Actions, Render, Vercel.

**Spec:** [docs/superpowers/specs/2026-09-02-deployment-and-auth-design.md](../specs/2026-09-02-deployment-and-auth-design.md)

## Global Constraints

- Java 17 / Spring Boot 3.2.5 (기존 `build.gradle` 그대로, 버전 올리지 않는다)
- 완전 무료 호스팅 티어만 사용한다 (Render 무료 Web Service, Neon 무료 Postgres, Vercel 무료 플랜) — 슬립/콜드스타트는 감수하기로 이미 결정됨
- Flyway/Liquibase 등 마이그레이션 도구 도입 금지, `ddl-auto: update` 유지
- 리프레시 토큰/세션 관리 등 본격적인 인증 체계는 범위 밖 — 자체 서명 stateless 토큰(만료 30일, 재발급 없음)만 구현
- CLAUDE.md 범위 규칙 준수: 알림톡/비즈니스 채널, 안부확인, 가족 커뮤니케이션, 다자녀 협업, 결제 기능 추가 금지
- 카카오 메시지 발송은 여전히 "개발 단계 테스트 사용자" 한정 (변경 없음)

---

## Task 1: TokenService (토큰 발급/검증)

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/auth/TokenService.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/auth/InvalidTokenException.java`
- Modify: `backend/src/main/resources/application.yml`
- Test: `backend/src/test/java/com/chaenggyeodeurim/auth/TokenServiceTest.java`

**Interfaces:**
- Consumes: 없음 (독립 모듈)
- Produces: `TokenService.issue(Long userId): String`, `TokenService.verify(String token): Long` (userId 반환, 실패 시 `InvalidTokenException` 던짐). 이후 모든 태스크가 이 두 메서드를 사용한다.

- [ ] **Step 1: 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/auth/TokenServiceTest.java`:
```java
package com.chaenggyeodeurim.auth;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenServiceTest {

    private final TokenService tokenService = new TokenService("test-secret", Clock.systemUTC());

    @Test
    void issueThenVerify_returnsSameUserId() {
        String token = tokenService.issue(42L);

        Long userId = tokenService.verify(token);

        assertThat(userId).isEqualTo(42L);
    }

    @Test
    void verify_withTamperedSignature_throws() {
        String token = tokenService.issue(42L);
        String tampered = token.substring(0, token.length() - 1) + (token.endsWith("A") ? "B" : "A");

        assertThatThrownBy(() -> tokenService.verify(tampered))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void verify_withDifferentSecret_throws() {
        String token = tokenService.issue(42L);
        TokenService otherService = new TokenService("different-secret", Clock.systemUTC());

        assertThatThrownBy(() -> otherService.verify(token))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void verify_withMalformedToken_throws() {
        assertThatThrownBy(() -> tokenService.verify("not-a-real-token"))
                .isInstanceOf(InvalidTokenException.class);
    }

    @Test
    void verify_withExpiredToken_throws() {
        Clock issuedAt = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
        TokenService issuingService = new TokenService("test-secret", issuedAt);
        String token = issuingService.issue(1L);

        Clock later = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z").plus(Duration.ofDays(31)), ZoneOffset.UTC);
        TokenService verifyingService = new TokenService("test-secret", later);

        assertThatThrownBy(() -> verifyingService.verify(token))
                .isInstanceOf(InvalidTokenException.class);
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.auth.TokenServiceTest"`
Expected: FAIL (컴파일 에러 — `TokenService`, `InvalidTokenException` 클래스가 아직 없음)

- [ ] **Step 3: 구현**

`backend/src/main/java/com/chaenggyeodeurim/auth/InvalidTokenException.java`:
```java
package com.chaenggyeodeurim.auth;

public class InvalidTokenException extends RuntimeException {
    public InvalidTokenException(String message) {
        super(message);
    }
}
```

`backend/src/main/java/com/chaenggyeodeurim/auth/TokenService.java`:
```java
package com.chaenggyeodeurim.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Base64;

@Service
public class TokenService {

    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final long TOKEN_TTL_SECONDS = 60L * 60 * 24 * 30; // 30일, 재발급 없음

    private final String secret;
    private final Clock clock;

    public TokenService(@Value("${auth.token-secret}") String secret) {
        this(secret, Clock.systemUTC());
    }

    TokenService(String secret, Clock clock) {
        this.secret = secret;
        this.clock = clock;
    }

    public String issue(Long userId) {
        long expiresAt = clock.instant().getEpochSecond() + TOKEN_TTL_SECONDS;
        String payload = userId + ":" + expiresAt;
        return encode(payload) + "." + sign(payload);
    }

    public Long verify(String token) {
        String[] parts = token.split("\\.", 2);
        if (parts.length != 2) {
            throw new InvalidTokenException("잘못된 토큰 형식입니다.");
        }
        String payload = decode(parts[0]);
        if (!sign(payload).equals(parts[1])) {
            throw new InvalidTokenException("토큰 서명이 유효하지 않습니다.");
        }

        String[] payloadParts = payload.split(":", 2);
        if (payloadParts.length != 2) {
            throw new InvalidTokenException("잘못된 토큰 형식입니다.");
        }
        long userId;
        long expiresAt;
        try {
            userId = Long.parseLong(payloadParts[0]);
            expiresAt = Long.parseLong(payloadParts[1]);
        } catch (NumberFormatException e) {
            throw new InvalidTokenException("잘못된 토큰 형식입니다.");
        }
        if (clock.instant().getEpochSecond() > expiresAt) {
            throw new InvalidTokenException("만료된 토큰입니다.");
        }
        return userId;
    }

    private String sign(String payload) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
            byte[] hash = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(hash);
        } catch (Exception e) {
            throw new IllegalStateException("토큰 서명에 실패했습니다.", e);
        }
    }

    private String encode(String value) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private String decode(String value) {
        try {
            return new String(Base64.getUrlDecoder().decode(value), StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            throw new InvalidTokenException("잘못된 토큰 형식입니다.");
        }
    }
}
```

`backend/src/main/resources/application.yml`에 추가 (기존 `kakao:` 블록 아래):
```yaml
auth:
  token-secret: ${AUTH_TOKEN_SECRET:dev-only-insecure-secret-change-in-prod}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.auth.TokenServiceTest"`
Expected: PASS (5개 테스트 모두 통과)

- [ ] **Step 5: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/auth/TokenService.java backend/src/main/java/com/chaenggyeodeurim/auth/InvalidTokenException.java backend/src/main/resources/application.yml backend/src/test/java/com/chaenggyeodeurim/auth/TokenServiceTest.java
git commit -m "feat: add stateless signed TokenService for auth"
```

---

## Task 2: 카카오 로그인 응답에 토큰 포함

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/auth/AuthenticatedUserResponse.java`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/auth/AuthController.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/auth/AuthControllerTest.java`

**Interfaces:**
- Consumes: `TokenService.issue(Long): String` (Task 1)
- Produces: `POST /api/auth/kakao/login` 응답에 `token` 필드 추가. 프론트(Task 10)가 이 필드를 저장한다.

- [ ] **Step 1: 실패하는 테스트로 업데이트**

`backend/src/test/java/com/chaenggyeodeurim/auth/AuthControllerTest.java`의 `login_exchangesCodeAndReturnsRegisteredUser` 테스트에 아래 expectation을 추가한다 (파일 전체를 아래로 교체):

```java
package com.chaenggyeodeurim.auth;

import com.chaenggyeodeurim.kakao.KakaoApiException;
import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoProfileResponse;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private KakaoOAuthClient kakaoOAuthClient;

    @Test
    void login_exchangesCodeAndReturnsRegisteredUser() throws Exception {
        when(kakaoOAuthClient.exchangeToken("auth-code", "http://localhost:3000/cb"))
                .thenReturn(new KakaoTokenResponse("acc-1", "ref-1", 21599));
        when(kakaoOAuthClient.getProfile("acc-1"))
                .thenReturn(new KakaoProfileResponse("kakao-login-test", "박보호", "park@example.com"));

        KakaoLoginRequest request = new KakaoLoginRequest("auth-code", "http://localhost:3000/cb");

        mockMvc.perform(post("/api/auth/kakao/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kakaoId").value("kakao-login-test"))
                .andExpect(jsonPath("$.name").value("박보호"))
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void login_whenKakaoCallFails_returnsBadGateway() throws Exception {
        when(kakaoOAuthClient.exchangeToken("bad-code", "http://localhost:3000/cb"))
                .thenThrow(new KakaoApiException("카카오 토큰 발급 실패"));

        KakaoLoginRequest request = new KakaoLoginRequest("bad-code", "http://localhost:3000/cb");

        mockMvc.perform(post("/api/auth/kakao/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error").exists());
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.auth.AuthControllerTest"`
Expected: FAIL (`$.token`이 응답에 없음)

- [ ] **Step 3: 구현**

`backend/src/main/java/com/chaenggyeodeurim/auth/AuthenticatedUserResponse.java`:
```java
package com.chaenggyeodeurim.auth;

import com.chaenggyeodeurim.user.User;

public record AuthenticatedUserResponse(Long id, String kakaoId, String name, String email, String token) {
    public static AuthenticatedUserResponse from(User user, String token) {
        return new AuthenticatedUserResponse(user.getId(), user.getKakaoId(), user.getName(), user.getEmail(), token);
    }
}
```

`backend/src/main/java/com/chaenggyeodeurim/auth/AuthController.java` 전체 교체:
```java
package com.chaenggyeodeurim.auth;

import com.chaenggyeodeurim.user.User;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;
    private final TokenService tokenService;

    public AuthController(AuthService authService, TokenService tokenService) {
        this.authService = authService;
        this.tokenService = tokenService;
    }

    @PostMapping("/kakao/login")
    public AuthenticatedUserResponse login(@Valid @RequestBody KakaoLoginRequest request) {
        User user = authService.loginWithKakao(request.code(), request.redirectUri());
        String token = tokenService.issue(user.getId());
        return AuthenticatedUserResponse.from(user, token);
    }
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.auth.AuthControllerTest"`
Expected: PASS

- [ ] **Step 5: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/auth/AuthenticatedUserResponse.java backend/src/main/java/com/chaenggyeodeurim/auth/AuthController.java backend/src/test/java/com/chaenggyeodeurim/auth/AuthControllerTest.java
git commit -m "feat: issue signed auth token on Kakao login"
```

---

## Task 3: 전역 인증 인터셉터 + 기존 테스트 마이그레이션

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/auth/AuthInterceptor.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/auth/WebConfig.java`
- Create: `backend/src/test/java/com/chaenggyeodeurim/auth/AuthInterceptorTest.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/user/UserControllerTest.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/parent/ParentControllerTest.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationScheduleControllerTest.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogControllerTest.java`

**Interfaces:**
- Consumes: `TokenService.verify(String): Long` (Task 1)
- Produces: `AuthInterceptor.currentUserId(HttpServletRequest): Long` — 이후 모든 컨트롤러 태스크(4~7)가 이 정적 메서드로 인증된 userId를 읽는다. 요청 attribute 이름은 `authenticatedUserId`.

이 태스크는 "로그인했는가"만 강제한다. "그 리소스가 내 것인가"(소유권 검사)는 Task 4~7에서 추가한다. `/api/**` 전체에 인터셉터가 걸리므로, 헤더 없이 호출하던 기존 통합 테스트가 전부 401로 깨진다 — 같은 커밋에서 함께 고친다.

- [ ] **Step 1: 인터셉터 자체의 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/auth/AuthInterceptorTest.java`:
```java
package com.chaenggyeodeurim.auth;

import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthInterceptorTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenService tokenService;

    @Test
    void protectedEndpoint_withoutToken_returnsUnauthorized() throws Exception {
        User user = userRepository.save(new User("kakao-interceptor-1", "자녀A", "a@example.com"));

        mockMvc.perform(get("/api/users/" + user.getId()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpoint_withGarbageToken_returnsUnauthorized() throws Exception {
        User user = userRepository.save(new User("kakao-interceptor-2", "자녀A", "a@example.com"));

        mockMvc.perform(get("/api/users/" + user.getId())
                        .header("Authorization", "Bearer not-a-real-token"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpoint_withValidToken_isAllowedThrough() throws Exception {
        User user = userRepository.save(new User("kakao-interceptor-3", "자녀A", "a@example.com"));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/users/" + user.getId())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void publicConfirmEndpoint_isReachableWithoutToken() throws Exception {
        mockMvc.perform(get("/api/logs/999999/confirm").param("token", "irrelevant"))
                .andExpect(status().isNotFound());
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.auth.AuthInterceptorTest"`
Expected: FAIL (컴파일 에러 — `AuthInterceptor` 없음)

- [ ] **Step 3: 인터셉터 구현**

`backend/src/main/java/com/chaenggyeodeurim/auth/AuthInterceptor.java`:
```java
package com.chaenggyeodeurim.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;

@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final String ATTRIBUTE_NAME = "authenticatedUserId";
    private static final String BEARER_PREFIX = "Bearer ";

    private final TokenService tokenService;

    public AuthInterceptor(TokenService tokenService) {
        this.tokenService = tokenService;
    }

    public static Long currentUserId(HttpServletRequest request) {
        return (Long) request.getAttribute(ATTRIBUTE_NAME);
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws IOException {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "인증이 필요합니다.");
            return false;
        }
        try {
            Long userId = tokenService.verify(header.substring(BEARER_PREFIX.length()));
            request.setAttribute(ATTRIBUTE_NAME, userId);
            return true;
        } catch (InvalidTokenException e) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, e.getMessage());
            return false;
        }
    }
}
```

`backend/src/main/java/com/chaenggyeodeurim/auth/WebConfig.java`:
```java
package com.chaenggyeodeurim.auth;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;

    public WebConfig(AuthInterceptor authInterceptor) {
        this.authInterceptor = authInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/**", "/api/users", "/api/logs/*/confirm");
    }
}
```

- [ ] **Step 4: 인터셉터 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.auth.AuthInterceptorTest"`
Expected: PASS (4개 테스트)

- [ ] **Step 5: 전체 테스트 실행 — 기존 통합 테스트가 깨지는 것을 확인**

Run: `cd backend && ./gradlew test`
Expected: FAIL — `UserControllerTest`, `ParentControllerTest`, `MedicationScheduleControllerTest`, `MedicationLogControllerTest`의 보호된 엔드포인트 호출들이 401로 실패

- [ ] **Step 6: 기존 테스트에 인증 헤더 추가**

`backend/src/test/java/com/chaenggyeodeurim/user/UserControllerTest.java` 전체 교체:
```java
package com.chaenggyeodeurim.user;

import com.chaenggyeodeurim.auth.TokenService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private TokenService tokenService;

    @Test
    void registerUser_thenGetUser_roundTrips() throws Exception {
        UserRegisterRequest request = new UserRegisterRequest("kakao-abc", "박보호", "park@example.com");

        String responseBody = mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kakaoId").value("kakao-abc"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        UserResponse created = objectMapper.readValue(responseBody, UserResponse.class);
        String token = tokenService.issue(created.id());

        mockMvc.perform(get("/api/users/" + created.id())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("박보호"));
    }
}
```

`backend/src/test/java/com/chaenggyeodeurim/parent/ParentControllerTest.java` 전체 교체:
```java
package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.auth.TokenService;
import com.chaenggyeodeurim.kakao.KakaoApiException;
import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.medication.MedicationLog;
import com.chaenggyeodeurim.medication.MedicationLogRepository;
import com.chaenggyeodeurim.medication.MedicationSchedule;
import com.chaenggyeodeurim.medication.MedicationScheduleRepository;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ParentControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ParentRepository parentRepository;

    @Autowired
    private MedicationScheduleRepository scheduleRepository;

    @Autowired
    private MedicationLogRepository logRepository;

    @Autowired
    private TokenService tokenService;

    @MockBean
    private KakaoOAuthClient kakaoOAuthClient;

    @Test
    void registerListAndDeleteParent() throws Exception {
        User user = userRepository.save(new User("kakao-parent-test", "자녀A", "a@example.com"));
        String token = tokenService.issue(user.getId());
        ParentRegisterRequest request = new ParentRegisterRequest("엄마", "kakao-test-1", "010-1111-2222");

        String body = mockMvc.perform(post("/api/users/" + user.getId() + "/parents")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("엄마"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        ParentResponse created = objectMapper.readValue(body, ParentResponse.class);

        mockMvc.perform(get("/api/users/" + user.getId() + "/parents")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(created.id()));

        mockMvc.perform(delete("/api/parents/" + created.id())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/users/" + user.getId() + "/parents")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void deleteParent_withScheduleAndLogsCascadesInsteadOfThrowing() throws Exception {
        User user = userRepository.save(new User("kakao-parent-cascade-test", "자녀A", "a@example.com"));
        String token = tokenService.issue(user.getId());
        ParentRegisterRequest request = new ParentRegisterRequest("엄마", "kakao-test-cascade", "010-0000-0000");

        String body = mockMvc.perform(post("/api/users/" + user.getId() + "/parents")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        ParentResponse created = objectMapper.readValue(body, ParentResponse.class);

        Parent persistedParent = parentRepository.findById(created.id()).orElseThrow();
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(persistedParent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        logRepository.save(new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0)));

        mockMvc.perform(delete("/api/parents/" + created.id())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void linkKakaoAccount_exchangesCodeAndStoresTokens() throws Exception {
        User user = userRepository.save(new User("kakao-link-test", "자녀A", "a@example.com"));
        String token = tokenService.issue(user.getId());
        ParentRegisterRequest request = new ParentRegisterRequest("엄마", "kakao-test-link", "010-0000-0000");
        String body = mockMvc.perform(post("/api/users/" + user.getId() + "/parents")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        ParentResponse created = objectMapper.readValue(body, ParentResponse.class);

        when(kakaoOAuthClient.exchangeToken("auth-code", "http://localhost:3000/parent-cb"))
                .thenReturn(new KakaoTokenResponse("acc-1", "ref-1", 21599));

        KakaoLinkRequest linkRequest = new KakaoLinkRequest("auth-code", "http://localhost:3000/parent-cb");

        mockMvc.perform(post("/api/parents/" + created.id() + "/kakao-link")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(linkRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kakaoLinked").value(true));
    }

    @Test
    void linkKakaoAccount_withUnknownParentReturnsNotFound() throws Exception {
        User user = userRepository.save(new User("kakao-link-unknown-test", "자녀A", "a@example.com"));
        String token = tokenService.issue(user.getId());
        KakaoLinkRequest linkRequest = new KakaoLinkRequest("auth-code", "http://localhost:3000/parent-cb");

        mockMvc.perform(post("/api/parents/999999/kakao-link")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(linkRequest)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").exists());
    }

    @Test
    void linkKakaoAccount_whenKakaoCallFailsReturnsBadGateway() throws Exception {
        User user = userRepository.save(new User("kakao-link-fail-test", "자녀A", "a@example.com"));
        String token = tokenService.issue(user.getId());
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-link-fail", "010-0000-0000"));

        when(kakaoOAuthClient.exchangeToken("bad-code", "http://localhost:3000/parent-cb"))
                .thenThrow(new KakaoApiException("카카오 토큰 발급 실패"));

        KakaoLinkRequest linkRequest = new KakaoLinkRequest("bad-code", "http://localhost:3000/parent-cb");

        mockMvc.perform(post("/api/parents/" + parent.getId() + "/kakao-link")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(linkRequest)))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.error").exists());
    }
}
```

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationScheduleControllerTest.java` 전체 교체:
```java
package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.auth.TokenService;
import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MedicationScheduleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ParentRepository parentRepository;

    @Autowired
    private MedicationLogRepository logRepository;

    @Autowired
    private MedicationScheduleRepository scheduleRepository;

    @Autowired
    private TokenService tokenService;

    @Test
    void createListToggleAndDeleteSchedule() throws Exception {
        User user = userRepository.save(new User("kakao-sched-test", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-1", "010-0000-0000"));
        String token = tokenService.issue(user.getId());

        ScheduleRegisterRequest request = new ScheduleRegisterRequest("혈압약", "08:00", List.of("MONDAY", "WEDNESDAY"));

        String body = mockMvc.perform(post("/api/parents/" + parent.getId() + "/schedules")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.medName").value("혈압약"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn()
                .getResponse()
                .getContentAsString();

        ScheduleResponse created = objectMapper.readValue(body, ScheduleResponse.class);

        mockMvc.perform(get("/api/parents/" + parent.getId() + "/schedules")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(created.id()));

        mockMvc.perform(patch("/api/schedules/" + created.id() + "/active")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ScheduleActiveRequest(false))))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/schedules/" + created.id())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }

    @Test
    void setActive_withEmptyBodyReturnsBadRequest() throws Exception {
        User user = userRepository.save(new User("kakao-sched-badbody-test", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-badbody", "010-0000-0000"));
        String token = tokenService.issue(user.getId());

        ScheduleRegisterRequest request = new ScheduleRegisterRequest("혈압약", "08:00", List.of("MONDAY"));
        String body = mockMvc.perform(post("/api/parents/" + parent.getId() + "/schedules")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        ScheduleResponse created = objectMapper.readValue(body, ScheduleResponse.class);

        mockMvc.perform(patch("/api/schedules/" + created.id() + "/active")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deleteSchedule_withExistingLogsCascadesInsteadOfThrowing() throws Exception {
        User user = userRepository.save(new User("kakao-sched-cascade-test", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-cascade", "010-0000-0000"));
        String token = tokenService.issue(user.getId());

        ScheduleRegisterRequest request = new ScheduleRegisterRequest("혈압약", "08:00", List.of("MONDAY"));

        String body = mockMvc.perform(post("/api/parents/" + parent.getId() + "/schedules")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        ScheduleResponse created = objectMapper.readValue(body, ScheduleResponse.class);

        MedicationSchedule persistedSchedule = scheduleRepository.findById(created.id()).orElseThrow();
        logRepository.save(new MedicationLog(persistedSchedule, java.time.LocalDateTime.of(2026, 8, 24, 8, 0)));

        mockMvc.perform(delete("/api/schedules/" + created.id())
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent());
    }
}
```

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogControllerTest.java` 전체 교체:
```java
package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.auth.TokenService;
import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class MedicationLogControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ParentRepository parentRepository;

    @Autowired
    private MedicationScheduleRepository scheduleRepository;

    @Autowired
    private MedicationLogRepository logRepository;

    @Autowired
    private TokenService tokenService;

    @Test
    void listLogs_thenConfirmWithValidToken_updatesStatus() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-1", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        MedicationLog log = logRepository.save(new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0)));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        mockMvc.perform(get("/api/logs/" + log.getId() + "/confirm").param("token", log.getConfirmToken()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("COMPLETED"));
    }

    @Test
    void confirmWithWrongToken_returnsForbiddenAndDoesNotChangeStatus() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl-2", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-2", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        MedicationLog log = logRepository.save(new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0)));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/logs/" + log.getId() + "/confirm").param("token", "wrong-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));
    }

    @Test
    void missedLogsCount_returnsCountOfMissedLogsForUser() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl-3", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-3", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        MedicationLog missed = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        missed.markMissed();
        logRepository.save(missed);
        logRepository.save(new MedicationLog(schedule, LocalDateTime.of(2026, 8, 25, 8, 0)));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/users/" + user.getId() + "/missed-logs-count")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.count").value(1));
    }
}
```

- [ ] **Step 7: 전체 테스트 통과 확인**

Run: `cd backend && ./gradlew test`
Expected: PASS (전체)

- [ ] **Step 8: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/auth/AuthInterceptor.java backend/src/main/java/com/chaenggyeodeurim/auth/WebConfig.java backend/src/test/java/com/chaenggyeodeurim/auth/AuthInterceptorTest.java backend/src/test/java/com/chaenggyeodeurim/user/UserControllerTest.java backend/src/test/java/com/chaenggyeodeurim/parent/ParentControllerTest.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationScheduleControllerTest.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogControllerTest.java
git commit -m "feat: enforce Bearer token auth on all /api endpoints"
```

---

## Task 4: 소유권 검사 인프라 + self-scope 체크 (User/missed-count/Parent 목록)

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/common/ForbiddenException.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/common/OwnershipGuard.java`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/common/GlobalExceptionHandler.java`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/user/UserController.java`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/parent/ParentController.java`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogController.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/user/UserControllerTest.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/parent/ParentControllerTest.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogControllerTest.java`

**Interfaces:**
- Consumes: `AuthInterceptor.currentUserId(HttpServletRequest)` (Task 3)
- Produces: `OwnershipGuard.requireOwner(Long resourceOwnerUserId, Long authenticatedUserId)` — 불일치 시 `ForbiddenException` 던짐(403). Task 5~7이 이 메서드를 재사용한다.

- [ ] **Step 1: 실패하는 테스트 추가**

`backend/src/test/java/com/chaenggyeodeurim/user/UserControllerTest.java`에 아래 테스트를 클래스 마지막에 추가:
```java
    @Test
    void getUser_asDifferentUser_returnsForbidden() throws Exception {
        UserRegisterRequest request = new UserRegisterRequest("kakao-forbidden", "박보호", "park2@example.com");
        String responseBody = mockMvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        UserResponse created = objectMapper.readValue(responseBody, UserResponse.class);
        String otherUsersToken = tokenService.issue(created.id() + 999);

        mockMvc.perform(get("/api/users/" + created.id())
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }
```

`backend/src/test/java/com/chaenggyeodeurim/parent/ParentControllerTest.java`에 아래 테스트를 클래스 마지막에 추가:
```java
    @Test
    void listParents_asDifferentUser_returnsForbidden() throws Exception {
        User user = userRepository.save(new User("kakao-parent-forbidden", "자녀A", "a@example.com"));
        String otherUsersToken = tokenService.issue(user.getId() + 999);

        mockMvc.perform(get("/api/users/" + user.getId() + "/parents")
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }
```

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogControllerTest.java`에 아래 테스트를 클래스 마지막에 추가:
```java
    @Test
    void missedLogsCount_asDifferentUser_returnsForbidden() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl-4", "자녀A", "a@example.com"));
        String otherUsersToken = tokenService.issue(user.getId() + 999);

        mockMvc.perform(get("/api/users/" + user.getId() + "/missed-logs-count")
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.user.UserControllerTest" --tests "com.chaenggyeodeurim.parent.ParentControllerTest" --tests "com.chaenggyeodeurim.medication.MedicationLogControllerTest"`
Expected: 새로 추가한 3개 테스트 FAIL (현재는 403 대신 200 반환)

- [ ] **Step 3: 구현**

`backend/src/main/java/com/chaenggyeodeurim/common/ForbiddenException.java`:
```java
package com.chaenggyeodeurim.common;

public class ForbiddenException extends RuntimeException {
    public ForbiddenException(String message) {
        super(message);
    }
}
```

`backend/src/main/java/com/chaenggyeodeurim/common/OwnershipGuard.java`:
```java
package com.chaenggyeodeurim.common;

public final class OwnershipGuard {

    private OwnershipGuard() {
    }

    public static void requireOwner(Long resourceOwnerUserId, Long authenticatedUserId) {
        if (!resourceOwnerUserId.equals(authenticatedUserId)) {
            throw new ForbiddenException("접근 권한이 없습니다.");
        }
    }
}
```

`backend/src/main/java/com/chaenggyeodeurim/common/GlobalExceptionHandler.java`에 추가 (기존 `handleNotFound` 메서드 아래):
```java
    @ExceptionHandler(ForbiddenException.class)
    public ResponseEntity<Map<String, String>> handleForbidden(ForbiddenException e) {
        log.debug("Forbidden: {}", e.getMessage());
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", e.getMessage()));
    }
```

`backend/src/main/java/com/chaenggyeodeurim/user/UserController.java` 전체 교체:
```java
package com.chaenggyeodeurim.user;

import com.chaenggyeodeurim.auth.AuthInterceptor;
import com.chaenggyeodeurim.common.OwnershipGuard;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @PostMapping
    public UserResponse register(@Valid @RequestBody UserRegisterRequest request) {
        User user = userService.registerOrGetUser(request.kakaoId(), request.name(), request.email());
        return UserResponse.from(user);
    }

    @GetMapping("/{id}")
    public UserResponse get(@PathVariable Long id, HttpServletRequest request) {
        OwnershipGuard.requireOwner(id, AuthInterceptor.currentUserId(request));
        return UserResponse.from(userService.getUser(id));
    }
}
```

`backend/src/main/java/com/chaenggyeodeurim/parent/ParentController.java`의 `register`, `list` 메서드만 아래로 교체 (`delete`, `linkKakao`는 Task 5에서 수정):
```java
    @PostMapping("/api/users/{userId}/parents")
    public ParentResponse register(@PathVariable Long userId, @Valid @RequestBody ParentRegisterRequest request,
                                    HttpServletRequest httpRequest) {
        OwnershipGuard.requireOwner(userId, AuthInterceptor.currentUserId(httpRequest));
        Parent parent = parentService.registerParent(userId, request.name(), request.kakaoTestUserId(), request.phone());
        return ParentResponse.from(parent);
    }

    @GetMapping("/api/users/{userId}/parents")
    public List<ParentResponse> list(@PathVariable Long userId, HttpServletRequest httpRequest) {
        OwnershipGuard.requireOwner(userId, AuthInterceptor.currentUserId(httpRequest));
        return parentService.listParents(userId).stream().map(ParentResponse::from).toList();
    }
```

같은 파일 상단 import에 추가:
```java
import com.chaenggyeodeurim.auth.AuthInterceptor;
import com.chaenggyeodeurim.common.OwnershipGuard;
import jakarta.servlet.http.HttpServletRequest;
```

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogController.java`의 `missedLogsCount` 메서드만 아래로 교체:
```java
    @GetMapping("/api/users/{userId}/missed-logs-count")
    public MissedLogsCountResponse missedLogsCount(@PathVariable Long userId, HttpServletRequest request) {
        OwnershipGuard.requireOwner(userId, AuthInterceptor.currentUserId(request));
        return new MissedLogsCountResponse(logService.countMissedLogs(userId));
    }
```

같은 파일 상단 import에 추가:
```java
import com.chaenggyeodeurim.auth.AuthInterceptor;
import com.chaenggyeodeurim.common.OwnershipGuard;
import jakarta.servlet.http.HttpServletRequest;
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd backend && ./gradlew test`
Expected: PASS (전체 — 기존 테스트가 계속 통과하는 이유: Task 3에서 이미 각 테스트가 "자신의" 토큰을 쓰도록 세팅해뒀기 때문)

- [ ] **Step 5: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/common/ForbiddenException.java backend/src/main/java/com/chaenggyeodeurim/common/OwnershipGuard.java backend/src/main/java/com/chaenggyeodeurim/common/GlobalExceptionHandler.java backend/src/main/java/com/chaenggyeodeurim/user/UserController.java backend/src/main/java/com/chaenggyeodeurim/parent/ParentController.java backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogController.java backend/src/test/java/com/chaenggyeodeurim/user/UserControllerTest.java backend/src/test/java/com/chaenggyeodeurim/parent/ParentControllerTest.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogControllerTest.java
git commit -m "feat: add ownership guard and self-scope checks"
```

---

## Task 5: Parent 삭제/카카오 연동 소유권 검사

**Files:**
- Modify: `backend/src/main/java/com/chaenggyeodeurim/parent/ParentService.java`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/parent/ParentController.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/parent/ParentControllerTest.java`

**Interfaces:**
- Consumes: `OwnershipGuard.requireOwner` (Task 4)
- Produces: `ParentService.deleteParent(Long parentId, Long authenticatedUserId)`, `ParentService.linkKakaoAccount(Long parentId, String code, String redirectUri, Long authenticatedUserId)` — 시그니처 변경, 다른 곳에서 이 메서드를 호출하는 곳은 `ParentController`뿐이다.

- [ ] **Step 1: 실패하는 테스트 추가**

`backend/src/test/java/com/chaenggyeodeurim/parent/ParentControllerTest.java`에 아래 테스트를 클래스 마지막에 추가:
```java
    @Test
    void deleteParent_asDifferentUser_returnsForbidden() throws Exception {
        User owner = userRepository.save(new User("kakao-parent-owner", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(owner, "엄마", "kakao-test-owner", "010-0000-0000"));
        String otherUsersToken = tokenService.issue(owner.getId() + 999);

        mockMvc.perform(delete("/api/parents/" + parent.getId())
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void linkKakaoAccount_asDifferentUser_returnsForbidden() throws Exception {
        User owner = userRepository.save(new User("kakao-parent-owner-2", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(owner, "엄마", "kakao-test-owner-2", "010-0000-0000"));
        String otherUsersToken = tokenService.issue(owner.getId() + 999);
        KakaoLinkRequest linkRequest = new KakaoLinkRequest("auth-code", "http://localhost:3000/parent-cb");

        mockMvc.perform(post("/api/parents/" + parent.getId() + "/kakao-link")
                        .header("Authorization", "Bearer " + otherUsersToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(linkRequest)))
                .andExpect(status().isForbidden());
    }
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.parent.ParentControllerTest"`
Expected: 새로 추가한 2개 테스트 FAIL

- [ ] **Step 3: 구현**

`backend/src/main/java/com/chaenggyeodeurim/parent/ParentService.java`의 `deleteParent`, `linkKakaoAccount` 메서드만 아래로 교체:
```java
    @Transactional
    public void deleteParent(Long parentId, Long authenticatedUserId) {
        Parent parent = parentRepository.findById(parentId)
                .orElseThrow(() -> new NoSuchElementException("Parent not found: " + parentId));
        OwnershipGuard.requireOwner(parent.getUser().getId(), authenticatedUserId);
        for (MedicationSchedule schedule : scheduleRepository.findByParentId(parentId)) {
            logRepository.deleteByScheduleId(schedule.getId());
        }
        scheduleRepository.deleteByParentId(parentId);
        parentRepository.deleteById(parentId);
    }

    @Transactional
    public Parent linkKakaoAccount(Long parentId, String code, String redirectUri, Long authenticatedUserId) {
        Parent parent = parentRepository.findById(parentId)
                .orElseThrow(() -> new NoSuchElementException("Parent not found: " + parentId));
        OwnershipGuard.requireOwner(parent.getUser().getId(), authenticatedUserId);
        KakaoTokenResponse token = kakaoOAuthClient.exchangeToken(code, redirectUri);
        LocalDateTime expiresAt = LocalDateTime.now().plusSeconds(token.expiresInSeconds());
        parent.updateKakaoTokens(token.accessToken(), token.refreshToken(), expiresAt);
        return parentRepository.save(parent);
    }
```

같은 파일 상단 import에 추가:
```java
import com.chaenggyeodeurim.common.OwnershipGuard;
```

`backend/src/main/java/com/chaenggyeodeurim/parent/ParentController.java`의 `delete`, `linkKakao` 메서드만 아래로 교체:
```java
    @DeleteMapping("/api/parents/{parentId}")
    public ResponseEntity<Void> delete(@PathVariable Long parentId, HttpServletRequest httpRequest) {
        parentService.deleteParent(parentId, AuthInterceptor.currentUserId(httpRequest));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/parents/{parentId}/kakao-link")
    public ParentResponse linkKakao(@PathVariable Long parentId, @Valid @RequestBody KakaoLinkRequest request,
                                     HttpServletRequest httpRequest) {
        Parent parent = parentService.linkKakaoAccount(
                parentId, request.code(), request.redirectUri(), AuthInterceptor.currentUserId(httpRequest));
        return ParentResponse.from(parent);
    }
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.parent.ParentControllerTest"`
Expected: PASS (전체)

- [ ] **Step 5: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/parent/ParentService.java backend/src/main/java/com/chaenggyeodeurim/parent/ParentController.java backend/src/test/java/com/chaenggyeodeurim/parent/ParentControllerTest.java
git commit -m "feat: enforce parent ownership on delete and kakao-link"
```

---

## Task 6: MedicationSchedule 소유권 검사

**Files:**
- Modify: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationScheduleService.java`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationScheduleController.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationScheduleControllerTest.java`

**Interfaces:**
- Consumes: `OwnershipGuard.requireOwner` (Task 4)
- Produces: `MedicationScheduleService`의 `createSchedule`/`listSchedules`/`setActive`/`deleteSchedule`에 `Long authenticatedUserId` 파라미터 추가.

- [ ] **Step 1: 실패하는 테스트 추가**

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationScheduleControllerTest.java`에 아래 테스트를 클래스 마지막에 추가:
```java
    @Test
    void createSchedule_asDifferentUser_returnsForbidden() throws Exception {
        User owner = userRepository.save(new User("kakao-sched-owner", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(owner, "엄마", "kakao-test-sched-owner", "010-0000-0000"));
        String otherUsersToken = tokenService.issue(owner.getId() + 999);

        ScheduleRegisterRequest request = new ScheduleRegisterRequest("혈압약", "08:00", List.of("MONDAY"));

        mockMvc.perform(post("/api/parents/" + parent.getId() + "/schedules")
                        .header("Authorization", "Bearer " + otherUsersToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden());
    }

    @Test
    void listSchedules_asDifferentUser_returnsForbidden() throws Exception {
        User owner = userRepository.save(new User("kakao-sched-owner-2", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(owner, "엄마", "kakao-test-sched-owner-2", "010-0000-0000"));
        String otherUsersToken = tokenService.issue(owner.getId() + 999);

        mockMvc.perform(get("/api/parents/" + parent.getId() + "/schedules")
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void setActive_asDifferentUser_returnsForbidden() throws Exception {
        User owner = userRepository.save(new User("kakao-sched-owner-3", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(owner, "엄마", "kakao-test-sched-owner-3", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", java.time.LocalTime.of(8, 0), Set.of(java.time.DayOfWeek.MONDAY)));
        String otherUsersToken = tokenService.issue(owner.getId() + 999);

        mockMvc.perform(patch("/api/schedules/" + schedule.getId() + "/active")
                        .header("Authorization", "Bearer " + otherUsersToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ScheduleActiveRequest(false))))
                .andExpect(status().isForbidden());
    }

    @Test
    void deleteSchedule_asDifferentUser_returnsForbidden() throws Exception {
        User owner = userRepository.save(new User("kakao-sched-owner-4", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(owner, "엄마", "kakao-test-sched-owner-4", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", java.time.LocalTime.of(8, 0), Set.of(java.time.DayOfWeek.MONDAY)));
        String otherUsersToken = tokenService.issue(owner.getId() + 999);

        mockMvc.perform(delete("/api/schedules/" + schedule.getId())
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }
```

파일 상단 import에 `java.util.Set;` 추가 (아직 없다면).

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationScheduleControllerTest"`
Expected: 새로 추가한 4개 테스트 FAIL

- [ ] **Step 3: 구현**

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationScheduleService.java` 전체 교체:
```java
package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.common.OwnershipGuard;
import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;

@Service
public class MedicationScheduleService {

    private final MedicationScheduleRepository scheduleRepository;
    private final ParentRepository parentRepository;
    private final MedicationLogRepository logRepository;

    public MedicationScheduleService(MedicationScheduleRepository scheduleRepository, ParentRepository parentRepository,
                                      MedicationLogRepository logRepository) {
        this.scheduleRepository = scheduleRepository;
        this.parentRepository = parentRepository;
        this.logRepository = logRepository;
    }

    @Transactional
    public MedicationSchedule createSchedule(Long parentId, String medName, LocalTime reminderTime,
                                              Set<DayOfWeek> daysOfWeek, Long authenticatedUserId) {
        Parent parent = parentRepository.findById(parentId)
                .orElseThrow(() -> new NoSuchElementException("Parent not found: " + parentId));
        OwnershipGuard.requireOwner(parent.getUser().getId(), authenticatedUserId);
        return scheduleRepository.save(new MedicationSchedule(parent, medName, reminderTime, daysOfWeek));
    }

    @Transactional
    public List<MedicationSchedule> listSchedules(Long parentId, Long authenticatedUserId) {
        Parent parent = parentRepository.findById(parentId)
                .orElseThrow(() -> new NoSuchElementException("Parent not found: " + parentId));
        OwnershipGuard.requireOwner(parent.getUser().getId(), authenticatedUserId);
        return scheduleRepository.findByParentId(parentId);
    }

    @Transactional
    public void setActive(Long scheduleId, boolean active, Long authenticatedUserId) {
        MedicationSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new NoSuchElementException("Schedule not found: " + scheduleId));
        OwnershipGuard.requireOwner(schedule.getParent().getUser().getId(), authenticatedUserId);
        schedule.setActive(active);
        scheduleRepository.save(schedule);
    }

    @Transactional
    public void deleteSchedule(Long scheduleId, Long authenticatedUserId) {
        MedicationSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new NoSuchElementException("Schedule not found: " + scheduleId));
        OwnershipGuard.requireOwner(schedule.getParent().getUser().getId(), authenticatedUserId);
        logRepository.deleteByScheduleId(scheduleId);
        scheduleRepository.deleteById(scheduleId);
    }
}
```

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationScheduleController.java` 전체 교체:
```java
package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.auth.AuthInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
public class MedicationScheduleController {

    private final MedicationScheduleService scheduleService;

    public MedicationScheduleController(MedicationScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @PostMapping("/api/parents/{parentId}/schedules")
    public ScheduleResponse create(@PathVariable Long parentId, @Valid @RequestBody ScheduleRegisterRequest request,
                                    HttpServletRequest httpRequest) {
        Set<DayOfWeek> days = request.daysOfWeek().stream().map(DayOfWeek::valueOf).collect(Collectors.toSet());
        LocalTime reminderTime = LocalTime.parse(request.reminderTime());
        MedicationSchedule schedule = scheduleService.createSchedule(
                parentId, request.medName(), reminderTime, days, AuthInterceptor.currentUserId(httpRequest));
        return ScheduleResponse.from(schedule);
    }

    @GetMapping("/api/parents/{parentId}/schedules")
    public List<ScheduleResponse> list(@PathVariable Long parentId, HttpServletRequest httpRequest) {
        return scheduleService.listSchedules(parentId, AuthInterceptor.currentUserId(httpRequest))
                .stream().map(ScheduleResponse::from).toList();
    }

    @PatchMapping("/api/schedules/{id}/active")
    public ResponseEntity<Void> setActive(@PathVariable Long id, @Valid @RequestBody ScheduleActiveRequest request,
                                           HttpServletRequest httpRequest) {
        scheduleService.setActive(id, request.active(), AuthInterceptor.currentUserId(httpRequest));
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/api/schedules/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id, HttpServletRequest httpRequest) {
        scheduleService.deleteSchedule(id, AuthInterceptor.currentUserId(httpRequest));
        return ResponseEntity.noContent().build();
    }
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationScheduleControllerTest"`
Expected: PASS (전체)

- [ ] **Step 5: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/medication/MedicationScheduleService.java backend/src/main/java/com/chaenggyeodeurim/medication/MedicationScheduleController.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationScheduleControllerTest.java
git commit -m "feat: enforce schedule ownership on create/list/toggle/delete"
```

---

## Task 7: MedicationLog 목록 조회 소유권 검사

**Files:**
- Modify: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogService.java`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogController.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogControllerTest.java`

**Interfaces:**
- Consumes: `OwnershipGuard.requireOwner` (Task 4)
- Produces: `MedicationLogService.listLogs(Long scheduleId, Long authenticatedUserId)` — 시그니처 변경.

- [ ] **Step 1: 실패하는 테스트 추가**

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogControllerTest.java`에 아래 테스트를 클래스 마지막에 추가:
```java
    @Test
    void listLogs_asDifferentUser_returnsForbidden() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl-5", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-5", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        String otherUsersToken = tokenService.issue(user.getId() + 999);

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs")
                        .header("Authorization", "Bearer " + otherUsersToken))
                .andExpect(status().isForbidden());
    }
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogControllerTest"`
Expected: 새로 추가한 테스트 FAIL

- [ ] **Step 3: 구현**

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogService.java`의 `listLogs` 메서드만 아래로 교체:
```java
    @Transactional
    public List<MedicationLog> listLogs(Long scheduleId, Long authenticatedUserId) {
        MedicationSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new NoSuchElementException("Schedule not found: " + scheduleId));
        OwnershipGuard.requireOwner(schedule.getParent().getUser().getId(), authenticatedUserId);
        return logRepository.findByScheduleId(scheduleId);
    }
```

같은 파일 상단 import에 추가:
```java
import com.chaenggyeodeurim.common.OwnershipGuard;
import org.springframework.transaction.annotation.Transactional;
```

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogController.java`의 `list` 메서드만 아래로 교체:
```java
    @GetMapping("/api/schedules/{scheduleId}/logs")
    public List<LogResponse> list(@PathVariable Long scheduleId, HttpServletRequest request) {
        return logService.listLogs(scheduleId, AuthInterceptor.currentUserId(request)).stream().map(LogResponse::from).toList();
    }
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd backend && ./gradlew test`
Expected: PASS (백엔드 전체 테스트 스위트)

- [ ] **Step 5: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogService.java backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogController.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogControllerTest.java
git commit -m "feat: enforce schedule ownership on log listing"
```

---

## Task 8: 프로덕션 DB 프로파일(PostgreSQL) + CORS

**Files:**
- Modify: `backend/build.gradle`
- Create: `backend/src/main/resources/application-prod.yml`
- Modify: `backend/src/main/resources/application.yml`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/auth/WebConfig.java`
- Create: `backend/src/test/java/com/chaenggyeodeurim/auth/WebConfigCorsTest.java`

**Interfaces:**
- Consumes: 없음
- Produces: `SPRING_PROFILES_ACTIVE=prod`로 Postgres 사용, `cors.allowed-origin` 환경변수로 CORS 허용 origin 설정. Task 13(배포 실행)이 이 환경변수들을 Render에 설정한다.

- [ ] **Step 1: 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/auth/WebConfigCorsTest.java`:
```java
package com.chaenggyeodeurim.auth;

import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WebConfigCorsTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private TokenService tokenService;

    @Test
    void allowedOrigin_receivesCorsHeader() throws Exception {
        User user = userRepository.save(new User("kakao-cors-1", "자녀A", "a@example.com"));
        String token = tokenService.issue(user.getId());

        mockMvc.perform(get("/api/users/" + user.getId())
                        .header("Authorization", "Bearer " + token)
                        .header("Origin", "http://localhost:5173"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.auth.WebConfigCorsTest"`
Expected: FAIL (`cors.allowed-origin` 프로퍼티가 없어 컨텍스트 로딩 실패, 또는 CORS 헤더 없음)

- [ ] **Step 3: 구현**

`backend/build.gradle`의 `dependencies` 블록에 추가:
```groovy
    runtimeOnly 'org.postgresql:postgresql'
```

`backend/src/main/resources/application.yml`에 추가 (파일 마지막):
```yaml
cors:
  allowed-origin: ${FRONTEND_ORIGIN:http://localhost:5173}
```

`backend/src/main/resources/application-prod.yml` 신규 작성:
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

`backend/src/main/java/com/chaenggyeodeurim/auth/WebConfig.java` 전체 교체:
```java
package com.chaenggyeodeurim.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;
    private final String allowedOrigin;

    public WebConfig(AuthInterceptor authInterceptor, @Value("${cors.allowed-origin}") String allowedOrigin) {
        this.authInterceptor = authInterceptor;
        this.allowedOrigin = allowedOrigin;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/**", "/api/users", "/api/logs/*/confirm");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigin)
                .allowedMethods("GET", "POST", "PATCH", "DELETE")
                .allowedHeaders("*");
    }
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd backend && ./gradlew test`
Expected: PASS (전체)

- [ ] **Step 5: 커밋**

```bash
git add backend/build.gradle backend/src/main/resources/application.yml backend/src/main/resources/application-prod.yml backend/src/main/java/com/chaenggyeodeurim/auth/WebConfig.java backend/src/test/java/com/chaenggyeodeurim/auth/WebConfigCorsTest.java
git commit -m "feat: add production Postgres profile and CORS config"
```

---

## Task 9: 백엔드 Dockerfile

**Files:**
- Create: `backend/Dockerfile`
- Create: `backend/.dockerignore`

**Interfaces:**
- Consumes: `backend/build.gradle`의 `bootJar` 태스크 (Spring Boot 기본 제공)
- Produces: `chaenggyeodeurim-backend` 이미지, 8080 포트 노출. Task 13(Render 설정)이 이 Dockerfile을 빌드 소스로 사용한다.

- [ ] **Step 1: Dockerfile 작성**

`backend/Dockerfile`:
```dockerfile
FROM gradle:8.7-jdk17 AS build
WORKDIR /app
COPY . .
RUN gradle bootJar --no-daemon -x test

FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

`backend/.dockerignore`:
```
build/
.gradle/
data/
```

- [ ] **Step 2: 로컬에서 빌드 검증**

Run: `cd backend && docker build -t chaenggyeodeurim-backend .`
Expected: 이미지 빌드 성공 (`Successfully tagged chaenggyeodeurim-backend`). Docker가 로컬에 없다면 이 단계는 Task 13의 Render 첫 배포 시점에 검증한다.

- [ ] **Step 3: 커밋**

```bash
git add backend/Dockerfile backend/.dockerignore
git commit -m "build: add backend Dockerfile for Render deployment"
```

---

## Task 10: 프론트엔드 — 토큰 저장 + Authorization 헤더 + API base URL

**Files:**
- Modify: `frontend/src/api/auth.ts`
- Modify: `frontend/src/api/client.ts`
- Modify: `frontend/src/auth/AuthContext.test.tsx`
- Modify: `frontend/src/pages/OAuthCallbackPage.test.tsx`
- Test: `frontend/src/api/client.test.ts`

**Interfaces:**
- Consumes: 백엔드 `AuthenticatedUserResponse`의 `token` 필드 (Task 2)
- Produces: `apiRequest`가 저장된 토큰을 `Authorization: Bearer <token>` 헤더로 자동 첨부. `CurrentUser.token: string` 필드.

**참고 (스코프 결정)**: `AppLayout.test.tsx`, `ParentsPage.test.tsx`, `ProtectedRoute.test.tsx`, `App.integration.test.tsx` 등 다른 파일의 `localStorage.setItem('chaenggyeodeurim.currentUser', JSON.stringify({...}))` 픽스처들은 `token` 필드 없이도 컴파일/테스트 통과에 지장이 없다 (해당 객체 리터럴이 `CurrentUser` 타입으로 검사되지 않고, 어떤 테스트도 요청 헤더를 검증하지 않기 때문). 따라서 이 태스크에서는 건드리지 않는다.

- [ ] **Step 1: 실패하는 테스트 작성**

`frontend/src/api/client.test.ts` 신규 작성:
```ts
import { http, HttpResponse } from 'msw';
import { setupServer } from 'msw/node';
import { afterAll, afterEach, beforeAll, beforeEach, describe, expect, it } from 'vitest';
import { apiRequest } from './client';

let receivedAuthHeader: string | null = null;

const server = setupServer(
  http.get('/api/ping', ({ request }) => {
    receivedAuthHeader = request.headers.get('Authorization');
    return HttpResponse.json({ ok: true });
  })
);

beforeAll(() => server.listen());
afterEach(() => {
  server.resetHandlers();
  receivedAuthHeader = null;
});
afterAll(() => server.close());

describe('apiRequest', () => {
  beforeEach(() => localStorage.clear());

  it('attaches the stored token as a Bearer Authorization header', async () => {
    localStorage.setItem(
      'chaenggyeodeurim.currentUser',
      JSON.stringify({ id: 1, kakaoId: 'kakao-1', name: '김보호', email: null, token: 'abc123' })
    );

    await apiRequest('/ping');

    expect(receivedAuthHeader).toBe('Bearer abc123');
  });

  it('sends no Authorization header when not logged in', async () => {
    await apiRequest('/ping');

    expect(receivedAuthHeader).toBeNull();
  });
});
```

또한 `frontend/src/auth/AuthContext.test.tsx`의 11번째 줄(`login({...})` 호출)을 아래로 교체:
```tsx
      <button onClick={() => login({ id: 1, kakaoId: 'kakao-1', name: '김보호', email: null, token: 'token-1' })}>login</button>
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd frontend && npm test -- client.test`
Expected: FAIL (`apiRequest`가 아직 헤더를 붙이지 않음)

Run: `cd frontend && npm test -- AuthContext`
Expected: FAIL (컴파일 에러 — `CurrentUser`에 아직 `token`이 없어서 초과 프로퍼티로 타입 에러, 혹은 통과하지만 다음 스텝에서 인터페이스를 바꾸면 깨짐 — 순서상 정상)

- [ ] **Step 3: 구현**

`frontend/src/api/auth.ts` 전체 교체:
```ts
import { apiRequest } from './client';

export interface CurrentUser {
  id: number;
  kakaoId: string;
  name: string;
  email: string | null;
  token: string;
}

export function loginWithKakao(code: string, redirectUri: string): Promise<CurrentUser> {
  return apiRequest<CurrentUser>('/auth/kakao/login', {
    method: 'POST',
    body: JSON.stringify({ code, redirectUri }),
  });
}
```

`frontend/src/api/client.ts` 전체 교체:
```ts
const API_BASE_URL = import.meta.env.VITE_API_BASE_URL ?? '/api';
const STORAGE_KEY = 'chaenggyeodeurim.currentUser';

export class ApiError extends Error {
  constructor(public status: number, message: string) {
    super(message);
  }
}

function getStoredToken(): string | null {
  const raw = localStorage.getItem(STORAGE_KEY);
  if (!raw) return null;
  try {
    const parsed = JSON.parse(raw) as { token?: string };
    return parsed.token ?? null;
  } catch {
    return null;
  }
}

export async function apiRequest<T>(path: string, options: RequestInit = {}): Promise<T> {
  const token = getStoredToken();
  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...options.headers,
    },
  });

  if (!response.ok) {
    const body = await response.json().catch(() => ({ error: response.statusText }));
    throw new ApiError(response.status, body.error ?? '요청 처리 중 오류가 발생했습니다.');
  }

  const text = await response.text();
  if (!text) {
    return undefined as T;
  }

  return JSON.parse(text) as T;
}
```

`frontend/src/pages/OAuthCallbackPage.test.tsx`의 MSW mock 응답에 `token` 필드 추가 (9~13번째 줄):
```tsx
const server = setupServer(
  http.post('/api/auth/kakao/login', () =>
    HttpResponse.json({ id: 1, kakaoId: 'kakao-1', name: '김보호', email: null, token: 'test-token' })
  )
);
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd frontend && npm test`
Expected: PASS (전체 — client.test.ts 포함)

- [ ] **Step 5: 커밋**

```bash
git add frontend/src/api/auth.ts frontend/src/api/client.ts frontend/src/api/client.test.ts frontend/src/auth/AuthContext.test.tsx frontend/src/pages/OAuthCallbackPage.test.tsx
git commit -m "feat: attach stored auth token to API requests"
```

---

## Task 11: 프론트엔드 — Vercel SPA 라우팅 설정

**Files:**
- Create: `frontend/vercel.json`

**Interfaces:**
- Consumes: 없음
- Produces: Vercel이 모든 경로를 `index.html`로 서빙하도록 하는 rewrite 규칙. Task 13(Vercel 배포)이 이 파일을 사용한다.

- [ ] **Step 1: 파일 작성**

`frontend/vercel.json`:
```json
{
  "rewrites": [
    { "source": "/(.*)", "destination": "/index.html" }
  ]
}
```

- [ ] **Step 2: 검증**

자동화된 테스트는 없다 (정적 배포 설정). Task 13에서 Vercel에 실제 배포한 뒤 `/oauth/callback`, `/parents/kakao-callback` 같은 하위 경로를 새로고침해도 404가 나지 않는지 수동으로 확인한다.

- [ ] **Step 3: 커밋**

```bash
git add frontend/vercel.json
git commit -m "build: add Vercel SPA rewrite config"
```

---

## Task 12: GitHub Actions CI/CD 워크플로우

**Files:**
- Create: `.github/workflows/deploy.yml`

**Interfaces:**
- Consumes: `RENDER_DEPLOY_HOOK_URL` GitHub Actions secret (Task 13에서 등록)
- Produces: master push 시 백엔드/프론트엔드 테스트 실행 후 Render 배포 트리거.

- [ ] **Step 1: 워크플로우 작성**

`.github/workflows/deploy.yml`:
```yaml
name: Deploy

on:
  push:
    branches: [master]

jobs:
  backend-test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '17'
      - name: Run backend tests
        working-directory: backend
        run: ./gradlew test

  frontend-test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-node@v4
        with:
          node-version: '20'
      - name: Install frontend dependencies
        working-directory: frontend
        run: npm ci
      - name: Run frontend tests
        working-directory: frontend
        run: npm test

  deploy:
    needs: [backend-test, frontend-test]
    runs-on: ubuntu-latest
    steps:
      - name: Trigger Render deploy
        run: curl -fsS -X POST "${{ secrets.RENDER_DEPLOY_HOOK_URL }}"
```

- [ ] **Step 2: YAML 문법 검증**

Run: `python -c "import yaml; yaml.safe_load(open('.github/workflows/deploy.yml'))" `
Expected: 에러 없이 종료 (python/PyYAML이 없다면 `cat .github/workflows/deploy.yml`로 들여쓰기를 육안 검토)

- [ ] **Step 3: 커밋**

```bash
git add .github/workflows/deploy.yml
git commit -m "ci: add GitHub Actions test-and-deploy workflow"
```

---

## Task 13: 배포 실행 + 수동 스모크 체크리스트

이 태스크는 코드가 아니라 각 플랫폼 대시보드에서 수행하는 1회성 운영 작업이다. Task 1~12가 모두 병합된 뒤 진행한다.

**Files:** 없음 (외부 플랫폼 설정)

- [x] **Step 1: Neon 프로젝트 생성** — 완료 (`ai-helper` 프로젝트, `production` 브랜치)

Neon(neon.tech)에서 새 프로젝트 생성 → PostgreSQL 연결 정보(호스트, DB명, 사용자, 비밀번호) 확보.

- [x] **Step 2: Render Web Service 생성** — 완료 (`https://ai-helper-lwbv.onrender.com`, Free 플랜)

Render 대시보드에서 "New Web Service" → GitHub 리포 연결, Root Directory `backend`, Dockerfile 빌드 선택. 환경변수 등록:
- `SPRING_PROFILES_ACTIVE=prod`
- `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD` (Neon 값)
- `KAKAO_REST_API_KEY` (카카오 개발자 콘솔 발급값)
- `KAKAO_CONFIRM_BASE_URL` (Render가 배정한 자기 자신의 공개 URL, 예: `https://chaenggyeodeurim-backend.onrender.com`)
- `FRONTEND_ORIGIN` (아래 Step 3에서 확정될 Vercel URL — 먼저 임시값을 넣고 Step 3 이후 갱신)
- `AUTH_TOKEN_SECRET` (openssl rand 등으로 생성한 임의의 긴 문자열)
- Deploy Hook URL을 복사해둔다 (Step 5에서 사용).

- [x] **Step 3: Vercel 프로젝트 생성** — 완료 (`https://ai-helper-sand.vercel.app`)

Vercel 대시보드에서 리포 연결, Root Directory `frontend`. 환경변수 등록:
- `VITE_API_BASE_URL` = Render 백엔드 공개 URL (예: `https://chaenggyeodeurim-backend.onrender.com/api`)
- `VITE_KAKAO_REST_API_KEY` (카카오 개발자 콘솔 발급값)

배포 후 확정된 Vercel URL을 Render의 `FRONTEND_ORIGIN` 환경변수에 반영한다.

- [x] **Step 4: 카카오 개발자 콘솔 Redirect URI 등록** — 완료 (새 앱 "챙겨드림" 생성, 클라이언트 시크릿 비활성화, 닉네임 필수/카카오톡 메시지 전송 선택 동의 설정, [앱 > 제품 링크 관리]에 Render 백엔드 도메인 등록 — 이게 없으면 카카오톡 메시지의 버튼 링크가 렌더링되지 않음)

카카오 개발자 콘솔 → 내 애플리케이션 → 카카오 로그인 → Redirect URI에 아래 두 URL 추가:
- `https://<vercel-url>/oauth/callback`
- `https://<vercel-url>/parents/kakao-callback`

- [x] **Step 5: GitHub Actions secret 등록** — 완료 (`RENDER_DEPLOY_HOOK_URL`)

GitHub 리포 Settings → Secrets and variables → Actions → `RENDER_DEPLOY_HOOK_URL`에 Step 2에서 복사한 Render Deploy Hook URL 등록.

- [x] **Step 6: master에 push하여 파이프라인 확인** — 완료. `.github/workflows/deploy.yml`이 `branches: [master]`로 되어 있었으나 GitHub 원격 저장소의 기본 브랜치는 `main`이라 실제로는 전혀 트리거되지 않는 버그를 발견, `main`으로 수정 후 push하여 `backend-test` → `frontend-test` → `deploy` 전체 파이프라인 성공 확인 (commit `611254d`).

- [x] **Step 7: 수동 스모크 체크리스트** — 완료

1. [x] 카카오 테스트 계정으로 Vercel URL에 접속해 로그인 — 완료 (닉네임 "김종하"로 로그인 성공)
2. [x] 부모님 등록 — 완료 (등록/삭제/카카오 계정 연동까지 정상 동작 확인)
3. [x] 복약 스케줄 등록 — 완료. 등록 직후 메시지가 안 오는 문제를 발견 → 원인은 Render 서버가 UTC로 동작해 KST 입력 시각과 어긋난 것이었음. `TZ=Asia/Seoul` 환경변수 추가로 해결.
4. [x] 리마인더 발송/확인 링크 클릭 → 대시보드에 완료 상태 반영 확인 — 완료. 두 가지 버그를 발견해 수정: (1) `KakaoMessageClient`가 text 타입 템플릿에서 무시되는 `button_title` 필드를 쓰고 있어 버튼 없이 발송됨 → `buttons` 배열로 수정 (commit `9e3bc99`). (2) 카카오 개발자 콘솔의 [제품 링크 관리]에 웹 도메인이 하나도 등록돼 있지 않아 버튼 링크가 렌더링되지 않음 → Render 백엔드 도메인(`https://ai-helper-lwbv.onrender.com`) 등록으로 해결. 이후 실제 카카오톡에서 버튼 클릭 → 로그 상태 "복용 완료"로 반영 확인.
5. [x] 미응답 뱃지 정상 동작 확인 — 완료 (`MISSED_TIMEOUT`을 초과한 스케줄로 즉시 미응답 처리를 유발해 검증, 헤더에 "미응답 1건" 표시 확인)
6. [x] 브라우저 콘솔에 CORS 에러 없음 확인 — 완료
7. [x] Render에서 재배포(redeploy) 한 번 실행 후에도 Neon의 데이터가 유지되는지 확인 — 완료 (env var 수정으로 여러 차례 재배포, Neon은 외부 DB라 데이터 유지 구조적으로 보장됨)
