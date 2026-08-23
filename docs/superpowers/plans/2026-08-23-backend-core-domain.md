# 백엔드 핵심 도메인 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 회원(자녀)-부모님-복약 스케줄-복용 이력 도메인 모델과 REST API, 그리고
정해진 시각에 "대기" 로그를 생성하고 미응답 로그를 "미응답" 처리하는 스케줄러
로직을 구현한다. 카카오 API 연동과 프론트엔드는 이 계획 범위 밖이며, 이후
별도 계획(카카오 연동, 프론트엔드)에서 이 API 위에 이어붙인다.

**Architecture:** Spring Boot 단일 모듈(backend/), 계층은 domain별 패키지
(user/parent/medication/health)로 분리하고 각 패키지 내부에서
Entity → Repository → Service → Controller 계층을 둔다. DB는 로컬 개발/테스트
모두 H2를 사용한다 (운영 DB 전환은 배포 단계 과제).

**Tech Stack:** Java 17, Spring Boot 3.2.x, Spring Data JPA, H2, JUnit5, Mockito,
MockMvc, Gradle(Groovy DSL)

**Spec:** `docs/superpowers/specs/2026-08-23-remote-eldercare-medication-design.md`,
`docs/PRD.md`

## Global Constraints

- Java 17 / Spring Boot 3.2.x / Gradle(Groovy DSL) 사용
- DB는 H2 사용 (파일 기반: 로컬 개발, 인메모리: 테스트). 운영 DB(MySQL/PostgreSQL)
  전환은 배포 단계 별도 과제이며 이 계획 범위 밖이다.
- 이 계획에서는 카카오 API를 호출하지 않는다. `MedicationLog` 완료 처리는
  `POST /api/logs/{logId}/complete` 평범한 REST 엔드포인트로 대체하며, 이후
  카카오 연동 계획에서 이 엔드포인트를 콜백 로직으로 교체/연결한다.
- 서비스 계층 테스트는 Mockito로 리포지토리를 mock한 단위 테스트로, 컨트롤러는
  `@SpringBootTest` + `MockMvc` 기반 통합 테스트로 작성한다 (설계 문서 5절 준수).
- PRD의 Out-of-scope 항목(알림톡 전환, 안전확인, 커뮤니케이션, 다자녀 협업,
  결제)은 구현하지 않는다.

---

## Task 1: 프로젝트 스캐폴딩 + 헬스체크 API

**Files:**
- Create: `backend/settings.gradle`
- Create: `backend/build.gradle`
- Create: `backend/src/main/resources/application.yml`
- Create: `backend/src/test/resources/application.yml`
- Create: `backend/src/main/java/com/chaenggyeodeurim/ChaenggyeodeurimApplication.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/health/HealthController.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/health/HealthControllerTest.java`

**Interfaces:**
- Produces: `GET /api/health` → `{"status":"ok"}` (다른 태스크 없음, 최초 태스크)

- [ ] **Step 1: 프로젝트 파일 생성**

`backend/settings.gradle`:
```groovy
rootProject.name = 'backend'
```

`backend/build.gradle`:
```groovy
plugins {
    id 'java'
    id 'org.springframework.boot' version '3.2.5'
    id 'io.spring.dependency-management' version '1.1.4'
}

group = 'com.chaenggyeodeurim'
version = '0.0.1-SNAPSHOT'

java {
    sourceCompatibility = '17'
}

repositories {
    mavenCentral()
}

dependencies {
    implementation 'org.springframework.boot:spring-boot-starter-web'
    implementation 'org.springframework.boot:spring-boot-starter-data-jpa'
    implementation 'org.springframework.boot:spring-boot-starter-validation'
    runtimeOnly 'com.h2database:h2'
    testImplementation 'org.springframework.boot:spring-boot-starter-test'
}

tasks.named('test') {
    useJUnitPlatform()
}
```

`backend/src/main/resources/application.yml`:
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
```

`backend/src/test/resources/application.yml`:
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
```

`backend/src/main/java/com/chaenggyeodeurim/ChaenggyeodeurimApplication.java`:
```java
package com.chaenggyeodeurim;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class ChaenggyeodeurimApplication {
    public static void main(String[] args) {
        SpringApplication.run(ChaenggyeodeurimApplication.class, args);
    }
}
```

- [ ] **Step 2: 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/health/HealthControllerTest.java`:
```java
package com.chaenggyeodeurim.health;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class HealthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void health_returnsOkStatus() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"status\":\"ok\"}"));
    }
}
```

- [ ] **Step 3: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.health.HealthControllerTest"`
Expected: FAIL (컴파일 실패 — `HealthController`가 없음)

- [ ] **Step 4: 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/health/HealthController.java`:
```java
package com.chaenggyeodeurim.health;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
public class HealthController {

