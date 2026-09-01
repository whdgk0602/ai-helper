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

    @PostMapping("/api/parents/{parentId}/kakao-link")
    public ParentResponse linkKakao(@PathVariable Long parentId, @Valid @RequestBody KakaoLinkRequest request) {
        Parent parent = parentService.linkKakaoAccount(parentId, request.code(), request.redirectUri());
        return ParentResponse.from(parent);
    }
}
