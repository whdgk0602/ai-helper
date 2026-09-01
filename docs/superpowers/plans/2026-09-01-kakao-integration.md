# 카카오 API 연동 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 자녀의 카카오 로그인, 부모님 카카오 계정 연동(메시지 수신용 토큰 저장),
복약 리마인더 카카오톡 메시지("나에게 보내기") 발송, 그리고 부모님이 메시지의
버튼을 한 번 클릭하면 안전하게 복용 완료 처리되는 웹링크 콜백까지 구현한다.
백엔드 핵심 도메인(`docs/superpowers/plans/2026-08-23-backend-core-domain.md`)은
이미 구현/병합되어 있으며, 이 계획은 그 위에 카카오 연동 계층을 이어붙인다.

**Architecture:** 순수 카카오 HTTP 클라이언트(`kakao` 패키지: `KakaoOAuthClient`,
`KakaoMessageClient`)는 우리 도메인을 전혀 알지 못하는 얇은 SDK 역할만 한다.
도메인 오케스트레이션(토큰 만료 확인/갱신, 재시도, 실패 기록)은
`medication.ReminderMessageService`와 `parent.ParentService`가 담당해
`kakao` 패키지가 JPA 엔티티에 의존하지 않도록 분리한다. 자녀 로그인은 신규
`auth` 패키지에서 처리한다. 실제 네트워크 호출은 프로덕션 코드에만 존재하며,
모든 테스트는 `MockRestServiceServer` 또는 Mockito로 카카오 서버 호출을
대체한다 (실제 카카오 API를 절대 호출하지 않는다).

**Tech Stack:** Java 17, Spring Boot 3.2.x, Spring Data JPA, H2, `RestTemplate`
(spring-boot-starter-web에 포함, 신규 의존성 추가 없음), JUnit5, Mockito,
MockMvc, `MockRestServiceServer`, Gradle(Groovy DSL)

**Spec:** `docs/superpowers/specs/2026-08-23-remote-eldercare-medication-design.md`
(4~6절: 카카오 API 제약, 데이터 모델, 에러 처리), `docs/PRD.md`

## Global Constraints

- Java 17 / Spring Boot 3.2.x / Gradle(Groovy DSL) 유지. 새 외부 HTTP 클라이언트
  라이브러리를 추가하지 않는다 — `RestTemplate`(spring-boot-starter-web 포함)만
  사용한다.
- 카카오 REST API 키/콜백 베이스 URL은 코드에 하드코딩하지 않고 환경변수
  (`KAKAO_REST_API_KEY`, `KAKAO_CONFIRM_BASE_URL`)로 주입하며, 값이 없을 때는
  로컬 개발/테스트용 기본값으로 폴백한다.
- `KakaoOAuthClient`, `KakaoMessageClient`는 실제 네트워크 호출 없이
  `MockRestServiceServer`로 요청/응답 포맷만 검증한다. 이 클라이언트들을
  사용하는 서비스/컨트롤러 테스트는 클라이언트를 Mockito `@Mock`/`@MockBean`으로
  대체한다. 어떤 테스트에서도 실제 카카오 서버(`kauth.kakao.com`,
  `kapi.kakao.com`)를 호출하지 않는다.
- 알림톡/친구톡(비즈니스 메시지) 관련 API 호출 코드를 추가하지 않는다. 카카오
  로그인 + "메시지 보내기"(나에게 보내기, `/v2/api/talk/memo/default/send`)
  API만 사용한다 — 설계문서 4절 준수.
- 부모님 측 UX는 버튼 클릭 1회를 넘지 않는다: 복용 확인 콜백은 GET 웹링크
  클릭만으로 완결되며, 로그인이나 추가 입력을 요구하지 않는다.
- 자녀 알림 UI(대시보드 뱃지, 발송 실패 표시)의 실제 화면 구현은 프론트엔드
  계획에서 다룬다. 이 계획은 `sendFailureReason`/`status=MISSED`를 API 응답으로
  노출하는 데까지만 다룬다.
- PRD의 Out-of-scope 항목(알림톡 전환, 안전확인, 커뮤니케이션, 다자녀 협업,
  결제)은 구현하지 않는다.

---

## Task 1: 카카오 설정값 & OAuth 클라이언트 (토큰 교환/갱신 + 프로필 조회)

**Files:**
- Modify: `backend/src/main/resources/application.yml`
- Modify: `backend/src/test/resources/application.yml`
- Create: `backend/src/main/java/com/chaenggyeodeurim/kakao/KakaoProperties.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/kakao/RestClientConfig.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/kakao/KakaoTokenResponse.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/kakao/KakaoProfileResponse.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/kakao/KakaoApiException.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/kakao/KakaoOAuthClient.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/kakao/KakaoOAuthClientTest.java`

**Interfaces:**
- Consumes: 없음 (최초 태스크)
- Produces: `KakaoTokenResponse(String accessToken, String refreshToken, long expiresInSeconds)`,
  `KakaoProfileResponse(String kakaoId, String nickname, String email)`,
  `KakaoApiException extends RuntimeException`,
  `KakaoOAuthClient.exchangeToken(String code, String redirectUri): KakaoTokenResponse`,
  `KakaoOAuthClient.refreshToken(String refreshToken): KakaoTokenResponse`,
  `KakaoOAuthClient.getProfile(String accessToken): KakaoProfileResponse`,
  `KakaoProperties` bean (`getRestApiKey()`, `getConfirmBaseUrl()`,
  `getOauth().getTokenUri()/getProfileUri()`, `getMessage().getSendUri()`),
  `RestTemplate` bean (다른 카카오 클라이언트 태스크가 재사용)

- [ ] **Step 1: application.yml에 카카오 설정 추가**

`backend/src/main/resources/application.yml` (전체 내용, 기존 spring 블록 뒤에
`kakao` 블록 추가):
```yaml
spring:
  datasource:
    url: jdbc:h2:file:./data/chaenggyeodeurim;AUTO_SERVER=TRUE
    driver-class-name: org.h2.Driver
    username: sa
    password:
  jpa:
    hibernate:
      ddl-auto: update
    open-in-view: false

kakao:
  rest-api-key: ${KAKAO_REST_API_KEY:test-rest-api-key}
  confirm-base-url: ${KAKAO_CONFIRM_BASE_URL:http://localhost:8080}
  oauth:
    token-uri: https://kauth.kakao.com/oauth/token
    profile-uri: https://kapi.kakao.com/v2/user/me
  message:
    send-uri: https://kapi.kakao.com/v2/api/talk/memo/default/send
```

`backend/src/test/resources/application.yml` (전체 내용 — `.invalid` TLD는
RFC 2606에 의해 절대 실제로 해석되지 않는 예약 도메인이라, 테스트 중 실수로
진짜 카카오 서버를 호출하는 버그가 생겨도 즉시 연결 실패로 드러난다):
```yaml
spring:
  datasource:
    url: jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1
    driver-class-name: org.h2.Driver
    username: sa
    password:
  jpa:
    hibernate:
      ddl-auto: create-drop
    open-in-view: false

kakao:
  rest-api-key: test-rest-api-key
  confirm-base-url: http://localhost:8080
  oauth:
    token-uri: http://kakao-test.invalid/oauth/token
    profile-uri: http://kakao-test.invalid/v2/user/me
  message:
    send-uri: http://kakao-test.invalid/v2/api/talk/memo/default/send
```

- [ ] **Step 2: 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/kakao/KakaoOAuthClientTest.java`:
```java
package com.chaenggyeodeurim.kakao;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KakaoOAuthClientTest {

    private KakaoProperties properties() {
        KakaoProperties properties = new KakaoProperties();
        properties.setRestApiKey("test-key");
        properties.getOauth().setTokenUri("http://kakao-test.invalid/oauth/token");
        properties.getOauth().setProfileUri("http://kakao-test.invalid/v2/user/me");
        return properties;
    }

    @Test
    void exchangeToken_parsesAccessAndRefreshToken() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoOAuthClient client = new KakaoOAuthClient(restTemplate, properties());

        server.expect(requestTo("http://kakao-test.invalid/oauth/token"))
                .andExpect(method(POST))
                .andRespond(withSuccess(
                        "{\"access_token\":\"acc-1\",\"refresh_token\":\"ref-1\",\"expires_in\":21599}",
                        MediaType.APPLICATION_JSON));

        KakaoTokenResponse result = client.exchangeToken("auth-code", "http://localhost:3000/callback");

        assertThat(result.accessToken()).isEqualTo("acc-1");
        assertThat(result.refreshToken()).isEqualTo("ref-1");
        assertThat(result.expiresInSeconds()).isEqualTo(21599);
        server.verify();
    }

    @Test
    void refreshToken_parsesNewAccessToken() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoOAuthClient client = new KakaoOAuthClient(restTemplate, properties());

        server.expect(requestTo("http://kakao-test.invalid/oauth/token"))
                .andExpect(method(POST))
                .andRespond(withSuccess(
                        "{\"access_token\":\"acc-2\",\"refresh_token\":\"ref-1\",\"expires_in\":21599}",
                        MediaType.APPLICATION_JSON));

        KakaoTokenResponse result = client.refreshToken("ref-1");

        assertThat(result.accessToken()).isEqualTo("acc-2");
        server.verify();
    }

    @Test
    void getProfile_parsesKakaoIdNicknameAndEmail() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoOAuthClient client = new KakaoOAuthClient(restTemplate, properties());

        server.expect(requestTo("http://kakao-test.invalid/v2/user/me"))
                .andExpect(method(GET))
                .andRespond(withSuccess(
                        "{\"id\":123456,\"kakao_account\":{\"email\":\"a@example.com\",\"profile\":{\"nickname\":\"홍길동\"}}}",
                        MediaType.APPLICATION_JSON));

        KakaoProfileResponse result = client.getProfile("acc-1");

        assertThat(result.kakaoId()).isEqualTo("123456");
        assertThat(result.nickname()).isEqualTo("홍길동");
        assertThat(result.email()).isEqualTo("a@example.com");
        server.verify();
    }

    @Test
    void exchangeToken_wrapsHttpErrorAsKakaoApiException() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoOAuthClient client = new KakaoOAuthClient(restTemplate, properties());

        server.expect(requestTo("http://kakao-test.invalid/oauth/token"))
                .andRespond(withBadRequest());

        assertThatThrownBy(() -> client.exchangeToken("bad-code", "http://localhost/cb"))
                .isInstanceOf(KakaoApiException.class);
    }
}
```

- [ ] **Step 3: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.kakao.KakaoOAuthClientTest"`
Expected: FAIL (컴파일 실패 — `KakaoProperties`, `KakaoOAuthClient`,
`KakaoTokenResponse`, `KakaoProfileResponse`, `KakaoApiException`가 없음)