    @GetMapping("/api/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }
}
```

- [ ] **Step 5: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.health.HealthControllerTest"`
Expected: PASS

- [ ] **Step 6: 커밋**

```bash
git add backend/
git commit -m "chore: scaffold Spring Boot backend with health check"
```

---

## Task 2: User 엔티티 & 레포지토리

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/user/User.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/user/UserRepository.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/user/UserRepositoryTest.java`

**Interfaces:**
- Produces: `User(String kakaoId, String name, String email)` 생성자,
  `getId()/getKakaoId()/getName()/getEmail()`,
  `UserRepository extends JpaRepository<User, Long>` with
  `Optional<User> findByKakaoId(String kakaoId)`

- [ ] **Step 1: 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/user/UserRepositoryTest.java`:
```java
package com.chaenggyeodeurim.user;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class UserRepositoryTest {

    @Autowired
    private UserRepository userRepository;

    @Test
    void findByKakaoId_returnsSavedUser() {
        userRepository.save(new User("kakao-123", "김보호", "guardian@example.com"));

        Optional<User> found = userRepository.findByKakaoId("kakao-123");

        assertThat(found).isPresent();
        assertThat(found.get().getName()).isEqualTo("김보호");
    }

    @Test
    void findByKakaoId_returnsEmptyWhenNotFound() {
        Optional<User> found = userRepository.findByKakaoId("no-such-id");

        assertThat(found).isEmpty();
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.user.UserRepositoryTest"`
Expected: FAIL (컴파일 실패 — `User`, `UserRepository`가 없음)

- [ ] **Step 3: 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/user/User.java`:
```java
package com.chaenggyeodeurim.user;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String kakaoId;

    @Column(nullable = false)
    private String name;

    private String email;

    protected User() {
    }

    public User(String kakaoId, String name, String email) {
        this.kakaoId = kakaoId;
        this.name = name;
        this.email = email;
    }

    public Long getId() {
        return id;
    }

    public String getKakaoId() {
        return kakaoId;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }
}
```

`backend/src/main/java/com/chaenggyeodeurim/user/UserRepository.java`:
```java
package com.chaenggyeodeurim.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByKakaoId(String kakaoId);
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.user.UserRepositoryTest"`
Expected: PASS

- [ ] **Step 5: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/user/ backend/src/test/java/com/chaenggyeodeurim/user/
git commit -m "feat: add User entity and repository"
```

---

## Task 3: User 등록 서비스 & API

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/user/UserService.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/user/UserController.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/user/UserRegisterRequest.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/user/UserResponse.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/user/UserServiceTest.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/user/UserControllerTest.java`

**Interfaces:**
- Consumes: `User` entity, `UserRepository` (Task 2)
- Produces: `UserService.registerOrGetUser(String kakaoId, String name, String email): User`,
  `UserService.getUser(Long userId): User` (throws `NoSuchElementException` if absent),
  `POST /api/users` (body: `UserRegisterRequest{kakaoId,name,email}`) → `UserResponse{id,kakaoId,name,email}`,
  `GET /api/users/{id}` → `UserResponse`

- [ ] **Step 1: 서비스 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/user/UserServiceTest.java`:
```java
package com.chaenggyeodeurim.user;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.NoSuchElementException;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private UserService userService;

    @Test
    void registerOrGetUser_returnsExistingUserWhenKakaoIdMatches() {
        User existing = new User("kakao-123", "김보호", "guardian@example.com");
        when(userRepository.findByKakaoId("kakao-123")).thenReturn(Optional.of(existing));

        User result = userService.registerOrGetUser("kakao-123", "김보호", "guardian@example.com");

        assertThat(result).isSameAs(existing);
    }

    @Test
    void registerOrGetUser_createsNewUserWhenNotFound() {
        when(userRepository.findByKakaoId("kakao-999")).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User result = userService.registerOrGetUser("kakao-999", "이보호", "new@example.com");

        assertThat(result.getKakaoId()).isEqualTo("kakao-999");
        verify(userRepository).save(any(User.class));
    }

    @Test
    void getUser_throwsWhenNotFound() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getUser(1L))
                .isInstanceOf(NoSuchElementException.class);
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.user.UserServiceTest"`
Expected: FAIL (컴파일 실패 — `UserService`가 없음)

- [ ] **Step 3: 서비스 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/user/UserService.java`:
```java
package com.chaenggyeodeurim.user;

import org.springframework.stereotype.Service;

import java.util.NoSuchElementException;

@Service
public class UserService {

    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public User registerOrGetUser(String kakaoId, String name, String email) {
        return userRepository.findByKakaoId(kakaoId)
                .orElseGet(() -> userRepository.save(new User(kakaoId, name, email)));
    }

    public User getUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NoSuchElementException("User not found: " + userId));
    }
}
```

- [ ] **Step 4: 서비스 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.user.UserServiceTest"`
Expected: PASS

- [ ] **Step 5: 컨트롤러 실패하는 테스트 작성**

`backend/src/main/java/com/chaenggyeodeurim/user/UserRegisterRequest.java`:
```java
package com.chaenggyeodeurim.user;

import jakarta.validation.constraints.NotBlank;

public record UserRegisterRequest(
        @NotBlank String kakaoId,
        @NotBlank String name,
        String email
) {
}
```

