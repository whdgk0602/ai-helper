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

    @Test
    void renewAlertTokens_onlyWhenAlertsAreOnAndTheTokenCanSend() {
        com.chaenggyeodeurim.kakao.KakaoTokenResponse token =
                new com.chaenggyeodeurim.kakao.KakaoTokenResponse("acc-2", "ref-2", 3600, "profile_nickname talk_message");
        User user = new User("kakao-1", "자녀A", null);

        userService.renewAlertTokens(user, token);
        assertThat(user.isMissedAlertEnabled()).isFalse();

        user.enableMissedAlert("acc-1", "ref-1", java.time.LocalDateTime.now());
        userService.renewAlertTokens(user, new com.chaenggyeodeurim.kakao.KakaoTokenResponse("no", "no", 3600, "profile_nickname"));
        assertThat(user.getAlertTokens().accessToken()).isEqualTo("acc-1");

        userService.renewAlertTokens(user, token);
        assertThat(user.getAlertTokens().accessToken()).isEqualTo("acc-2");
    }
}
