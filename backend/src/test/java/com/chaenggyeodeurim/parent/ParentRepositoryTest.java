package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
class ParentRepositoryTest {

    @Autowired
    private ParentRepository parentRepository;

    @Autowired
    private UserRepository userRepository;

    @Test
    void findByUserId_returnsOnlyThatUsersParents() {
        User owner = userRepository.save(new User("kakao-1", "자녀A", "a@example.com"));
        User other = userRepository.save(new User("kakao-2", "자녀B", "b@example.com"));
        parentRepository.save(new Parent(owner, "엄마", "kakao-test-1", "010-1111-2222"));
        parentRepository.save(new Parent(other, "아빠", "kakao-test-2", "010-3333-4444"));

        List<Parent> result = parentRepository.findByUserId(owner.getId());

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getName()).isEqualTo("엄마");
    }
}