- [ ] **Step 4: 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/kakao/KakaoProperties.java`:
```java
package com.chaenggyeodeurim.kakao;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "kakao")
public class KakaoProperties {

    private String restApiKey;
    private String confirmBaseUrl;
    private final Oauth oauth = new Oauth();
    private final Message message = new Message();

    public String getRestApiKey() {
        return restApiKey;
    }

    public void setRestApiKey(String restApiKey) {
        this.restApiKey = restApiKey;
    }

    public String getConfirmBaseUrl() {
        return confirmBaseUrl;
    }

    public void setConfirmBaseUrl(String confirmBaseUrl) {
        this.confirmBaseUrl = confirmBaseUrl;
    }

    public Oauth getOauth() {
        return oauth;
    }

    public Message getMessage() {
        return message;
    }

    public static class Oauth {
        private String tokenUri;
        private String profileUri;

        public String getTokenUri() {
            return tokenUri;
        }

        public void setTokenUri(String tokenUri) {
            this.tokenUri = tokenUri;
        }

        public String getProfileUri() {
            return profileUri;
        }

        public void setProfileUri(String profileUri) {
            this.profileUri = profileUri;
        }
    }

    public static class Message {
        private String sendUri;

        public String getSendUri() {
            return sendUri;
        }

        public void setSendUri(String sendUri) {
            this.sendUri = sendUri;
        }
    }
}
```

`backend/src/main/java/com/chaenggyeodeurim/kakao/RestClientConfig.java`:
```java
package com.chaenggyeodeurim.kakao;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
public class RestClientConfig {

    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder) {
        return builder.build();
    }
}
```

`backend/src/main/java/com/chaenggyeodeurim/kakao/KakaoTokenResponse.java`:
```java
package com.chaenggyeodeurim.kakao;

public record KakaoTokenResponse(String accessToken, String refreshToken, long expiresInSeconds) {
}
```

`backend/src/main/java/com/chaenggyeodeurim/kakao/KakaoProfileResponse.java`:
```java
package com.chaenggyeodeurim.kakao;

public record KakaoProfileResponse(String kakaoId, String nickname, String email) {
}
```

`backend/src/main/java/com/chaenggyeodeurim/kakao/KakaoApiException.java`:
```java
package com.chaenggyeodeurim.kakao;

public class KakaoApiException extends RuntimeException {

    public KakaoApiException(String message) {
        super(message);
    }

    public KakaoApiException(String message, Throwable cause) {
        super(message, cause);
    }
}
```

`backend/src/main/java/com/chaenggyeodeurim/kakao/KakaoOAuthClient.java`:
```java
package com.chaenggyeodeurim.kakao;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@Component
public class KakaoOAuthClient {

    private final RestTemplate restTemplate;
    private final KakaoProperties properties;

    public KakaoOAuthClient(RestTemplate restTemplate, KakaoProperties properties) {
        this.restTemplate = restTemplate;
        this.properties = properties;
    }

    public KakaoTokenResponse exchangeToken(String code, String redirectUri) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("grant_type", "authorization_code");
        body.add("client_id", properties.getRestApiKey());
        body.add("redirect_uri", redirectUri);
        body.add("code", code);
        return requestToken(body);
    }

    public KakaoTokenResponse refreshToken(String refreshToken) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("grant_type", "refresh_token");
        body.add("client_id", properties.getRestApiKey());
        body.add("refresh_token", refreshToken);
        return requestToken(body);
    }

    private KakaoTokenResponse requestToken(MultiValueMap<String, String> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);

        try {
            KakaoTokenApiResponse response = restTemplate.postForObject(
                    properties.getOauth().getTokenUri(), request, KakaoTokenApiResponse.class);
            if (response == null) {
                throw new KakaoApiException("카카오 토큰 응답이 비어있습니다");
            }
            return new KakaoTokenResponse(response.accessToken(), response.refreshToken(), response.expiresIn());
        } catch (RestClientException e) {
            throw new KakaoApiException("카카오 토큰 발급 실패: " + e.getMessage(), e);
        }
    }

    public KakaoProfileResponse getProfile(String accessToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        HttpEntity<Void> request = new HttpEntity<>(headers);

        try {
            KakaoProfileApiResponse response = restTemplate.exchange(
                    properties.getOauth().getProfileUri(), HttpMethod.GET, request, KakaoProfileApiResponse.class).getBody();
            if (response == null) {
                throw new KakaoApiException("카카오 프로필 응답이 비어있습니다");
            }
            String email = response.kakaoAccount() == null ? null : response.kakaoAccount().email();
            String nickname = response.kakaoAccount() == null || response.kakaoAccount().profile() == null
                    ? null : response.kakaoAccount().profile().nickname();
            return new KakaoProfileResponse(String.valueOf(response.id()), nickname, email);
        } catch (RestClientException e) {
            throw new KakaoApiException("카카오 프로필 조회 실패: " + e.getMessage(), e);
        }
    }

    private record KakaoTokenApiResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("refresh_token") String refreshToken,
            @JsonProperty("expires_in") long expiresIn) {
    }

    private record KakaoProfileApiResponse(Long id, @JsonProperty("kakao_account") KakaoAccountApi kakaoAccount) {
    }

    private record KakaoAccountApi(String email, KakaoProfileApi profile) {
    }

    private record KakaoProfileApi(String nickname) {
    }
}
```

- [ ] **Step 5: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.kakao.KakaoOAuthClientTest"`
Expected: PASS

- [ ] **Step 6: 전체 기존 테스트가 여전히 통과하는지 확인 (새 빈 등록으로 인한 컨텍스트 로딩 영향 점검)**

Run: `cd backend && ./gradlew clean test`
Expected: 모든 테스트(기존 + 신규) PASS. `RestTemplateBuilder`는 Spring Boot가
자동 설정하므로 `RestClientConfig`/`KakaoProperties`/`KakaoOAuthClient` 빈
추가만으로 기존 `@SpringBootTest` 컨텍스트 로딩이 깨지지 않아야 한다.

- [ ] **Step 7: 커밋**

```bash
git add backend/src/main/resources/application.yml backend/src/test/resources/application.yml backend/src/main/java/com/chaenggyeodeurim/kakao/ backend/src/test/java/com/chaenggyeodeurim/kakao/
git commit -m "feat: add Kakao OAuth client for token exchange, refresh, and profile lookup"
```

---

## Task 2: 자녀 카카오 로그인 API

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/auth/KakaoLoginRequest.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/auth/AuthService.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/auth/AuthController.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/auth/AuthServiceTest.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/auth/AuthControllerTest.java`

**Interfaces:**
- Consumes: `KakaoOAuthClient.exchangeToken/getProfile` (Task 1),
  `UserService.registerOrGetUser` (기존), `UserResponse.from` (기존)
- Produces: `AuthService.loginWithKakao(String code, String redirectUri): User`,
  `POST /api/auth/kakao/login` (body: `KakaoLoginRequest{code, redirectUri}`) →
  `UserResponse{id,kakaoId,name,email}`

- [ ] **Step 1: 서비스 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/auth/AuthServiceTest.java`:
```java
package com.chaenggyeodeurim.auth;

import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoProfileResponse;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private KakaoOAuthClient kakaoOAuthClient;

    @Mock
    private UserService userService;

    @InjectMocks
    private AuthService authService;

    @Test
    void loginWithKakao_exchangesCodeThenRegistersUserFromProfile() {
        KakaoTokenResponse token = new KakaoTokenResponse("acc-1", "ref-1", 21599);
        KakaoProfileResponse profile = new KakaoProfileResponse("kakao-999", "김보호", "guardian@example.com");
        User user = new User("kakao-999", "김보호", "guardian@example.com");
        when(kakaoOAuthClient.exchangeToken("auth-code", "http://localhost:3000/cb")).thenReturn(token);
        when(kakaoOAuthClient.getProfile("acc-1")).thenReturn(profile);
        when(userService.registerOrGetUser("kakao-999", "김보호", "guardian@example.com")).thenReturn(user);

        User result = authService.loginWithKakao("auth-code", "http://localhost:3000/cb");

        assertThat(result).isSameAs(user);
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.auth.AuthServiceTest"`
Expected: FAIL (컴파일 실패 — `AuthService`가 없음)

