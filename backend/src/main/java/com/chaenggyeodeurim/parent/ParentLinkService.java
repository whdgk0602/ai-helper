package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.common.ForbiddenException;
import com.chaenggyeodeurim.common.OwnershipGuard;
import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.NoSuchElementException;

/** 자녀가 보낸 링크로 부모님이 본인 휴대폰에서 카카오 계정을 연동한다. */
@Service
public class ParentLinkService {

    private final ParentRepository parentRepository;
    private final KakaoOAuthClient kakaoOAuthClient;

    public ParentLinkService(ParentRepository parentRepository, KakaoOAuthClient kakaoOAuthClient) {
        this.parentRepository = parentRepository;
        this.kakaoOAuthClient = kakaoOAuthClient;
    }

    @Transactional
    public LinkInviteResponse createInvite(Long parentId, Long authenticatedUserId) {
        Parent parent = parentRepository.findById(parentId)
                .orElseThrow(() -> new NoSuchElementException("Parent not found: " + parentId));
        OwnershipGuard.requireOwner(parent.getUser().getId(), authenticatedUserId);
        String token = parent.issueLinkToken(LocalDateTime.now());
        return new LinkInviteResponse(token, parent.getLinkTokenExpiresAt());
    }

    @Transactional(readOnly = true)
    public ParentLinkResponse open(String token) {
        Parent parent = findByValidToken(token);
        return new ParentLinkResponse(parent.getName(), parent.getUser().getName());
    }

    @Transactional
    public void link(String linkToken, String code, String redirectUri) {
        Parent parent = findByValidToken(linkToken);
        KakaoTokenResponse token = kakaoOAuthClient.exchangeToken(code, redirectUri);
        String kakaoId = kakaoOAuthClient.getProfile(token.accessToken()).kakaoId();
        if (parent.getUser().getKakaoId().equals(kakaoId)) {
            throw new ForbiddenException("링크를 보낸 자녀분의 카카오 계정이에요. 부모님 휴대폰에서 링크를 열어 주세요.");
        }
        if (!token.canSendMessage()) {
            throw new ForbiddenException("알림을 보내려면 '카카오톡 메시지 전송'에 동의가 필요해요.");
        }
        parent.updateKakaoTokens(token.accessToken(), token.refreshToken(),
                LocalDateTime.now().plusSeconds(token.expiresInSeconds()));
        parent.clearLinkToken();
    }

    /** 없는 링크, 만료된 링크, 이미 쓴 링크를 구분하지 않는다. */
    private Parent findByValidToken(String token) {
        return parentRepository.findByLinkToken(token)
                .filter(parent -> parent.isLinkTokenValid(LocalDateTime.now()))
                .orElseThrow(() -> new NoSuchElementException("Parent link not found or expired"));
    }
}
