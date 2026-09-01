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

@Entity
@Table(name = "parents")
public class Parent {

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