- [ ] **Step 3: 서비스 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/auth/AuthService.java`:
```java
package com.chaenggyeodeurim.auth;

import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoProfileResponse;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserService;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final KakaoOAuthClient kakaoOAuthClient;
    private final UserService userService;

    public AuthService(KakaoOAuthClient kakaoOAuthClient, UserService userService) {
        this.kakaoOAuthClient = kakaoOAuthClient;
        this.userService = userService;
    }

    public User loginWithKakao(String code, String redirectUri) {
        KakaoTokenResponse token = kakaoOAuthClient.exchangeToken(code, redirectUri);
        KakaoProfileResponse profile = kakaoOAuthClient.getProfile(token.accessToken());
        return userService.registerOrGetUser(profile.kakaoId(), profile.nickname(), profile.email());
    }
}
```

- [ ] **Step 4: 서비스 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.auth.AuthServiceTest"`
Expected: PASS

- [ ] **Step 5: 컨트롤러 실패하는 테스트 작성**

`backend/src/main/java/com/chaenggyeodeurim/auth/KakaoLoginRequest.java`:
```java
package com.chaenggyeodeurim.auth;

import jakarta.validation.constraints.NotBlank;

public record KakaoLoginRequest(
        @NotBlank String code,
        @NotBlank String redirectUri
) {
}
```

`backend/src/test/java/com/chaenggyeodeurim/auth/AuthControllerTest.java`:
```java
package com.chaenggyeodeurim.auth;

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
                .andExpect(jsonPath("$.name").value("박보호"));
    }
}
```

- [ ] **Step 6: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.auth.AuthControllerTest"`
Expected: FAIL (컴파일 실패 — `AuthController`가 없음)

- [ ] **Step 7: 컨트롤러 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/auth/AuthController.java`:
```java
package com.chaenggyeodeurim.auth;

import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/kakao/login")
    public UserResponse login(@Valid @RequestBody KakaoLoginRequest request) {
        User user = authService.loginWithKakao(request.code(), request.redirectUri());
        return UserResponse.from(user);
    }
}
```

- [ ] **Step 8: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.auth.AuthControllerTest"`
Expected: PASS

- [ ] **Step 9: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/auth/ backend/src/test/java/com/chaenggyeodeurim/auth/
git commit -m "feat: add Kakao login API for children (자녀)"
```

---

## Task 3: 부모님 카카오 계정 연동 (메시지 수신용 토큰 저장)

**Files:**
- Modify: `backend/src/main/java/com/chaenggyeodeurim/parent/Parent.java`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/parent/ParentService.java`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/parent/ParentController.java`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/parent/ParentResponse.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/parent/KakaoLinkRequest.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/parent/ParentServiceTest.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/parent/ParentControllerTest.java`

**Interfaces:**
- Consumes: `KakaoOAuthClient.exchangeToken` (Task 1)
- Produces: `Parent.updateKakaoTokens(String accessToken, String refreshToken, LocalDateTime expiresAt): void`,
  `Parent.getKakaoAccessToken()/getKakaoRefreshToken()/getKakaoTokenExpiresAt()/isKakaoLinked(): boolean`,
  `ParentService.linkKakaoAccount(Long parentId, String code, String redirectUri): Parent`,
  `POST /api/parents/{parentId}/kakao-link` (body: `KakaoLinkRequest{code, redirectUri}`) →
  `ParentResponse{id,name,kakaoTestUserId,phone,kakaoLinked}`

- [ ] **Step 1: 서비스 실패하는 테스트 작성 (기존 테스트 파일에 추가)**

`backend/src/test/java/com/chaenggyeodeurim/parent/ParentServiceTest.java` (전체
내용 — `kakaoOAuthClient` mock과 `linkKakaoAccount` 테스트 추가):
```java
package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.medication.MedicationLogRepository;
import com.chaenggyeodeurim.medication.MedicationScheduleRepository;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParentServiceTest {

    @Mock
    private ParentRepository parentRepository;

    @Mock
    private UserService userService;

    @Mock
    private MedicationScheduleRepository scheduleRepository;

    @Mock
    private MedicationLogRepository logRepository;

    @Mock
    private KakaoOAuthClient kakaoOAuthClient;

    @InjectMocks
    private ParentService parentService;

    @Test
    void registerParent_savesParentLinkedToUser() {
        User user = new User("kakao-1", "자녀A", "a@example.com");
        when(userService.getUser(1L)).thenReturn(user);
        when(parentRepository.save(any(Parent.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Parent result = parentService.registerParent(1L, "엄마", "kakao-test-1", "010-1111-2222");

        assertThat(result.getName()).isEqualTo("엄마");
        assertThat(result.getUser()).isSameAs(user);
    }

    @Test
    void listParents_delegatesToRepository() {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-1111-2222");
        when(parentRepository.findByUserId(1L)).thenReturn(List.of(parent));

        List<Parent> result = parentService.listParents(1L);

        assertThat(result).containsExactly(parent);
    }

    @Test
    void deleteParent_delegatesToRepository() {
        when(scheduleRepository.findByParentId(5L)).thenReturn(List.of());

        parentService.deleteParent(5L);

        verify(scheduleRepository).deleteByParentId(5L);
        verify(parentRepository).deleteById(5L);
    }

    @Test
    void linkKakaoAccount_exchangesCodeAndStoresTokensOnParent() {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        when(parentRepository.findById(1L)).thenReturn(Optional.of(parent));
        when(kakaoOAuthClient.exchangeToken("auth-code", "http://localhost:3000/cb"))
                .thenReturn(new KakaoTokenResponse("acc-1", "ref-1", 21599));
        when(parentRepository.save(any(Parent.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Parent result = parentService.linkKakaoAccount(1L, "auth-code", "http://localhost:3000/cb");

        assertThat(result.getKakaoAccessToken()).isEqualTo("acc-1");
        assertThat(result.getKakaoRefreshToken()).isEqualTo("ref-1");
        assertThat(result.isKakaoLinked()).isTrue();
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.parent.ParentServiceTest"`
Expected: FAIL (컴파일 실패 — `Parent`에 카카오 토큰 관련 메서드/필드 없음,
`ParentService` 생성자 인자 수 불일치)

- [ ] **Step 3: Parent 엔티티 확장**

`backend/src/main/java/com/chaenggyeodeurim/parent/Parent.java` (전체 내용):
```java
package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "parents")
public class Parent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private String name;

    private String kakaoTestUserId;

    private String phone;

    private String kakaoAccessToken;

    private String kakaoRefreshToken;

    private LocalDateTime kakaoTokenExpiresAt;

    protected Parent() {
    }

    public Parent(User user, String name, String kakaoTestUserId, String phone) {
        this.user = user;
        this.name = name;
        this.kakaoTestUserId = kakaoTestUserId;
        this.phone = phone;
    }

    public void updateKakaoTokens(String accessToken, String refreshToken, LocalDateTime expiresAt) {
        this.kakaoAccessToken = accessToken;
        this.kakaoRefreshToken = refreshToken;
        this.kakaoTokenExpiresAt = expiresAt;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getName() {
        return name;
    }

    public String getKakaoTestUserId() {
        return kakaoTestUserId;
    }

    public String getPhone() {
        return phone;
    }

    public String getKakaoAccessToken() {
        return kakaoAccessToken;
    }

    public String getKakaoRefreshToken() {
        return kakaoRefreshToken;
    }

    public LocalDateTime getKakaoTokenExpiresAt() {
        return kakaoTokenExpiresAt;
    }

    public boolean isKakaoLinked() {
        return kakaoAccessToken != null;
    }
}
```

- [ ] **Step 4: ParentService에 linkKakaoAccount 추가**

`backend/src/main/java/com/chaenggyeodeurim/parent/ParentService.java` (전체 내용):
```java
package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.medication.MedicationLogRepository;
import com.chaenggyeodeurim.medication.MedicationSchedule;
import com.chaenggyeodeurim.medication.MedicationScheduleRepository;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;

@Service
public class ParentService {

    private final ParentRepository parentRepository;
    private final UserService userService;
    private final MedicationScheduleRepository scheduleRepository;
    private final MedicationLogRepository logRepository;
    private final KakaoOAuthClient kakaoOAuthClient;

    public ParentService(ParentRepository parentRepository, UserService userService,
                          MedicationScheduleRepository scheduleRepository, MedicationLogRepository logRepository,
                          KakaoOAuthClient kakaoOAuthClient) {
        this.parentRepository = parentRepository;
        this.userService = userService;
        this.scheduleRepository = scheduleRepository;
        this.logRepository = logRepository;
        this.kakaoOAuthClient = kakaoOAuthClient;
    }

    public Parent registerParent(Long userId, String name, String kakaoTestUserId, String phone) {
        User user = userService.getUser(userId);
        return parentRepository.save(new Parent(user, name, kakaoTestUserId, phone));
    }

    public List<Parent> listParents(Long userId) {
        return parentRepository.findByUserId(userId);
    }

    @Transactional
    public void deleteParent(Long parentId) {
        for (MedicationSchedule schedule : scheduleRepository.findByParentId(parentId)) {
            logRepository.deleteByScheduleId(schedule.getId());
        }
        scheduleRepository.deleteByParentId(parentId);
        parentRepository.deleteById(parentId);
    }

    public Parent linkKakaoAccount(Long parentId, String code, String redirectUri) {
        Parent parent = parentRepository.findById(parentId)
                .orElseThrow(() -> new NoSuchElementException("Parent not found: " + parentId));
        KakaoTokenResponse token = kakaoOAuthClient.exchangeToken(code, redirectUri);
        LocalDateTime expiresAt = LocalDateTime.now().plusSeconds(token.expiresInSeconds());
        parent.updateKakaoTokens(token.accessToken(), token.refreshToken(), expiresAt);
        return parentRepository.save(parent);
    }
}
```

