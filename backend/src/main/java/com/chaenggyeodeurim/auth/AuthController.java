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
