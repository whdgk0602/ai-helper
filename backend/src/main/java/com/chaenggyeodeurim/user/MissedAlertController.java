package com.chaenggyeodeurim.user;

import com.chaenggyeodeurim.auth.AuthInterceptor;
import com.chaenggyeodeurim.common.ForbiddenException;
import com.chaenggyeodeurim.common.OwnershipGuard;
import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.parent.KakaoLinkRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDateTime;

/** 부모님이 답하지 않았을 때 자녀 본인의 카카오톡으로 알려주는 설정. */
@RestController
@RequestMapping("/api/users/{userId}/missed-alert")
public class MissedAlertController {

    private final UserService userService;
    private final UserRepository userRepository;
    private final KakaoOAuthClient kakaoOAuthClient;

    public MissedAlertController(UserService userService, UserRepository userRepository,
                                 KakaoOAuthClient kakaoOAuthClient) {
        this.userService = userService;
        this.userRepository = userRepository;
        this.kakaoOAuthClient = kakaoOAuthClient;
    }

    @GetMapping
    public MissedAlertResponse get(@PathVariable Long userId, HttpServletRequest request) {
        return MissedAlertResponse.from(ownUser(userId, request));
    }

    @PostMapping
    public MissedAlertResponse enable(@PathVariable Long userId, @Valid @RequestBody KakaoLinkRequest body,
                                      HttpServletRequest request) {
        User user = ownUser(userId, request);
        KakaoTokenResponse token = kakaoOAuthClient.exchangeToken(body.code(), body.redirectUri());
        if (!token.canSendMessage()) {
            throw new ForbiddenException("카카오톡 메시지 전송에 동의해야 알림을 받을 수 있습니다.");
        }
        if (!user.getKakaoId().equals(kakaoOAuthClient.getProfile(token.accessToken()).kakaoId())) {
            throw new ForbiddenException("로그인한 계정과 다른 카카오 계정입니다.");
        }
        user.enableMissedAlert(token.accessToken(), token.refreshToken(),
                LocalDateTime.now().plusSeconds(token.expiresInSeconds()));
        return MissedAlertResponse.from(userRepository.save(user));
    }

    @DeleteMapping
    public ResponseEntity<Void> disable(@PathVariable Long userId, HttpServletRequest request) {
        User user = ownUser(userId, request);
        user.disableMissedAlert();
        userRepository.save(user);
        return ResponseEntity.noContent().build();
    }

    private User ownUser(Long userId, HttpServletRequest request) {
        OwnershipGuard.requireOwner(userId, AuthInterceptor.currentUserId(request));
        return userService.getUser(userId);
    }
}