- [ ] **Step 5: 서비스 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.parent.ParentServiceTest"`
Expected: PASS

- [ ] **Step 6: 컨트롤러 실패하는 테스트 작성 (기존 테스트 파일에 추가)**

`backend/src/main/java/com/chaenggyeodeurim/parent/KakaoLinkRequest.java`:
```java
package com.chaenggyeodeurim.parent;

import jakarta.validation.constraints.NotBlank;

public record KakaoLinkRequest(
        @NotBlank String code,
        @NotBlank String redirectUri
) {
}
```

`backend/src/main/java/com/chaenggyeodeurim/parent/ParentResponse.java` (전체 내용):
```java
package com.chaenggyeodeurim.parent;

public record ParentResponse(Long id, String name, String kakaoTestUserId, String phone, boolean kakaoLinked) {

    public static ParentResponse from(Parent parent) {
        return new ParentResponse(parent.getId(), parent.getName(), parent.getKakaoTestUserId(), parent.getPhone(),
                parent.isKakaoLinked());
    }
}
```

`backend/src/test/java/com/chaenggyeodeurim/parent/ParentControllerTest.java` (전체
내용 — `@MockBean KakaoOAuthClient`와 `linkKakaoAccount_exchangesCodeAndStoresTokens`
테스트 추가):
```java
package com.chaenggyeodeurim.parent;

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

    @MockBean
    private KakaoOAuthClient kakaoOAuthClient;

    @Test
    void registerListAndDeleteParent() throws Exception {
        User user = userRepository.save(new User("kakao-parent-test", "자녀A", "a@example.com"));
        ParentRegisterRequest request = new ParentRegisterRequest("엄마", "kakao-test-1", "010-1111-2222");

        String body = mockMvc.perform(post("/api/users/" + user.getId() + "/parents")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("엄마"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        ParentResponse created = objectMapper.readValue(body, ParentResponse.class);

        mockMvc.perform(get("/api/users/" + user.getId() + "/parents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(created.id()));

        mockMvc.perform(delete("/api/parents/" + created.id()))
                .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/users/" + user.getId() + "/parents"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void deleteParent_withScheduleAndLogsCascadesInsteadOfThrowing() throws Exception {
        User user = userRepository.save(new User("kakao-parent-cascade-test", "자녀A", "a@example.com"));
        ParentRegisterRequest request = new ParentRegisterRequest("엄마", "kakao-test-cascade", "010-0000-0000");

        String body = mockMvc.perform(post("/api/users/" + user.getId() + "/parents")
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

        mockMvc.perform(delete("/api/parents/" + created.id()))
                .andExpect(status().isNoContent());
    }

    @Test
    void linkKakaoAccount_exchangesCodeAndStoresTokens() throws Exception {
        User user = userRepository.save(new User("kakao-link-test", "자녀A", "a@example.com"));
        ParentRegisterRequest request = new ParentRegisterRequest("엄마", "kakao-test-link", "010-0000-0000");
        String body = mockMvc.perform(post("/api/users/" + user.getId() + "/parents")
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
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(linkRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.kakaoLinked").value(true));
    }
}
```

- [ ] **Step 7: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.parent.ParentControllerTest"`
Expected: FAIL (컴파일 실패 — `KakaoLinkRequest`, `/kakao-link` 엔드포인트 없음)

- [ ] **Step 8: 컨트롤러 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/parent/ParentController.java` (전체 내용):
```java
package com.chaenggyeodeurim.parent;

