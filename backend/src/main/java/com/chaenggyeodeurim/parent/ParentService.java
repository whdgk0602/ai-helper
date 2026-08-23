package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserService;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ParentService {

    private final ParentRepository parentRepository;
    private final UserService userService;

    public ParentService(ParentRepository parentRepository, UserService userService) {
        this.parentRepository = parentRepository;
        this.userService = userService;
    }

    public Parent registerParent(Long userId, String name, String kakaoTestUserId, String phone) {
        User user = userService.getUser(userId);
        return parentRepository.save(new Parent(user, name, kakaoTestUserId, phone));
    }

    public List<Parent> listParents(Long userId) {
        return parentRepository.findByUserId(userId);
    }

    public void deleteParent(Long parentId) {
        parentRepository.deleteById(parentId);
    }
}
