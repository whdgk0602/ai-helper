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

    static final String NOT_LINKED_REASON = "카카오가 연동되지 않아 보내지 못했어요";

    private static final long TOKEN_EXPIRY_MARGIN_SECONDS = 60;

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
            // Record why, but leave the log PENDING and unnotified so it is retried on later ticks —
            // the parent may link their Kakao account at any time. markMissedLogs() bounds how
            // long it can stay pending, so this cannot loop forever.
            if (!NOT_LINKED_REASON.equals(log.getSendFailureReason())) {
                log.markNotSentYet(NOT_LINKED_REASON);
                logRepository.save(log);
            }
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
        // Refresh a little early: a token that expires seconds from now would die mid-call.
        if (parent.getKakaoTokenExpiresAt() != null
                && now.plusSeconds(TOKEN_EXPIRY_MARGIN_SECONDS).isBefore(parent.getKakaoTokenExpiresAt())) {
            return parent.getKakaoAccessToken();
        }
        KakaoTokenResponse refreshed = kakaoOAuthClient.refreshToken(parent.getKakaoRefreshToken());
        LocalDateTime newExpiresAt = now.plusSeconds(refreshed.expiresInSeconds());
        // Kakao omits refresh_token unless the existing one is close to expiring; keep the
        // stored one in that case instead of overwriting it with null.
        String refreshTokenToStore = refreshed.refreshToken() != null
                ? refreshed.refreshToken()
                : parent.getKakaoRefreshToken();
        parent.updateKakaoTokens(refreshed.accessToken(), refreshTokenToStore, newExpiresAt);
        parentRepository.save(parent);
        return refreshed.accessToken();
    }
}
