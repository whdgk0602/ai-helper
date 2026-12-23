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
import java.util.List;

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

    /**
     * 같은 부모님, 같은 예정 시각의 기록들을 메시지 하나로 보낸다. 모두 같은 발송 시각을 남기며,
     * 확인 버튼을 눌렀을 때 함께 완료할 묶음을 이 값으로 찾는다.
     */
    public void sendReminder(List<MedicationLog> logs) {
        LocalDateTime now = LocalDateTime.now();
        MedicationLog first = logs.get(0);
        Parent parent = first.getSchedule().getParent();

        if (!parent.isKakaoLinked()) {
            // Record why, but leave the logs PENDING and unnotified so they are retried on later ticks —
            // the parent may link their Kakao account at any time. markMissedLogs() bounds how
            // long they can stay pending, so this cannot loop forever.
            for (MedicationLog log : logs) {
                if (!NOT_LINKED_REASON.equals(log.getSendFailureReason())) {
                    log.markNotSentYet(NOT_LINKED_REASON);
                    logRepository.save(log);
                }
            }
            return;
        }

        String confirmUrl = kakaoProperties.getConfirmBaseUrl() + "/api/logs/" + first.getId() + "/confirm?token=" + first.getConfirmToken();
        String text = ReminderText.compose(parent.getUser().getName(),
                logs.stream().map(log -> log.getSchedule().getMedName()).toList());

        String failureReason = null;
        try {
            sendWithOneRetry(ensureValidAccessToken(parent, now), text, confirmUrl);
        } catch (KakaoApiException failure) {
            failureReason = failure.getMessage();
        }

        for (MedicationLog log : logs) {
            if (failureReason == null) {
                log.markNotificationSent(now);
            } else {
                log.markNotificationFailed(now, failureReason);
            }
            logRepository.save(log);
        }
    }

    private void sendWithOneRetry(String accessToken, String text, String confirmUrl) {
        try {
            kakaoMessageClient.sendReminder(accessToken, text, confirmUrl);
        } catch (KakaoApiException firstFailure) {
            kakaoMessageClient.sendReminder(accessToken, text, confirmUrl);
        }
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
