package com.chaenggyeodeurim.user;

import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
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

    /** 미응답 알림을 켜 둔 자녀라면 방금 로그인한 토큰으로 바꿔 둔다 (리프레시 토큰 만료 방지). */
    public void renewAlertTokens(User user, KakaoTokenResponse token) {
        if (!user.isMissedAlertEnabled() || !token.canSendMessage()) {
            return;
        }
        user.enableMissedAlert(token.accessToken(), token.refreshToken(),
                LocalDateTime.now().plusSeconds(token.expiresInSeconds()));
        userRepository.save(user);
    }

    public User getUser(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NoSuchElementException("User not found: " + userId));
    }
}
