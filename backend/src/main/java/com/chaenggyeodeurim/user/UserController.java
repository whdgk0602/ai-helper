package com.chaenggyeodeurim.user;

import com.chaenggyeodeurim.auth.AuthInterceptor;
import com.chaenggyeodeurim.common.OwnershipGuard;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/{id}")
    public UserResponse get(@PathVariable Long id, HttpServletRequest request) {
        OwnershipGuard.requireOwner(id, AuthInterceptor.currentUserId(request));
        return UserResponse.from(userService.getUser(id));
    }
}