import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class ParentController {

    private final ParentService parentService;

    public ParentController(ParentService parentService) {
        this.parentService = parentService;
    }

    @PostMapping("/api/users/{userId}/parents")
    public ParentResponse register(@PathVariable Long userId, @Valid @RequestBody ParentRegisterRequest request) {
        Parent parent = parentService.registerParent(userId, request.name(), request.kakaoTestUserId(), request.phone());
        return ParentResponse.from(parent);
    }

    @GetMapping("/api/users/{userId}/parents")
    public List<ParentResponse> list(@PathVariable Long userId) {
        return parentService.listParents(userId).stream().map(ParentResponse::from).toList();
    }

    @DeleteMapping("/api/parents/{parentId}")
    public ResponseEntity<Void> delete(@PathVariable Long parentId) {
        parentService.deleteParent(parentId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/api/parents/{parentId}/kakao-link")
    public ParentResponse linkKakao(@PathVariable Long parentId, @Valid @RequestBody KakaoLinkRequest request) {
        Parent parent = parentService.linkKakaoAccount(parentId, request.code(), request.redirectUri());
        return ParentResponse.from(parent);
    }
}
```

- [ ] **Step 9: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.parent.ParentControllerTest"`
Expected: PASS

- [ ] **Step 10: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/parent/ backend/src/test/java/com/chaenggyeodeurim/parent/
git commit -m "feat: link parent Kakao account to store message-sending tokens"
```

---

## Task 4: 카카오톡 "나에게 보내기" 메시지 클라이언트

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/kakao/KakaoMessageClient.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/kakao/KakaoMessageClientTest.java`

**Interfaces:**
- Consumes: `KakaoProperties.getMessage().getSendUri()` (Task 1)
- Produces: `KakaoMessageClient.sendReminder(String accessToken, String medName, String confirmUrl): void`
  (실패 시 `KakaoApiException` 발생)

- [ ] **Step 1: 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/kakao/KakaoMessageClientTest.java`:
```java
package com.chaenggyeodeurim.kakao;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KakaoMessageClientTest {

    private KakaoProperties properties() {
        KakaoProperties properties = new KakaoProperties();
        properties.getMessage().setSendUri("http://kakao-test.invalid/v2/api/talk/memo/default/send");
        return properties;
    }

    @Test
    void sendReminder_postsWithBearerTokenAndTemplateObject() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoMessageClient client = new KakaoMessageClient(restTemplate, properties());

        server.expect(requestTo("http://kakao-test.invalid/v2/api/talk/memo/default/send"))
                .andExpect(method(POST))
                .andExpect(header("Authorization", "Bearer acc-1"))
                .andRespond(withSuccess("{\"result_code\":0}", MediaType.APPLICATION_JSON));

        client.sendReminder("acc-1", "혈압약", "http://localhost:8080/api/logs/1/confirm?token=abc");

        server.verify();
    }

    @Test
    void sendReminder_wrapsHttpErrorAsKakaoApiException() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoMessageClient client = new KakaoMessageClient(restTemplate, properties());

        server.expect(requestTo("http://kakao-test.invalid/v2/api/talk/memo/default/send"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.sendReminder("acc-1", "혈압약", "http://localhost:8080/api/logs/1/confirm?token=abc"))
                .isInstanceOf(KakaoApiException.class);
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.kakao.KakaoMessageClientTest"`
Expected: FAIL (컴파일 실패 — `KakaoMessageClient`가 없음)

- [ ] **Step 3: 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/kakao/KakaoMessageClient.java`:
```java
package com.chaenggyeodeurim.kakao;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@Component
public class KakaoMessageClient {

    private final RestTemplate restTemplate;
    private final KakaoProperties properties;

    public KakaoMessageClient(RestTemplate restTemplate, KakaoProperties properties) {
        this.restTemplate = restTemplate;
        this.properties = properties;
    }

    public void sendReminder(String accessToken, String medName, String confirmUrl) {
        String templateObject = "{"
                + "\"object_type\":\"text\","
                + "\"text\":\"" + medName + " 복용하셨나요? 아래 버튼을 눌러 확인해주세요.\","
                + "\"link\":{\"web_url\":\"" + confirmUrl + "\",\"mobile_web_url\":\"" + confirmUrl + "\"},"
                + "\"button_title\":\"복용 완료\""
                + "}";

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("template_object", templateObject);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.setBearerAuth(accessToken);
        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);

        try {
            restTemplate.postForEntity(properties.getMessage().getSendUri(), request, String.class);
        } catch (RestClientException e) {
            throw new KakaoApiException("카카오톡 메시지 발송 실패: " + e.getMessage(), e);
        }
    }
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.kakao.KakaoMessageClientTest"`
Expected: PASS

- [ ] **Step 5: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/kakao/KakaoMessageClient.java backend/src/test/java/com/chaenggyeodeurim/kakao/KakaoMessageClientTest.java
git commit -m "feat: add Kakao 'send to me' message client for medication reminders"
```

---

## Task 5: MedicationLog 확장 — confirmToken 생성 + 알림 발송 상태 추적

**Files:**
- Modify: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLog.java`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogRepository.java`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogService.java`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/medication/LogResponse.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogTest.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogRepositoryTest.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogServiceTest.java`

**Interfaces:**
- Consumes: 없음 (기존 `MedicationLog`/`MedicationLogService` 확장)
- Produces: `MedicationLog.getConfirmToken(): String` (생성자에서 UUID로 자동 생성),
  `MedicationLog.markNotificationSent(LocalDateTime notifiedAt): void`,
  `MedicationLog.markNotificationFailed(LocalDateTime notifiedAt, String reason): void`,
  `MedicationLog.getNotifiedAt()/getSendFailureReason(): String`,
  `MedicationLogRepository.findByStatusAndNotifiedAtIsNull(MedicationLogStatus status): List<MedicationLog>`,
  `MedicationLogService.findPendingUnnotified(): List<MedicationLog>`,
  `LogResponse{id,scheduledAt,respondedAt,status,sendFailureReason}`

- [ ] **Step 1: 실패하는 테스트 작성 (엔티티)**

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogTest.java` (전체
내용 — 기존 5개 테스트 유지 + confirmToken/알림상태 테스트 추가):
```java
package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.user.User;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class MedicationLogTest {

    private MedicationSchedule createSchedule() {
        User user = new User("kakao-1", "자녀A", "a@example.com");
        Parent parent = new Parent(user, "엄마", "kakao-test-1", "010-0000-0000");
        return new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
    }

    @Test
    void markCompleted_fromPending_setsCompletedAndRespondedAt() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        LocalDateTime respondedAt = LocalDateTime.of(2026, 8, 24, 8, 15);

        log.markCompleted(respondedAt);

        assertThat(log.getStatus()).isEqualTo(MedicationLogStatus.COMPLETED);
        assertThat(log.getRespondedAt()).isEqualTo(respondedAt);
    }

    @Test
    void markCompleted_isIdempotent_secondCallDoesNotChangeRespondedAt() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        LocalDateTime respondedAt1 = LocalDateTime.of(2026, 8, 24, 8, 15);
        LocalDateTime respondedAt2 = LocalDateTime.of(2026, 8, 24, 8, 30);

        log.markCompleted(respondedAt1);
        log.markCompleted(respondedAt2);

        assertThat(log.getStatus()).isEqualTo(MedicationLogStatus.COMPLETED);
        assertThat(log.getRespondedAt()).isEqualTo(respondedAt1);
    }

    @Test
    void markCompleted_fromMissed_stillTransitionsToCompleted() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        LocalDateTime respondedAt = LocalDateTime.of(2026, 8, 24, 9, 30);

        log.markMissed();
        log.markCompleted(respondedAt);

        assertThat(log.getStatus()).isEqualTo(MedicationLogStatus.COMPLETED);
        assertThat(log.getRespondedAt()).isEqualTo(respondedAt);
    }

    @Test
    void markMissed_fromPending_setsMissed() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));

        log.markMissed();

        assertThat(log.getStatus()).isEqualTo(MedicationLogStatus.MISSED);
    }

    @Test
    void markMissed_doesNotDowngradeCompleted() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        LocalDateTime respondedAt = LocalDateTime.of(2026, 8, 24, 8, 15);

        log.markCompleted(respondedAt);
        log.markMissed();

        assertThat(log.getStatus()).isEqualTo(MedicationLogStatus.COMPLETED);
        assertThat(log.getRespondedAt()).isEqualTo(respondedAt);
    }

    @Test
    void constructor_generatesNonBlankUniqueConfirmToken() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log1 = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        MedicationLog log2 = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 25, 8, 0));

        assertThat(log1.getConfirmToken()).isNotBlank();
        assertThat(log1.getConfirmToken()).isNotEqualTo(log2.getConfirmToken());
    }

    @Test
    void markNotificationSent_setsNotifiedAtAndClearsFailureReason() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        LocalDateTime notifiedAt = LocalDateTime.of(2026, 8, 24, 8, 1);

        log.markNotificationFailed(notifiedAt.minusMinutes(1), "이전 실패");
        log.markNotificationSent(notifiedAt);

        assertThat(log.getNotifiedAt()).isEqualTo(notifiedAt);
        assertThat(log.getSendFailureReason()).isNull();
    }

    @Test
    void markNotificationFailed_setsNotifiedAtAndFailureReason() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        LocalDateTime notifiedAt = LocalDateTime.of(2026, 8, 24, 8, 1);

        log.markNotificationFailed(notifiedAt, "카카오 서버 오류");

        assertThat(log.getNotifiedAt()).isEqualTo(notifiedAt);
        assertThat(log.getSendFailureReason()).isEqualTo("카카오 서버 오류");
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogTest"`
Expected: FAIL (컴파일 실패 — `getConfirmToken`, `markNotificationSent`,
`markNotificationFailed`, `getNotifiedAt`, `getSendFailureReason`가 없음)

- [ ] **Step 3: MedicationLog 엔티티 확장**

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLog.java` (전체 내용):
```java
package com.chaenggyeodeurim.medication;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "medication_logs", uniqueConstraints = @UniqueConstraint(columnNames = {"schedule_id", "scheduled_at"}))
public class MedicationLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "schedule_id", nullable = false)
    private MedicationSchedule schedule;

    @Column(nullable = false)
    private LocalDateTime scheduledAt;

    private LocalDateTime respondedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private MedicationLogStatus status;

    @Column(nullable = false, unique = true)
    private String confirmToken;

    private LocalDateTime notifiedAt;

    private String sendFailureReason;

    protected MedicationLog() {
    }

    public MedicationLog(MedicationSchedule schedule, LocalDateTime scheduledAt) {
        this.schedule = schedule;
        this.scheduledAt = scheduledAt;
        this.status = MedicationLogStatus.PENDING;
        this.confirmToken = UUID.randomUUID().toString();
    }

    public void markCompleted(LocalDateTime respondedAt) {
        if (this.status == MedicationLogStatus.COMPLETED) {
            return;
        }
        this.status = MedicationLogStatus.COMPLETED;
        this.respondedAt = respondedAt;
    }

    public void markMissed() {
        if (this.status == MedicationLogStatus.PENDING) {
            this.status = MedicationLogStatus.MISSED;
        }
    }

    public void markNotificationSent(LocalDateTime notifiedAt) {
        this.notifiedAt = notifiedAt;
        this.sendFailureReason = null;
    }

    public void markNotificationFailed(LocalDateTime notifiedAt, String reason) {
        this.notifiedAt = notifiedAt;
        this.sendFailureReason = reason;
    }

    public Long getId() {
        return id;
    }

    public MedicationSchedule getSchedule() {
        return schedule;
    }

    public LocalDateTime getScheduledAt() {
        return scheduledAt;
    }

    public LocalDateTime getRespondedAt() {
        return respondedAt;
    }

    public MedicationLogStatus getStatus() {
        return status;
    }

    public String getConfirmToken() {
        return confirmToken;
    }

    public LocalDateTime getNotifiedAt() {
        return notifiedAt;
    }

    public String getSendFailureReason() {
        return sendFailureReason;
    }
}
```

- [ ] **Step 4: 엔티티 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogTest"`
Expected: PASS

- [ ] **Step 5: 레포지토리 실패하는 테스트 작성 (기존 테스트 파일에 추가)**

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogRepositoryTest.java`
(전체 내용 — `findByStatusAndNotifiedAtIsNull` 테스트 추가):
```java
package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class MedicationLogRepositoryTest {

    @Autowired
    private MedicationLogRepository logRepository;

    @Autowired
    private MedicationScheduleRepository scheduleRepository;

    @Autowired
    private ParentRepository parentRepository;

    @Autowired
    private UserRepository userRepository;

    private MedicationSchedule createSchedule() {
        User user = userRepository.save(new User("kakao-log-test", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-1", "010-0000-0000"));
        return scheduleRepository.save(new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
    }

    @Test
    void findByScheduleId_returnsLogsForThatSchedule() {
        MedicationSchedule schedule = createSchedule();
        logRepository.save(new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0)));

        List<MedicationLog> result = logRepository.findByScheduleId(schedule.getId());

        assertThat(result).hasSize(1);
    }

    @Test
    void findByScheduleIdAndScheduledAt_findsExactMatch() {
        MedicationSchedule schedule = createSchedule();
        LocalDateTime scheduledAt = LocalDateTime.of(2026, 8, 24, 8, 0);
        logRepository.save(new MedicationLog(schedule, scheduledAt));

        Optional<MedicationLog> found = logRepository.findByScheduleIdAndScheduledAt(schedule.getId(), scheduledAt);

        assertThat(found).isPresent();
    }

    @Test
    void findByStatusAndScheduledAtBefore_returnsOnlyOverduePending() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog overduePending = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        MedicationLog recentPending = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 23, 0));
        logRepository.save(overduePending);
        logRepository.save(recentPending);

        List<MedicationLog> result = logRepository.findByStatusAndScheduledAtBefore(
                MedicationLogStatus.PENDING, LocalDateTime.of(2026, 8, 24, 12, 0));

        assertThat(result).containsExactly(overduePending);
    }

    @Test
    void findByStatusAndNotifiedAtIsNull_returnsOnlyUnnotifiedPending() {
        MedicationSchedule schedule = createSchedule();
        MedicationLog unnotified = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        MedicationLog notified = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 9, 0));
        notified.markNotificationSent(LocalDateTime.of(2026, 8, 24, 9, 1));
        logRepository.save(unnotified);
        logRepository.save(notified);

        List<MedicationLog> result = logRepository.findByStatusAndNotifiedAtIsNull(MedicationLogStatus.PENDING);

        assertThat(result).containsExactly(unnotified);
    }
}
```

- [ ] **Step 6: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogRepositoryTest"`
Expected: FAIL (컴파일 실패 — `findByStatusAndNotifiedAtIsNull`이 없음)

