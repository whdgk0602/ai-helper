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

    protected Parent() {
    }

    public Parent(User user, String name, String kakaoTestUserId, String phone) {
        this.user = user;
        this.name = name;
        this.kakaoTestUserId = kakaoTestUserId;
        this.phone = phone;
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
}
