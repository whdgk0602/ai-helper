package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.common.OwnershipGuard;
import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.medication.MedicationLogRepository;
import com.chaenggyeodeurim.medication.MedicationSchedule;
import com.chaenggyeodeurim.medication.MedicationScheduleRepository;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;

@Service
public class ParentService {

    private final ParentRepository parentRepository;
    private final UserService userService;
    private final MedicationScheduleRepository scheduleRepository;
    private final MedicationLogRepository logRepository;
    private final KakaoOAuthClient kakaoOAuthClient;

    public ParentService(ParentRepository parentRepository, UserService userService,
                          MedicationScheduleRepository scheduleRepository, MedicationLogRepository logRepository,
                          KakaoOAuthClient kakaoOAuthClient) {
        this.parentRepository = parentRepository;
        this.userService = userService;
        this.scheduleRepository = scheduleRepository;
        this.logRepository = logRepository;
        this.kakaoOAuthClient = kakaoOAuthClient;
    }

    public Parent registerParent(Long userId, String name, String kakaoTestUserId, String phone) {
        User user = userService.getUser(userId);
        return parentRepository.save(new Parent(user, name, kakaoTestUserId, phone));
    }

    public List<Parent> listParents(Long userId) {
        return parentRepository.findByUserId(userId);
    }

    @Transactional
    public void deleteParent(Long parentId, Long authenticatedUserId) {
        Parent parent = parentRepository.findById(parentId)
                .orElseThrow(() -> new NoSuchElementException("Parent not found: " + parentId));
        OwnershipGuard.requireOwner(parent.getUser().getId(), authenticatedUserId);
        for (MedicationSchedule schedule : scheduleRepository.findByParentId(parentId)) {
            logRepository.deleteByScheduleId(schedule.getId());
        }
        scheduleRepository.deleteByParentId(parentId);
        parentRepository.deleteById(parentId);
    }

    @Transactional
    public Parent linkKakaoAccount(Long parentId, String code, String redirectUri, Long authenticatedUserId) {
        Parent parent = parentRepository.findById(parentId)
                .orElseThrow(() -> new NoSuchElementException("Parent not found: " + parentId));
        OwnershipGuard.requireOwner(parent.getUser().getId(), authenticatedUserId);
        KakaoTokenResponse token = kakaoOAuthClient.exchangeToken(code, redirectUri);
        LocalDateTime expiresAt = LocalDateTime.now().plusSeconds(token.expiresInSeconds());
        parent.updateKakaoTokens(token.accessToken(), token.refreshToken(), expiresAt);
        return parentRepository.save(parent);
    }
}