- [ ] **Step 7: 레포지토리 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogRepository.java` (전체 내용):
```java
package com.chaenggyeodeurim.medication;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface MedicationLogRepository extends JpaRepository<MedicationLog, Long> {
    List<MedicationLog> findByScheduleId(Long scheduleId);

    List<MedicationLog> findByStatusAndScheduledAtBefore(MedicationLogStatus status, LocalDateTime cutoff);

    Optional<MedicationLog> findByScheduleIdAndScheduledAt(Long scheduleId, LocalDateTime scheduledAt);

    List<MedicationLog> findByStatusAndNotifiedAtIsNull(MedicationLogStatus status);

    void deleteByScheduleId(Long scheduleId);
}
```

- [ ] **Step 8: 레포지토리 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogRepositoryTest"`
Expected: PASS

- [ ] **Step 9: 서비스 실패하는 테스트 작성 (기존 테스트 파일에 추가)**

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogServiceTest.java`에
아래 테스트를 클래스 마지막(닫는 `}` 직전)에 추가:
```java
    @Test
    void findPendingUnnotified_delegatesToRepository() {
        MedicationLog log = new MedicationLog(schedule(), LocalDateTime.of(2026, 8, 24, 8, 0));
        when(logRepository.findByStatusAndNotifiedAtIsNull(MedicationLogStatus.PENDING)).thenReturn(List.of(log));

        List<MedicationLog> result = logService.findPendingUnnotified();

        assertThat(result).containsExactly(log);
    }
```

- [ ] **Step 10: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogServiceTest"`
Expected: FAIL (컴파일 실패 — `findPendingUnnotified`가 없음)

- [ ] **Step 11: 서비스에 메서드 추가**

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogService.java`
의 `markCompleted` 메서드와 `generatePendingLogsForDueSchedules` 메서드 사이에
아래 메서드를 추가:
```java
    public List<MedicationLog> findPendingUnnotified() {
        return logRepository.findByStatusAndNotifiedAtIsNull(MedicationLogStatus.PENDING);
    }
```

- [ ] **Step 12: 서비스 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogServiceTest"`
Expected: PASS

- [ ] **Step 13: LogResponse에 발송 실패 사유 노출**

`backend/src/main/java/com/chaenggyeodeurim/medication/LogResponse.java` (전체 내용):
```java
package com.chaenggyeodeurim.medication;

public record LogResponse(Long id, String scheduledAt, String respondedAt, String status, String sendFailureReason) {

    public static LogResponse from(MedicationLog log) {
        return new LogResponse(
                log.getId(),
                log.getScheduledAt().toString(),
                log.getRespondedAt() == null ? null : log.getRespondedAt().toString(),
                log.getStatus().name(),
                log.getSendFailureReason()
        );
    }
}
```

- [ ] **Step 14: 전체 medication 패키지 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.*"`
Expected: PASS (LogResponse 필드 추가는 기존 jsonPath 검증에 영향 없음)

- [ ] **Step 15: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLog.java backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogRepository.java backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogService.java backend/src/main/java/com/chaenggyeodeurim/medication/LogResponse.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogTest.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogRepositoryTest.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogServiceTest.java
git commit -m "feat: track per-log confirm token and Kakao notification status"
```

---

## Task 6: 복용 완료 콜백 보안 강화 (confirmToken 검증 + HTML 응답)

**Files:**
- Modify: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogService.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/InvalidConfirmTokenException.java`
- Modify: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogController.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogServiceTest.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogControllerTest.java`

**Interfaces:**
- Consumes: `MedicationLog.getConfirmToken()` (Task 5)
- Produces: `MedicationLogService.markCompleted(Long logId, String confirmToken): void`
  (토큰 불일치 시 `InvalidConfirmTokenException` 발생),
  `GET /api/logs/{logId}/confirm?token=...` → HTML 200 (성공) / 403 (토큰 불일치) / 404 (없는 로그)

- [ ] **Step 1: 서비스 실패하는 테스트 작성 (전체 파일 교체)**

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogServiceTest.java`
(전체 내용 — `markCompleted` 관련 테스트만 토큰 검증 방식으로 교체, 나머지는 동일):
```java
package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.user.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MedicationLogServiceTest {

    @Mock
    private MedicationLogRepository logRepository;

    @Mock
    private MedicationScheduleRepository scheduleRepository;

    @InjectMocks
    private MedicationLogService logService;

    private MedicationSchedule schedule() {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        return new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
    }

    @Test
    void listLogs_delegatesToRepository() {
        MedicationLog log = new MedicationLog(schedule(), LocalDateTime.of(2026, 8, 24, 8, 0));
        when(logRepository.findByScheduleId(1L)).thenReturn(List.of(log));

        List<MedicationLog> result = logService.listLogs(1L);

        assertThat(result).containsExactly(log);
    }

    @Test
    void markCompleted_withCorrectToken_setsStatusAndSaves() {
        MedicationLog log = new MedicationLog(schedule(), LocalDateTime.of(2026, 8, 24, 8, 0));
        when(logRepository.findById(1L)).thenReturn(Optional.of(log));

        logService.markCompleted(1L, log.getConfirmToken());

        ArgumentCaptor<MedicationLog> captor = ArgumentCaptor.forClass(MedicationLog.class);
        verify(logRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(MedicationLogStatus.COMPLETED);
    }

    @Test
    void markCompleted_withWrongToken_throwsAndDoesNotSave() {
        MedicationLog log = new MedicationLog(schedule(), LocalDateTime.of(2026, 8, 24, 8, 0));
        when(logRepository.findById(1L)).thenReturn(Optional.of(log));

        assertThatThrownBy(() -> logService.markCompleted(1L, "wrong-token"))
                .isInstanceOf(InvalidConfirmTokenException.class);

        verify(logRepository, never()).save(any(MedicationLog.class));
    }

    private MedicationSchedule scheduleDueAt(LocalDateTime now) {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        return new MedicationSchedule(parent, "혈압약", now.toLocalTime(), Set.of(now.getDayOfWeek()));
    }

    @Test
    void generatePendingLogsForDueSchedules_createsLogForDueScheduleWithNoExistingLog() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 8, 0);
        LocalDateTime scheduledAt = now.withSecond(0).withNano(0);
        MedicationSchedule dueSchedule = scheduleDueAt(now);
        when(scheduleRepository.findByActiveTrue()).thenReturn(List.of(dueSchedule));
        when(logRepository.findByScheduleIdAndScheduledAt(dueSchedule.getId(), scheduledAt)).thenReturn(Optional.empty());
        when(logRepository.save(any(MedicationLog.class))).thenAnswer(invocation -> invocation.getArgument(0));

        int created = logService.generatePendingLogsForDueSchedules(now);

        assertThat(created).isEqualTo(1);
        verify(logRepository).save(any(MedicationLog.class));
    }

    @Test
    void generatePendingLogsForDueSchedules_skipsScheduleNotDueToday() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 8, 0);
        DayOfWeek otherDay = now.getDayOfWeek().plus(1);
        Parent parent = new Parent(new User("kakao-2", "자녀B", "b@example.com"), "아빠", "kakao-test-2", "010-0000-0000");
        MedicationSchedule notDueSchedule = new MedicationSchedule(parent, "약", now.toLocalTime(), Set.of(otherDay));
        when(scheduleRepository.findByActiveTrue()).thenReturn(List.of(notDueSchedule));

        int created = logService.generatePendingLogsForDueSchedules(now);

        assertThat(created).isEqualTo(0);
        verify(logRepository, never()).save(any(MedicationLog.class));
    }

    @Test
    void generatePendingLogsForDueSchedules_skipsScheduleWithExistingLog() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 8, 0);
        LocalDateTime scheduledAt = now.withSecond(0).withNano(0);
        MedicationSchedule dueSchedule = scheduleDueAt(now);
        MedicationLog existing = new MedicationLog(dueSchedule, scheduledAt);
        when(scheduleRepository.findByActiveTrue()).thenReturn(List.of(dueSchedule));
        when(logRepository.findByScheduleIdAndScheduledAt(dueSchedule.getId(), scheduledAt)).thenReturn(Optional.of(existing));

        int created = logService.generatePendingLogsForDueSchedules(now);

        assertThat(created).isEqualTo(0);
        verify(logRepository, never()).save(any(MedicationLog.class));
    }

    @Test
    void generatePendingLogsForDueSchedules_catchesUpAfterMissedTick() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 8, 5);
        LocalDateTime scheduledAtToday = LocalDateTime.of(2026, 8, 24, 8, 0);
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        MedicationSchedule dueSchedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(now.getDayOfWeek()));
        when(scheduleRepository.findByActiveTrue()).thenReturn(List.of(dueSchedule));
        when(logRepository.findByScheduleIdAndScheduledAt(dueSchedule.getId(), scheduledAtToday)).thenReturn(Optional.empty());
        when(logRepository.save(any(MedicationLog.class))).thenAnswer(invocation -> invocation.getArgument(0));

        int created = logService.generatePendingLogsForDueSchedules(now);

        assertThat(created).isEqualTo(1);
        ArgumentCaptor<MedicationLog> captor = ArgumentCaptor.forClass(MedicationLog.class);
        verify(logRepository).save(captor.capture());
        assertThat(captor.getValue().getScheduledAt()).isEqualTo(scheduledAtToday);
    }

    @Test
    void generatePendingLogsForDueSchedules_doesNotCreateForFutureReminderTimeToday() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 7, 55);
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        MedicationSchedule dueSchedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(now.getDayOfWeek()));
        when(scheduleRepository.findByActiveTrue()).thenReturn(List.of(dueSchedule));

        int created = logService.generatePendingLogsForDueSchedules(now);

        assertThat(created).isEqualTo(0);
        verify(logRepository, never()).save(any(MedicationLog.class));
    }

    @Test
    void markMissedLogs_marksOverduePendingLogsAndReturnsCount() {
        LocalDateTime now = LocalDateTime.of(2026, 8, 24, 12, 0);
        Duration timeout = Duration.ofHours(1);
        MedicationLog overdue = new MedicationLog(schedule(), LocalDateTime.of(2026, 8, 24, 8, 0));
        when(logRepository.findByStatusAndScheduledAtBefore(MedicationLogStatus.PENDING, now.minus(timeout)))
                .thenReturn(List.of(overdue));

        int missedCount = logService.markMissedLogs(now, timeout);

        assertThat(missedCount).isEqualTo(1);
        assertThat(overdue.getStatus()).isEqualTo(MedicationLogStatus.MISSED);
        verify(logRepository).saveAll(List.of(overdue));
    }

    @Test
    void findPendingUnnotified_delegatesToRepository() {
        MedicationLog log = new MedicationLog(schedule(), LocalDateTime.of(2026, 8, 24, 8, 0));
        when(logRepository.findByStatusAndNotifiedAtIsNull(MedicationLogStatus.PENDING)).thenReturn(List.of(log));

        List<MedicationLog> result = logService.findPendingUnnotified();

        assertThat(result).containsExactly(log);
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogServiceTest"`
Expected: FAIL (컴파일 실패 — `markCompleted(Long, String)`, `InvalidConfirmTokenException`가 없음)

