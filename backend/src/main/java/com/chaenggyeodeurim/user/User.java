package com.chaenggyeodeurim.user;

import com.chaenggyeodeurim.kakao.KakaoTokens;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String kakaoId;

    @Column(nullable = false)
    private String name;

    private String email;

    /** 미응답 알림을 자녀 본인 카카오톡으로 보낼 때 쓰는 토큰. 알림을 켜지 않았으면 모두 null. */
    private String alertAccessToken;

    private String alertRefreshToken;

    private LocalDateTime alertTokenExpiresAt;

    /** 마지막 미응답 알림을 보내지 못한 시각. 보내는 데 성공하면 지운다. */
    private LocalDateTime alertFailedAt;

    protected User() {
    }

    public User(String kakaoId, String name, String email) {
        this.kakaoId = kakaoId;
        this.name = name;
        this.email = email;
    }

    public void enableMissedAlert(String accessToken, String refreshToken, LocalDateTime expiresAt) {
        updateAlertTokens(new KakaoTokens(accessToken, refreshToken, expiresAt));
        this.alertFailedAt = null;
    }

    public void updateAlertTokens(KakaoTokens tokens) {
        this.alertAccessToken = tokens.accessToken();
        this.alertRefreshToken = tokens.refreshToken();
        this.alertTokenExpiresAt = tokens.expiresAt();
    }

    public void disableMissedAlert() {
        updateAlertTokens(new KakaoTokens(null, null, null));
        this.alertFailedAt = null;
    }

    public void recordAlertResult(boolean sent, LocalDateTime now) {
        this.alertFailedAt = sent ? null : now;
    }

    public boolean isMissedAlertEnabled() {
        return alertAccessToken != null;
    }

    public boolean isMissedAlertFailed() {
        return alertFailedAt != null;
    }

    public KakaoTokens getAlertTokens() {
        return new KakaoTokens(alertAccessToken, alertRefreshToken, alertTokenExpiresAt);
    }

    public Long getId() {
        return id;
    }

    public String getKakaoId() {
        return kakaoId;
    }

    public String getName() {
        return name;
    }

    public String getEmail() {
        return email;
    }
}
