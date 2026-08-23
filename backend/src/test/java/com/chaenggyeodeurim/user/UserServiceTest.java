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