- [ ] **Step 3: 예외 클래스 및 서비스 메서드 수정**

`backend/src/main/java/com/chaenggyeodeurim/medication/InvalidConfirmTokenException.java`:
```java
package com.chaenggyeodeurim.medication;

public class InvalidConfirmTokenException extends RuntimeException {

    public InvalidConfirmTokenException(String message) {
        super(message);
    }
}
```

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogService.java`
(전체 내용):
```java
package com.chaenggyeodeurim.medication;

import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;

@Service
public class MedicationLogService {

    private final MedicationLogRepository logRepository;
    private final MedicationScheduleRepository scheduleRepository;

    public MedicationLogService(MedicationLogRepository logRepository, MedicationScheduleRepository scheduleRepository) {
        this.logRepository = logRepository;
        this.scheduleRepository = scheduleRepository;
    }

    public List<MedicationLog> listLogs(Long scheduleId) {
        return logRepository.findByScheduleId(scheduleId);
    }

    public void markCompleted(Long logId, String confirmToken) {
        MedicationLog log = logRepository.findById(logId)
                .orElseThrow(() -> new NoSuchElementException("Log not found: " + logId));
        if (!log.getConfirmToken().equals(confirmToken)) {
            throw new InvalidConfirmTokenException("Confirm token mismatch for log: " + logId);
        }
        log.markCompleted(LocalDateTime.now());
        logRepository.save(log);
    }

    public List<MedicationLog> findPendingUnnotified() {
        return logRepository.findByStatusAndNotifiedAtIsNull(MedicationLogStatus.PENDING);
    }

    public int generatePendingLogsForDueSchedules(LocalDateTime now) {
        int created = 0;
        for (MedicationSchedule schedule : scheduleRepository.findByActiveTrue()) {
            if (!schedule.getDaysOfWeek().contains(now.getDayOfWeek())) {
                continue;
            }
            LocalDateTime scheduledAtToday = LocalDateTime.of(now.toLocalDate(), schedule.getReminderTime());
            if (scheduledAtToday.isAfter(now)) {
                continue;
            }
            boolean alreadyExists = logRepository
                    .findByScheduleIdAndScheduledAt(schedule.getId(), scheduledAtToday)
                    .isPresent();
            if (!alreadyExists) {
                logRepository.save(new MedicationLog(schedule, scheduledAtToday));
                created++;
            }
        }
        return created;
    }

    public int markMissedLogs(LocalDateTime now, Duration timeout) {
        LocalDateTime cutoff = now.minus(timeout);
        List<MedicationLog> overdue = logRepository.findByStatusAndScheduledAtBefore(MedicationLogStatus.PENDING, cutoff);
        overdue.forEach(MedicationLog::markMissed);
        logRepository.saveAll(overdue);
        return overdue.size();
    }
}
```

- [ ] **Step 4: 서비스 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogServiceTest"`
Expected: PASS

- [ ] **Step 5: 컨트롤러 실패하는 테스트 작성 (전체 파일 교체)**

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogControllerTest.java`
(전체 내용):
```java
package com.chaenggyeodeurim.medication;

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

    @Test
    void listLogs_thenConfirmWithValidToken_updatesStatus() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-1", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        MedicationLog log = logRepository.save(new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0)));

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        mockMvc.perform(get("/api/logs/" + log.getId() + "/confirm").param("token", log.getConfirmToken()))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs"))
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

        mockMvc.perform(get("/api/logs/" + log.getId() + "/confirm").param("token", "wrong-token"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));
    }
}
```

- [ ] **Step 6: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogControllerTest"`
Expected: FAIL (컴파일/런타임 실패 — `/api/logs/{id}/confirm` GET 엔드포인트가 없음,
기존 `POST .../complete`만 존재)

- [ ] **Step 7: 컨트롤러 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogController.java`
(전체 내용):
```java
package com.chaenggyeodeurim.medication;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.NoSuchElementException;

@RestController
public class MedicationLogController {

    private final MedicationLogService logService;

    public MedicationLogController(MedicationLogService logService) {
        this.logService = logService;
    }

    @GetMapping("/api/schedules/{scheduleId}/logs")
    public List<LogResponse> list(@PathVariable Long scheduleId) {
        return logService.listLogs(scheduleId).stream().map(LogResponse::from).toList();
    }

    @GetMapping(value = "/api/logs/{logId}/confirm", produces = MediaType.TEXT_HTML_VALUE)
    public ResponseEntity<String> confirm(@PathVariable Long logId, @RequestParam String token) {
        logService.markCompleted(logId, token);
        return ResponseEntity.ok(htmlPage("복용 확인 완료", "복용 확인이 완료되었습니다. 감사합니다!"));
    }

    @ExceptionHandler(InvalidConfirmTokenException.class)
    public ResponseEntity<String> handleInvalidToken() {
        return ResponseEntity.status(HttpStatus.FORBIDDEN)
                .contentType(MediaType.TEXT_HTML)
                .body(htmlPage("확인 실패", "유효하지 않은 링크입니다."));
    }

    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<String> handleNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .contentType(MediaType.TEXT_HTML)
                .body(htmlPage("확인 실패", "존재하지 않는 알림입니다."));
    }

    private String htmlPage(String title, String message) {
        return "<!DOCTYPE html><html><head><meta charset=\"UTF-8\"><title>" + title
                + "</title></head><body><h1>" + title + "</h1><p>" + message + "</p></body></html>";
    }
}
```

- [ ] **Step 8: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogControllerTest"`
Expected: PASS

- [ ] **Step 9: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogService.java backend/src/main/java/com/chaenggyeodeurim/medication/InvalidConfirmTokenException.java backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogController.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogServiceTest.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogControllerTest.java
git commit -m "fix: require confirm token on medication completion callback"
```

---

## Task 7: ReminderMessageService — 토큰 갱신 + 재시도 + 발송 실패 기록

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/ReminderMessageService.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/medication/ReminderMessageServiceTest.java`

**Interfaces:**
- Consumes: `KakaoOAuthClient.refreshToken` (Task 1), `KakaoMessageClient.sendReminder` (Task 4),
  `MedicationLog.markNotificationSent/markNotificationFailed/getConfirmToken` (Task 5),
  `Parent.isKakaoLinked/getKakaoAccessToken/getKakaoRefreshToken/getKakaoTokenExpiresAt/updateKakaoTokens` (Task 3),
  `KakaoProperties.getConfirmBaseUrl()` (Task 1)
- Produces: `ReminderMessageService.sendReminder(MedicationLog log): void`

