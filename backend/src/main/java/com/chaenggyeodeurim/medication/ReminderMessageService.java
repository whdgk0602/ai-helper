package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.kakao.KakaoApiException;
import com.chaenggyeodeurim.kakao.KakaoMessageClient;
import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoProperties;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

@Service
public class ReminderMessageService {

    private final KakaoOAuthClient kakaoOAuthClient;
    private final KakaoMessageClient kakaoMessageClient;
    private final KakaoProperties kakaoProperties;
    private final ParentRepository parentRepository;
    private final MedicationLogRepository logRepository;

    public ReminderMessageService(KakaoOAuthClient kakaoOAuthClient, KakaoMessageClient kakaoMessageClient,
                                   KakaoProperties kakaoProperties, ParentRepository parentRepository,
                                   MedicationLogRepository logRepository) {
        this.kakaoOAuthClient = kakaoOAuthClient;
        this.kakaoMessageClient = kakaoMessageClient;
        this.kakaoProperties = kakaoProperties;
        this.parentRepository = parentRepository;
        this.logRepository = logRepository;
    }

    public void sendReminder(MedicationLog log) {
        LocalDateTime now = LocalDateTime.now();
        Parent parent = log.getSchedule().getParent();

        if (!parent.isKakaoLinked()) {
            log.markNotificationFailed(now, "카카오 계정 미연동");
            logRepository.save(log);
            return;
        }

        String accessToken;
        try {
            accessToken = ensureValidAccessToken(parent, now);
        } catch (KakaoApiException tokenFailure) {
            log.markNotificationFailed(now, tokenFailure.getMessage());
            logRepository.save(log);
            return;
        }

        String confirmUrl = kakaoProperties.getConfirmBaseUrl() + "/api/logs/" + log.getId() + "/confirm?token=" + log.getConfirmToken();
        String medName = log.getSchedule().getMedName();

        try {
            kakaoMessageClient.sendReminder(accessToken, medName, confirmUrl);
            log.markNotificationSent(now);
        } catch (KakaoApiException firstFailure) {
            try {
                kakaoMessageClient.sendReminder(accessToken, medName, confirmUrl);
                log.markNotificationSent(now);
            } catch (KakaoApiException secondFailure) {
                log.markNotificationFailed(now, secondFailure.getMessage());
            }
        }

        logRepository.save(log);
    }

    private String ensureValidAccessToken(Parent parent, LocalDateTime now) {
        if (parent.getKakaoTokenExpiresAt() != null && now.isBefore(parent.getKakaoTokenExpiresAt())) {
            return parent.getKakaoAccessToken();
        }
        KakaoTokenResponse refreshed = kakaoOAuthClient.refreshToken(parent.getKakaoRefreshToken());
        LocalDateTime newExpiresAt = now.plusSeconds(refreshed.expiresInSeconds());
        parent.updateKakaoTokens(refreshed.accessToken(), refreshed.refreshToken(), newExpiresAt);
        parentRepository.save(parent);
        return refreshed.accessToken();
    }
}