`backend/src/main/java/com/chaenggyeodeurim/user/UserResponse.java`:
```java
package com.chaenggyeodeurim.user;

public record UserResponse(Long id, String kakaoId, String name, String email) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getKakaoId(), user.getName(), user.getEmail());
    }
}
```

`backend/src/test/java/com/chaenggyeodeurim/user/UserControllerTest.java`:
```java
package com.chaenggyeodeurim.user;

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

        mockMvc.perform(get("/api/users/" + created.id()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("박보호"));
    }
}
```

- [ ] **Step 6: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.user.UserControllerTest"`
Expected: FAIL (컴파일 실패 — `UserController`가 없음)

- [ ] **Step 7: 컨트롤러 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/user/UserController.java`:
```java
package com.chaenggyeodeurim.user;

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
    public UserResponse get(@PathVariable Long id) {
        return UserResponse.from(userService.getUser(id));
    }
}
```

- [ ] **Step 8: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.user.UserControllerTest"`
Expected: PASS

- [ ] **Step 9: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/user/ backend/src/test/java/com/chaenggyeodeurim/user/
git commit -m "feat: add user registration API"
```

---

## Task 4: Parent 엔티티 & 레포지토리

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/parent/Parent.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/parent/ParentRepository.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/parent/ParentRepositoryTest.java`

**Interfaces:**
- Consumes: `User` entity (Task 2)
- Produces: `Parent(User user, String name, String kakaoTestUserId, String phone)` 생성자,
  `getId()/getUser()/getName()/getKakaoTestUserId()/getPhone()`,
  `ParentRepository extends JpaRepository<Parent, Long>` with
  `List<Parent> findByUserId(Long userId)`