- [ ] **Step 1: 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/medication/ReminderMessageServiceTest.java`:
```java
package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.kakao.KakaoApiException;
import com.chaenggyeodeurim.kakao.KakaoMessageClient;
import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoProperties;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import com.chaenggyeodeurim.user.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReminderMessageServiceTest {

    @Mock
    private KakaoOAuthClient kakaoOAuthClient;

    @Mock
    private KakaoMessageClient kakaoMessageClient;

    @Mock
    private ParentRepository parentRepository;

    @Mock
    private MedicationLogRepository logRepository;

    private KakaoProperties properties() {
        KakaoProperties properties = new KakaoProperties();
        properties.setConfirmBaseUrl("http://localhost:8080");
        return properties;
    }

    private ReminderMessageService service() {
        return new ReminderMessageService(kakaoOAuthClient, kakaoMessageClient, properties(), parentRepository, logRepository);
    }

    private MedicationLog logWithLinkedParent(LocalDateTime tokenExpiresAt) {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        parent.updateKakaoTokens("acc-1", "ref-1", tokenExpiresAt);
        MedicationSchedule schedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        return new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
    }

    @Test
    void sendReminder_withoutKakaoLink_marksFailedWithoutCallingClient() {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        MedicationSchedule schedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));

        service().sendReminder(log);

        assertThat(log.getSendFailureReason()).isEqualTo("카카오 계정 미연동");
        assertThat(log.getNotifiedAt()).isNotNull();
        verify(kakaoMessageClient, never()).sendReminder(anyString(), anyString(), anyString());
        verify(logRepository).save(log);
    }

    @Test
    void sendReminder_withValidToken_sendsAndMarksNotified() {
        MedicationLog log = logWithLinkedParent(LocalDateTime.of(2026, 8, 24, 9, 0));

        service().sendReminder(log);

        verify(kakaoMessageClient).sendReminder("acc-1", "혈압약",
                "http://localhost:8080/api/logs/" + log.getId() + "/confirm?token=" + log.getConfirmToken());
        assertThat(log.getNotifiedAt()).isNotNull();
        assertThat(log.getSendFailureReason()).isNull();
        verify(logRepository).save(log);
    }

    @Test
    void sendReminder_withExpiredToken_refreshesBeforeSending() {
        MedicationLog log = logWithLinkedParent(LocalDateTime.of(2026, 8, 24, 7, 0));
        when(kakaoOAuthClient.refreshToken("ref-1")).thenReturn(new KakaoTokenResponse("acc-2", "ref-2", 3600));

        service().sendReminder(log);

        verify(kakaoMessageClient).sendReminder("acc-2", "혈압약",
                "http://localhost:8080/api/logs/" + log.getId() + "/confirm?token=" + log.getConfirmToken());
        verify(parentRepository).save(log.getSchedule().getParent());
        assertThat(log.getSchedule().getParent().getKakaoAccessToken()).isEqualTo("acc-2");
    }

    @Test
    void sendReminder_retriesOnceThenMarksFailed() {
        MedicationLog log = logWithLinkedParent(LocalDateTime.of(2026, 8, 24, 9, 0));
        doThrow(new KakaoApiException("일시적 오류"))
                .when(kakaoMessageClient).sendReminder(anyString(), anyString(), anyString());

        service().sendReminder(log);

        verify(kakaoMessageClient, times(2)).sendReminder(anyString(), anyString(), anyString());
        assertThat(log.getSendFailureReason()).isEqualTo("일시적 오류");
        assertThat(log.getNotifiedAt()).isNotNull();
        verify(logRepository).save(log);
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.ReminderMessageServiceTest"`
Expected: FAIL (컴파일 실패 — `ReminderMessageService`가 없음)

- [ ] **Step 3: 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/medication/ReminderMessageService.java`:
```java
package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.kakao.KakaoApiException;
import com.chaenggyeodeurim.kakao.KakaoMessageClient;
import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoProperties;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class ReminderMessageService {

    private final KakaoOAuthClient kakaoOAuthClient;
    private final KakaoMessageClient kakaoMessageClient;
    private final KakaoProperties kakaoProperties;
    private final ParentRepository parentRepository;
    private final MedicationLogRepository logRepository;

    public ReminderMessageService(KakaoOAuthClient kakaoOAuthClient, KakaoMessageClient kakaoMessageClient,
                                   KakaoProperties kakaoProperties, ParentRepository parentRepository,
                                   MedicationLogRepository logRepository) {
        this.kakaoOAuthClient = kakaoOAuthClient;
        this.kakaoMessageClient = kakaoMessageClient;
        this.kakaoProperties = kakaoProperties;
        this.parentRepository = parentRepository;
        this.logRepository = logRepository;
    }

    public void sendReminder(MedicationLog log) {
        LocalDateTime now = LocalDateTime.now();
        Parent parent = log.getSchedule().getParent();

        if (!parent.isKakaoLinked()) {
            log.markNotificationFailed(now, "카카오 계정 미연동");
            logRepository.save(log);
            return;
        }

        String accessToken = ensureValidAccessToken(parent, now);
        String confirmUrl = kakaoProperties.getConfirmBaseUrl() + "/api/logs/" + log.getId() + "/confirm?token=" + log.getConfirmToken();
        String medName = log.getSchedule().getMedName();

        try {
            kakaoMessageClient.sendReminder(accessToken, medName, confirmUrl);
            log.markNotificationSent(now);
        } catch (KakaoApiException firstFailure) {
            try {
                kakaoMessageClient.sendReminder(accessToken, medName, confirmUrl);
                log.markNotificationSent(now);
            } catch (KakaoApiException secondFailure) {
                log.markNotificationFailed(now, secondFailure.getMessage());
            }
        }

        logRepository.save(log);
    }

    private String ensureValidAccessToken(Parent parent, LocalDateTime now) {
        if (parent.getKakaoTokenExpiresAt() != null && now.isBefore(parent.getKakaoTokenExpiresAt())) {
            return parent.getKakaoAccessToken();
        }
        KakaoTokenResponse refreshed = kakaoOAuthClient.refreshToken(parent.getKakaoRefreshToken());
        LocalDateTime newExpiresAt = now.plusSeconds(refreshed.expiresInSeconds());
        parent.updateKakaoTokens(refreshed.accessToken(), refreshed.refreshToken(), newExpiresAt);
        parentRepository.save(parent);
        return refreshed.accessToken();
    }
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.ReminderMessageServiceTest"`
Expected: PASS

- [ ] **Step 5: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/medication/ReminderMessageService.java backend/src/test/java/com/chaenggyeodeurim/medication/ReminderMessageServiceTest.java
git commit -m "feat: send Kakao reminder messages with token refresh and one retry"
```

---

## Task 8: 스케줄러에 메시지 발송 연결

**Files:**
- Modify: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationReminderScheduler.java`
- Modify: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationReminderSchedulerTest.java`

**Interfaces:**
- Consumes: `MedicationLogService.findPendingUnnotified` (Task 5),
  `ReminderMessageService.sendReminder` (Task 7)
- Produces: `MedicationReminderScheduler.tick()` — 기존 동작(대기 로그 생성 +
  미응답 처리)에 더해, 알림 미발송 대기 로그마다 리마인더 메시지 발송을 트리거

- [ ] **Step 1: 실패하는 테스트 작성 (전체 파일 교체)**

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationReminderSchedulerTest.java`
(전체 내용):
```java
package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.user.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MedicationReminderSchedulerTest {

    @Mock
    private MedicationLogService logService;

    @Mock
    private ReminderMessageService reminderMessageService;

    @InjectMocks
    private MedicationReminderScheduler scheduler;

    @Test
    void tick_generatesPendingLogsAndMarksMissedWithOneHourTimeout() {
        when(logService.findPendingUnnotified()).thenReturn(List.of());

        scheduler.tick();

        verify(logService).generatePendingLogsForDueSchedules(any(LocalDateTime.class));
        verify(logService).markMissedLogs(any(LocalDateTime.class), eq(Duration.ofHours(1)));
    }

    @Test
    void tick_sendsReminderForEveryUnnotifiedPendingLog() {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        MedicationSchedule schedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0));
        when(logService.findPendingUnnotified()).thenReturn(List.of(log));

        scheduler.tick();

        verify(reminderMessageService).sendReminder(log);
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationReminderSchedulerTest"`
Expected: FAIL (컴파일 실패 — `MedicationReminderScheduler` 생성자가
`ReminderMessageService`를 받지 않음)

- [ ] **Step 3: 스케줄러 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationReminderScheduler.java`
(전체 내용):
```java
package com.chaenggyeodeurim.medication;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

@Component
public class MedicationReminderScheduler {

    private static final Duration MISSED_TIMEOUT = Duration.ofHours(1);

    private final MedicationLogService logService;
    private final ReminderMessageService reminderMessageService;

    public MedicationReminderScheduler(MedicationLogService logService, ReminderMessageService reminderMessageService) {
        this.logService = logService;
        this.reminderMessageService = reminderMessageService;
    }

    @Scheduled(cron = "0 * * * * *")
    public void tick() {
        LocalDateTime now = LocalDateTime.now();
        logService.generatePendingLogsForDueSchedules(now);
        logService.markMissedLogs(now, MISSED_TIMEOUT);
        logService.findPendingUnnotified().forEach(reminderMessageService::sendReminder);
    }
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationReminderSchedulerTest"`
Expected: PASS

- [ ] **Step 5: 전체 테스트 스위트로 최종 확인**

Run: `cd backend && ./gradlew clean test`
Expected: 모든 테스트(기존 + 이 계획에서 추가/수정된 전체) PASS.

- [ ] **Step 6: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/medication/MedicationReminderScheduler.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationReminderSchedulerTest.java
git commit -m "feat: wire scheduler to send Kakao reminders for unnotified pending logs"
```

---

## 참고: 이 계획 이후 남는 과제 (범위 밖, 문서화만)

- 프론트엔드에서 카카오 로그인 리다이렉트 플로우(자녀), 부모님 카카오 연동
  버튼/리다이렉트 플로우, 발송 실패/미응답 뱃지 UI 구현 — 별도 프론트엔드
  계획에서 다룬다.
- 실제 카카오 개발자 콘솔에 앱 등록, REST API 키 발급, 리다이렉트 URI 등록,
  테스트 사용자(최대 100명) 등록은 수동 설정 과제이며 코드 구현 범위가 아니다.
- 카카오 비즈니스 채널 심사를 통한 알림톡 전환은 PRD Out-of-scope이며 이
  계획에서도 다루지 않는다.
