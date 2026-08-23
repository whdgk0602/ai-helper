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