- [ ] **Step 1: 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/parent/ParentRepositoryTest.java`:
```java
package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class ParentRepositoryTest {

    @Autowired
    private ParentRepository parentRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void findByUserId_returnsOnlyThatUsersParents() {
        User owner = userRepository.save(new User("kakao-1", "자녀A", "a@example.com"));
        User other = userRepository.save(new User("kakao-2", "자녀B", "b@example.com"));
        parentRepository.save(new Parent(owner, "엄마", "kakao-test-1", "010-1111-2222"));
        parentRepository.save(new Parent(other, "아빠", "kakao-test-2", "010-3333-4444"));

        List<Parent> result = parentRepository.findByUserId(owner.getId());

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getName()).isEqualTo("엄마");
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.parent.ParentRepositoryTest"`
Expected: FAIL (컴파일 실패 — `Parent`, `ParentRepository`가 없음)

- [ ] **Step 3: 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/parent/Parent.java`:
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

    protected Parent() {
    }

    public Parent(User user, String name, String kakaoTestUserId, String phone) {
        this.user = user;
        this.name = name;
        this.kakaoTestUserId = kakaoTestUserId;
        this.phone = phone;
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
}
```

`backend/src/main/java/com/chaenggyeodeurim/parent/ParentRepository.java`:
```java
package com.chaenggyeodeurim.parent;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ParentRepository extends JpaRepository<Parent, Long> {
    List<Parent> findByUserId(Long userId);
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.parent.ParentRepositoryTest"`
Expected: PASS

- [ ] **Step 5: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/parent/ backend/src/test/java/com/chaenggyeodeurim/parent/
git commit -m "feat: add Parent entity and repository"
```

---

## Task 5: Parent 등록/조회/삭제 서비스 & API

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/parent/ParentService.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/parent/ParentController.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/parent/ParentRegisterRequest.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/parent/ParentResponse.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/parent/ParentServiceTest.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/parent/ParentControllerTest.java`

**Interfaces:**
- Consumes: `Parent`, `ParentRepository` (Task 4), `User`, `UserService.getUser` (Task 3)
- Produces: `ParentService.registerParent(Long userId, String name, String kakaoTestUserId, String phone): Parent`,
  `ParentService.listParents(Long userId): List<Parent>`,
  `ParentService.deleteParent(Long parentId): void`,
  `POST /api/users/{userId}/parents` → `ParentResponse{id,name,kakaoTestUserId,phone}`,
  `GET /api/users/{userId}/parents` → `List<ParentResponse>`,
  `DELETE /api/parents/{parentId}` → 204

- [ ] **Step 1: 서비스 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/parent/ParentServiceTest.java`:
```java
package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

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
        parentService.deleteParent(5L);

        verify(parentRepository).deleteById(5L);
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.parent.ParentServiceTest"`
Expected: FAIL (컴파일 실패 — `ParentService`가 없음)

- [ ] **Step 3: 서비스 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/parent/ParentService.java`:
```java
package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ParentService {

    private final ParentRepository parentRepository;
    private final UserService userService;

    public ParentService(ParentRepository parentRepository, UserService userService) {
        this.parentRepository = parentRepository;
        this.userService = userService;
    }

    public Parent registerParent(Long userId, String name, String kakaoTestUserId, String phone) {
        User user = userService.getUser(userId);
        return parentRepository.save(new Parent(user, name, kakaoTestUserId, phone));
    }

    public List<Parent> listParents(Long userId) {
        return parentRepository.findByUserId(userId);
    }

    public void deleteParent(Long parentId) {
        parentRepository.deleteById(parentId);
    }
}
```

- [ ] **Step 4: 서비스 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.parent.ParentServiceTest"`
Expected: PASS

- [ ] **Step 5: 컨트롤러 실패하는 테스트 작성**

`backend/src/main/java/com/chaenggyeodeurim/parent/ParentRegisterRequest.java`:
```java
package com.chaenggyeodeurim.parent;

import jakarta.validation.constraints.NotBlank;

public record ParentRegisterRequest(
        @NotBlank String name,
        String kakaoTestUserId,
        String phone
) {
}
```

`backend/src/main/java/com/chaenggyeodeurim/parent/ParentResponse.java`:
```java
package com.chaenggyeodeurim.parent;

public record ParentResponse(Long id, String name, String kakaoTestUserId, String phone) {

    public static ParentResponse from(Parent parent) {
        return new ParentResponse(parent.getId(), parent.getName(), parent.getKakaoTestUserId(), parent.getPhone());
    }
}
```

`backend/src/test/java/com/chaenggyeodeurim/parent/ParentControllerTest.java`:
```java
package com.chaenggyeodeurim.parent;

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
}
```

- [ ] **Step 6: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.parent.ParentControllerTest"`
Expected: FAIL (컴파일 실패 — `ParentController`가 없음)

- [ ] **Step 7: 컨트롤러 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/parent/ParentController.java`:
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
}
```

- [ ] **Step 8: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.parent.ParentControllerTest"`
Expected: PASS

- [ ] **Step 9: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/parent/ backend/src/test/java/com/chaenggyeodeurim/parent/
git commit -m "feat: add parent registration API"
```

---

## Task 6: MedicationSchedule 엔티티 & 레포지토리

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationSchedule.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationScheduleRepository.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationScheduleRepositoryTest.java`

**Interfaces:**
- Consumes: `Parent` entity (Task 4)
- Produces: `MedicationSchedule(Parent parent, String medName, LocalTime reminderTime, Set<DayOfWeek> daysOfWeek)`
  생성자, `getId()/getParent()/getMedName()/getReminderTime()/getDaysOfWeek()/isActive()/setActive(boolean)`,
  `MedicationScheduleRepository extends JpaRepository<MedicationSchedule, Long>` with
  `List<MedicationSchedule> findByParentId(Long parentId)`,
  `List<MedicationSchedule> findByActiveTrue()`

- [ ] **Step 1: 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationScheduleRepositoryTest.java`:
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
import java.time.LocalTime;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class MedicationScheduleRepositoryTest {

    @Autowired
    private MedicationScheduleRepository scheduleRepository;

    @Autowired
    private ParentRepository parentRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void findByParentId_and_findByActiveTrue() {
        User user = userRepository.save(new User("kakao-1", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-1", "010-0000-0000"));

        MedicationSchedule active = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        MedicationSchedule inactive = new MedicationSchedule(parent, "영양제", LocalTime.of(9, 0), Set.of(DayOfWeek.TUESDAY));
        inactive.setActive(false);
        scheduleRepository.save(active);
        scheduleRepository.save(inactive);

        List<MedicationSchedule> byParent = scheduleRepository.findByParentId(parent.getId());
        List<MedicationSchedule> activeOnes = scheduleRepository.findByActiveTrue();

        assertThat(byParent).hasSize(2);
        assertThat(activeOnes).extracting(MedicationSchedule::getMedName).containsExactly("혈압약");
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationScheduleRepositoryTest"`
Expected: FAIL (컴파일 실패 — `MedicationSchedule`, `MedicationScheduleRepository`가 없음)

- [ ] **Step 3: 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationSchedule.java`:
```java
package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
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

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "medication_schedules")
public class MedicationSchedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "parent_id", nullable = false)
    private Parent parent;

    @Column(nullable = false)
    private String medName;

    @Column(nullable = false)
    private LocalTime reminderTime;

    @ElementCollection(targetClass = DayOfWeek.class)
    @CollectionTable(name = "medication_schedule_days", joinColumns = @JoinColumn(name = "schedule_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "day_of_week", nullable = false)
    private Set<DayOfWeek> daysOfWeek = new HashSet<>();

    @Column(nullable = false)
    private boolean active = true;

    protected MedicationSchedule() {
    }

    public MedicationSchedule(Parent parent, String medName, LocalTime reminderTime, Set<DayOfWeek> daysOfWeek) {
        this.parent = parent;
        this.medName = medName;
        this.reminderTime = reminderTime;
        this.daysOfWeek = new HashSet<>(daysOfWeek);
        this.active = true;
    }

    public Long getId() {
        return id;
    }

    public Parent getParent() {
        return parent;
    }

    public String getMedName() {
        return medName;
    }

    public LocalTime getReminderTime() {
        return reminderTime;
    }

    public Set<DayOfWeek> getDaysOfWeek() {
        return daysOfWeek;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }
}
```

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationScheduleRepository.java`:
```java
package com.chaenggyeodeurim.medication;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MedicationScheduleRepository extends JpaRepository<MedicationSchedule, Long> {
    List<MedicationSchedule> findByParentId(Long parentId);

    List<MedicationSchedule> findByActiveTrue();
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationScheduleRepositoryTest"`
Expected: PASS

- [ ] **Step 5: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/medication/MedicationSchedule.java backend/src/main/java/com/chaenggyeodeurim/medication/MedicationScheduleRepository.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationScheduleRepositoryTest.java
git commit -m "feat: add MedicationSchedule entity and repository"
```

---

## Task 7: MedicationSchedule 등록/조회/활성화토글/삭제 서비스 & API

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationScheduleService.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationScheduleController.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/ScheduleRegisterRequest.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/ScheduleResponse.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/ScheduleActiveRequest.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationScheduleServiceTest.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationScheduleControllerTest.java`

**Interfaces:**
- Consumes: `MedicationSchedule`, `MedicationScheduleRepository` (Task 6), `Parent`,
  `ParentRepository.findById` (Task 4)
- Produces: `MedicationScheduleService.createSchedule(Long parentId, String medName, LocalTime reminderTime, Set<DayOfWeek> daysOfWeek): MedicationSchedule`,
  `MedicationScheduleService.listSchedules(Long parentId): List<MedicationSchedule>`,
  `MedicationScheduleService.setActive(Long scheduleId, boolean active): void`,
  `MedicationScheduleService.deleteSchedule(Long scheduleId): void`,
  `POST /api/parents/{parentId}/schedules` (body: `ScheduleRegisterRequest{medName, reminderTime("HH:mm"), daysOfWeek(List<String>)}`) → `ScheduleResponse`,
  `GET /api/parents/{parentId}/schedules` → `List<ScheduleResponse>`,
  `PATCH /api/schedules/{id}/active` (body: `ScheduleActiveRequest{active}`) → 200,
  `DELETE /api/schedules/{id}` → 204

- [ ] **Step 1: 서비스 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationScheduleServiceTest.java`:
```java
package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import com.chaenggyeodeurim.user.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MedicationScheduleServiceTest {

    @Mock
    private MedicationScheduleRepository scheduleRepository;

    @Mock
    private ParentRepository parentRepository;

    @InjectMocks
    private MedicationScheduleService scheduleService;

    @Test
    void createSchedule_savesScheduleLinkedToParent() {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        when(parentRepository.findById(1L)).thenReturn(Optional.of(parent));
        when(scheduleRepository.save(any(MedicationSchedule.class))).thenAnswer(invocation -> invocation.getArgument(0));

        MedicationSchedule result = scheduleService.createSchedule(1L, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));

        assertThat(result.getMedName()).isEqualTo("혈압약");
        assertThat(result.getParent()).isSameAs(parent);
    }

    @Test
    void listSchedules_delegatesToRepository() {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        MedicationSchedule schedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        when(scheduleRepository.findByParentId(1L)).thenReturn(List.of(schedule));

        List<MedicationSchedule> result = scheduleService.listSchedules(1L);

        assertThat(result).containsExactly(schedule);
    }

    @Test
    void setActive_updatesAndSavesSchedule() {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        MedicationSchedule schedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        when(scheduleRepository.findById(1L)).thenReturn(Optional.of(schedule));

        scheduleService.setActive(1L, false);

        assertThat(schedule.isActive()).isFalse();
        verify(scheduleRepository).save(schedule);
    }

    @Test
    void deleteSchedule_delegatesToRepository() {
        scheduleService.deleteSchedule(9L);

        verify(scheduleRepository).deleteById(9L);
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationScheduleServiceTest"`
Expected: FAIL (컴파일 실패 — `MedicationScheduleService`가 없음)

- [ ] **Step 3: 서비스 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationScheduleService.java`:
```java
package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;

@Service
public class MedicationScheduleService {

    private final MedicationScheduleRepository scheduleRepository;
    private final ParentRepository parentRepository;

    public MedicationScheduleService(MedicationScheduleRepository scheduleRepository, ParentRepository parentRepository) {
        this.scheduleRepository = scheduleRepository;
        this.parentRepository = parentRepository;
    }

    public MedicationSchedule createSchedule(Long parentId, String medName, LocalTime reminderTime, Set<DayOfWeek> daysOfWeek) {
        Parent parent = parentRepository.findById(parentId)
                .orElseThrow(() -> new NoSuchElementException("Parent not found: " + parentId));
        return scheduleRepository.save(new MedicationSchedule(parent, medName, reminderTime, daysOfWeek));
    }

    public List<MedicationSchedule> listSchedules(Long parentId) {
        return scheduleRepository.findByParentId(parentId);
    }

    public void setActive(Long scheduleId, boolean active) {
        MedicationSchedule schedule = scheduleRepository.findById(scheduleId)
                .orElseThrow(() -> new NoSuchElementException("Schedule not found: " + scheduleId));
        schedule.setActive(active);
        scheduleRepository.save(schedule);
    }

    public void deleteSchedule(Long scheduleId) {
        scheduleRepository.deleteById(scheduleId);
    }
}
```

- [ ] **Step 4: 서비스 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationScheduleServiceTest"`
Expected: PASS

- [ ] **Step 5: 컨트롤러 실패하는 테스트 작성**

`backend/src/main/java/com/chaenggyeodeurim/medication/ScheduleRegisterRequest.java`:
```java
package com.chaenggyeodeurim.medication;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;

import java.util.List;

public record ScheduleRegisterRequest(
        @NotBlank String medName,
        @NotBlank String reminderTime,
        @NotEmpty List<String> daysOfWeek
) {
}
```

`backend/src/main/java/com/chaenggyeodeurim/medication/ScheduleActiveRequest.java`:
```java
package com.chaenggyeodeurim.medication;

public record ScheduleActiveRequest(boolean active) {
}
```

`backend/src/main/java/com/chaenggyeodeurim/medication/ScheduleResponse.java`:
```java
package com.chaenggyeodeurim.medication;

import java.time.DayOfWeek;
import java.time.format.DateTimeFormatter;
import java.util.List;

public record ScheduleResponse(Long id, String medName, String reminderTime, List<String> daysOfWeek, boolean active) {

    public static ScheduleResponse from(MedicationSchedule schedule) {
        List<String> days = schedule.getDaysOfWeek().stream().map(DayOfWeek::name).toList();
        return new ScheduleResponse(
                schedule.getId(),
                schedule.getMedName(),
                schedule.getReminderTime().format(DateTimeFormatter.ofPattern("HH:mm")),
                days,
                schedule.isActive()
        );
    }
}
```

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationScheduleControllerTest.java`:
```java
package com.chaenggyeodeurim.medication;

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

    @Test
    void createListToggleAndDeleteSchedule() throws Exception {
        User user = userRepository.save(new User("kakao-sched-test", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-1", "010-0000-0000"));

        ScheduleRegisterRequest request = new ScheduleRegisterRequest("혈압약", "08:00", List.of("MONDAY", "WEDNESDAY"));

        String body = mockMvc.perform(post("/api/parents/" + parent.getId() + "/schedules")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.medName").value("혈압약"))
                .andExpect(jsonPath("$.active").value(true))
                .andReturn()
                .getResponse()
                .getContentAsString();

        ScheduleResponse created = objectMapper.readValue(body, ScheduleResponse.class);

        mockMvc.perform(get("/api/parents/" + parent.getId() + "/schedules"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(created.id()));

        mockMvc.perform(patch("/api/schedules/" + created.id() + "/active")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(new ScheduleActiveRequest(false))))
                .andExpect(status().isOk());

        mockMvc.perform(delete("/api/schedules/" + created.id()))
                .andExpect(status().isNoContent());
    }
}
```

- [ ] **Step 6: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationScheduleControllerTest"`
Expected: FAIL (컴파일 실패 — `MedicationScheduleController`가 없음)

- [ ] **Step 7: 컨트롤러 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationScheduleController.java`:
```java
package com.chaenggyeodeurim.medication;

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
    public ScheduleResponse create(@PathVariable Long parentId, @Valid @RequestBody ScheduleRegisterRequest request) {
        Set<DayOfWeek> days = request.daysOfWeek().stream().map(DayOfWeek::valueOf).collect(Collectors.toSet());
        LocalTime reminderTime = LocalTime.parse(request.reminderTime());
        MedicationSchedule schedule = scheduleService.createSchedule(parentId, request.medName(), reminderTime, days);
        return ScheduleResponse.from(schedule);
    }

    @GetMapping("/api/parents/{parentId}/schedules")
    public List<ScheduleResponse> list(@PathVariable Long parentId) {
        return scheduleService.listSchedules(parentId).stream().map(ScheduleResponse::from).toList();
    }

    @PatchMapping("/api/schedules/{id}/active")
    public ResponseEntity<Void> setActive(@PathVariable Long id, @RequestBody ScheduleActiveRequest request) {
        scheduleService.setActive(id, request.active());
        return ResponseEntity.ok().build();
    }

    @DeleteMapping("/api/schedules/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        scheduleService.deleteSchedule(id);
        return ResponseEntity.noContent().build();
    }
}
```

- [ ] **Step 8: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationScheduleControllerTest"`
Expected: PASS

- [ ] **Step 9: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/medication/ backend/src/test/java/com/chaenggyeodeurim/medication/MedicationScheduleServiceTest.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationScheduleControllerTest.java
git commit -m "feat: add medication schedule API"
```

---

## Task 8: MedicationLog 엔티티 & 레포지토리

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogStatus.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLog.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogRepository.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogRepositoryTest.java`

**Interfaces:**
- Consumes: `MedicationSchedule` entity (Task 6)
- Produces: `MedicationLogStatus{PENDING, COMPLETED, MISSED}`,
  `MedicationLog(MedicationSchedule schedule, LocalDateTime scheduledAt)` 생성자,
  `getId()/getSchedule()/getScheduledAt()/getRespondedAt()/getStatus()`,
  `markCompleted(LocalDateTime respondedAt): void` (idempotent),
  `markMissed(): void` (PENDING일 때만 전환),
  `MedicationLogRepository extends JpaRepository<MedicationLog, Long>` with
  `List<MedicationLog> findByScheduleId(Long scheduleId)`,
  `List<MedicationLog> findByStatusAndScheduledAtBefore(MedicationLogStatus status, LocalDateTime cutoff)`,
  `Optional<MedicationLog> findByScheduleIdAndScheduledAt(Long scheduleId, LocalDateTime scheduledAt)`

- [ ] **Step 1: 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogRepositoryTest.java`:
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
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogRepositoryTest"`
Expected: FAIL (컴파일 실패 — `MedicationLog`, `MedicationLogRepository`가 없음)

- [ ] **Step 3: 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogStatus.java`:
```java
package com.chaenggyeodeurim.medication;

public enum MedicationLogStatus {
    PENDING, COMPLETED, MISSED
}
```

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLog.java`:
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

import java.time.LocalDateTime;

@Entity
@Table(name = "medication_logs")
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

    protected MedicationLog() {
    }

    public MedicationLog(MedicationSchedule schedule, LocalDateTime scheduledAt) {
        this.schedule = schedule;
        this.scheduledAt = scheduledAt;
        this.status = MedicationLogStatus.PENDING;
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
}
```

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogRepository.java`:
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
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogRepositoryTest"`
Expected: PASS

- [ ] **Step 5: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLog.java backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogStatus.java backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogRepository.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogRepositoryTest.java
git commit -m "feat: add MedicationLog entity and repository"
```

---

## Task 9: MedicationLog 조회 및 완료처리 서비스 & API

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogService.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogController.java`
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/LogResponse.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogServiceTest.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogControllerTest.java`

**Interfaces:**
- Consumes: `MedicationLog`, `MedicationLogRepository` (Task 8)
- Produces: `MedicationLogService.listLogs(Long scheduleId): List<MedicationLog>`,
  `MedicationLogService.markCompleted(Long logId): void`,
  `GET /api/schedules/{scheduleId}/logs` → `List<LogResponse>`,
  `POST /api/logs/{logId}/complete` → 200
  (참고: `POST /api/logs/{logId}/complete`는 카카오 연동 전 임시 완료 처리
  엔드포인트로, 이후 카카오 콜백 연동 계획에서 대체/재사용된다.)

- [ ] **Step 1: 서비스 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogServiceTest.java`:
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
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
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
    void markCompleted_setsStatusAndSaves() {
        MedicationLog log = new MedicationLog(schedule(), LocalDateTime.of(2026, 8, 24, 8, 0));
        when(logRepository.findById(1L)).thenReturn(Optional.of(log));

        logService.markCompleted(1L);

        ArgumentCaptor<MedicationLog> captor = ArgumentCaptor.forClass(MedicationLog.class);
        verify(logRepository).save(captor.capture());
        assertThat(captor.getValue().getStatus()).isEqualTo(MedicationLogStatus.COMPLETED);
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogServiceTest"`
Expected: FAIL (컴파일 실패 — `MedicationLogService`가 없음)

- [ ] **Step 3: 서비스 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogService.java`:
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

    public void markCompleted(Long logId) {
        MedicationLog log = logRepository.findById(logId)
                .orElseThrow(() -> new NoSuchElementException("Log not found: " + logId));
        log.markCompleted(LocalDateTime.now());
        logRepository.save(log);
    }

    public int generatePendingLogsForDueSchedules(LocalDateTime now) {
        LocalDateTime scheduledAt = now.withSecond(0).withNano(0);
        int created = 0;
        for (MedicationSchedule schedule : scheduleRepository.findByActiveTrue()) {
            boolean isDueNow = schedule.getDaysOfWeek().contains(now.getDayOfWeek())
                    && schedule.getReminderTime().equals(scheduledAt.toLocalTime());
            if (!isDueNow) {
                continue;
            }
            boolean alreadyExists = logRepository
                    .findByScheduleIdAndScheduledAt(schedule.getId(), scheduledAt)
                    .isPresent();
            if (!alreadyExists) {
                logRepository.save(new MedicationLog(schedule, scheduledAt));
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

- [ ] **Step 5: 컨트롤러 실패하는 테스트 작성**

`backend/src/main/java/com/chaenggyeodeurim/medication/LogResponse.java`:
```java
package com.chaenggyeodeurim.medication;

public record LogResponse(Long id, String scheduledAt, String respondedAt, String status) {

    public static LogResponse from(MedicationLog log) {
        return new LogResponse(
                log.getId(),
                log.getScheduledAt().toString(),
                log.getRespondedAt() == null ? null : log.getRespondedAt().toString(),
                log.getStatus().name()
        );
    }
}
```

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogControllerTest.java`:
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
    void listLogs_thenComplete_updatesStatus() throws Exception {
        User user = userRepository.save(new User("kakao-log-ctrl", "자녀A", "a@example.com"));
        Parent parent = parentRepository.save(new Parent(user, "엄마", "kakao-test-1", "010-0000-0000"));
        MedicationSchedule schedule = scheduleRepository.save(
                new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY)));
        MedicationLog log = logRepository.save(new MedicationLog(schedule, LocalDateTime.of(2026, 8, 24, 8, 0)));

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        mockMvc.perform(post("/api/logs/" + log.getId() + "/complete"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/schedules/" + schedule.getId() + "/logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("COMPLETED"));
    }
}
```

- [ ] **Step 6: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogControllerTest"`
Expected: FAIL (컴파일 실패 — `MedicationLogController`가 없음)

- [ ] **Step 7: 컨트롤러 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogController.java`:
```java
package com.chaenggyeodeurim.medication;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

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

    @PostMapping("/api/logs/{logId}/complete")
    public void complete(@PathVariable Long logId) {
        logService.markCompleted(logId);
    }
}
```

- [ ] **Step 8: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationLogControllerTest"`
Expected: PASS

- [ ] **Step 9: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogService.java backend/src/main/java/com/chaenggyeodeurim/medication/MedicationLogController.java backend/src/main/java/com/chaenggyeodeurim/medication/LogResponse.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogServiceTest.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationLogControllerTest.java
git commit -m "feat: add medication log query and completion API"
```

---

## Task 10: 리마인더 생성/미응답 처리 스케줄러

**Files:**
- Create: `backend/src/main/java/com/chaenggyeodeurim/medication/MedicationReminderScheduler.java`
- Test: `backend/src/test/java/com/chaenggyeodeurim/medication/MedicationReminderSchedulerTest.java`

**Interfaces:**
- Consumes: `MedicationLogService.generatePendingLogsForDueSchedules(LocalDateTime)`,
  `MedicationLogService.markMissedLogs(LocalDateTime, Duration)` (Task 9)
- Produces: `MedicationReminderScheduler.tick(): void` (매 분 `@Scheduled`로 호출되며,
  1시간 미응답 기준으로 `markMissedLogs` 호출)

> 참고: `generatePendingLogsForDueSchedules`/`markMissedLogs`의 핵심 로직 자체는
> Task 9에서 이미 단위 테스트로 검증됨. 이 태스크는 두 메서드를 하나의 주기적
> 트리거로 묶는 `tick()`이 두 메서드를 올바른 인자로 호출하는지만 검증한다.

- [ ] **Step 1: 실패하는 테스트 작성**

`backend/src/test/java/com/chaenggyeodeurim/medication/MedicationReminderSchedulerTest.java`:
```java
package com.chaenggyeodeurim.medication;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class MedicationReminderSchedulerTest {

    @Mock
    private MedicationLogService logService;

    @InjectMocks
    private MedicationReminderScheduler scheduler;

    @Test
    void tick_generatesPendingLogsAndMarksMissedWithOneHourTimeout() {
        scheduler.tick();

        verify(logService).generatePendingLogsForDueSchedules(any(LocalDateTime.class));
        verify(logService).markMissedLogs(any(LocalDateTime.class), eq(Duration.ofHours(1)));
    }
}
```

- [ ] **Step 2: 테스트가 실패하는지 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationReminderSchedulerTest"`
Expected: FAIL (컴파일 실패 — `MedicationReminderScheduler`가 없음)

- [ ] **Step 3: 최소 구현 작성**

`backend/src/main/java/com/chaenggyeodeurim/medication/MedicationReminderScheduler.java`:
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

    public MedicationReminderScheduler(MedicationLogService logService) {
        this.logService = logService;
    }

    @Scheduled(cron = "0 * * * * *")
    public void tick() {
        LocalDateTime now = LocalDateTime.now();
        logService.generatePendingLogsForDueSchedules(now);
        logService.markMissedLogs(now, MISSED_TIMEOUT);
    }
}
```

- [ ] **Step 4: 테스트 통과 확인**

Run: `cd backend && ./gradlew test --tests "com.chaenggyeodeurim.medication.MedicationReminderSchedulerTest"`
Expected: PASS

- [ ] **Step 5: 전체 테스트 스위트 실행**

Run: `cd backend && ./gradlew test`
Expected: 모든 테스트 PASS

- [ ] **Step 6: 커밋**

```bash
git add backend/src/main/java/com/chaenggyeodeurim/medication/MedicationReminderScheduler.java backend/src/test/java/com/chaenggyeodeurim/medication/MedicationReminderSchedulerTest.java
git commit -m "feat: add scheduler to generate reminders and mark missed logs"
```

---

## 다음 계획

이 계획 완료 후 이어질 계획:
1. **카카오 연동 계획**: 카카오 로그인으로 `UserController` 앞단 인증 추가,
   카카오 "메시지 보내기" API로 리마인드 발송, 메시지 버튼 콜백을
   `POST /api/logs/{logId}/complete`에 연결
2. **프론트엔드 계획**: React 대시보드에서 이 API들을 사용해 부모님 등록,
   스케줄 관리, 복용 이력 화면 구현
3. **배포 계획**: 운영 DB 전환, 배포 환경 구성 (별도 논의 예정)
