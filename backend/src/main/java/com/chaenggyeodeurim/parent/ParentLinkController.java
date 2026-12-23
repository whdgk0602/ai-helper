package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.auth.AuthInterceptor;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** /api/parent-links/** 는 로그인하지 않는 부모님이 쓰므로 링크 토큰으로만 보호한다. */
@RestController
public class ParentLinkController {

    private final ParentLinkService parentLinkService;

    public ParentLinkController(ParentLinkService parentLinkService) {
        this.parentLinkService = parentLinkService;
    }

    @PostMapping("/api/parents/{parentId}/link-invite")
    public LinkInviteResponse createInvite(@PathVariable Long parentId, HttpServletRequest request) {
        return parentLinkService.createInvite(parentId, AuthInterceptor.currentUserId(request));
    }

    @GetMapping("/api/parent-links/{token}")
    public ParentLinkResponse open(@PathVariable String token) {
        return parentLinkService.open(token);
    }

    @PostMapping("/api/parent-links/{token}")
    public ResponseEntity<Void> link(@PathVariable String token, @Valid @RequestBody KakaoLinkRequest request) {
        parentLinkService.link(token, request.code(), request.redirectUri());
        return ResponseEntity.noContent().build();
    }
}
