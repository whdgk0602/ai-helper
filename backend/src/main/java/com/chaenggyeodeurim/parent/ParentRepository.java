package com.chaenggyeodeurim.parent;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ParentRepository extends JpaRepository<Parent, Long> {
    List<Parent> findByUserId(Long userId);

    Optional<Parent> findByLinkToken(String linkToken);
}
