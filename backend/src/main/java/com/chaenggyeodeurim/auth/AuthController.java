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
