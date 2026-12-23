package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.user.User;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "parents")
public class Parent {

    private static final int LINK_VALID_DAYS = 7;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private String name;

    private String kakaoTestUserId;

    private String phone;

    private String kakaoAccessToken;

    private String kakaoRefreshToken;

    private LocalDateTime kakaoTokenExpiresAt;

    /** 부모님이 본인 휴대폰에서 연동할 때 여는 링크의 토큰. 연동에 성공하면 지운다. */
    private String linkToken;

    private LocalDateTime linkTokenExpiresAt;

    protected Parent() {
    }

    public Parent(User user, String name, String kakaoTestUserId, String phone) {
        this.user = user;
        this.name = name;
        this.kakaoTestUserId = kakaoTestUserId;
        this.phone = phone;
    }

    public void updateKakaoTokens(String accessToken, String refreshToken, LocalDateTime expiresAt) {
        this.kakaoAccessToken = accessToken;
        this.kakaoRefreshToken = refreshToken;
        this.kakaoTokenExpiresAt = expiresAt;
    }

    /** 유효한 링크가 있으면 기한만 늘려, 이미 보낸 링크도 계속 쓸 수 있게 한다. */
    public String issueLinkToken(LocalDateTime now) {
        if (!isLinkTokenValid(now)) {
            this.linkToken = UUID.randomUUID().toString();
        }
        this.linkTokenExpiresAt = now.plusDays(LINK_VALID_DAYS);
        return linkToken;
    }

    public boolean isLinkTokenValid(LocalDateTime now) {
        return linkToken != null && now.isBefore(linkTokenExpiresAt);
    }

    public void clearLinkToken() {
        this.linkToken = null;
        this.linkTokenExpiresAt = null;
    }

    public LocalDateTime getLinkTokenExpiresAt() {
        return linkTokenExpiresAt;
    }

    public Long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getName() {
        return name;
    }

    public String getKakaoTestUserId() {
        return kakaoTestUserId;
    }

    public String getPhone() {
        return phone;
    }

    public String getKakaoAccessToken() {
        return kakaoAccessToken;
    }

    public String getKakaoRefreshToken() {
        return kakaoRefreshToken;
    }

    public LocalDateTime getKakaoTokenExpiresAt() {
        return kakaoTokenExpiresAt;
    }

    public boolean isKakaoLinked() {
        return kakaoAccessToken != null;
    }
}
