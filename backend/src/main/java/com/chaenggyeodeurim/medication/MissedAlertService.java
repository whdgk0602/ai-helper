package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.kakao.KakaoApiException;
import com.chaenggyeodeurim.kakao.KakaoMessageClient;
import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoTokens;
import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/** 부모님이 답하지 않았을 때 자녀 본인의 카카오톡으로 알려준다. 자녀가 켠 경우에만 보낸다. */
@Service
public class MissedAlertService {

    private static final Logger log = LoggerFactory.getLogger(MissedAlertService.class);

    private final KakaoOAuthClient kakaoOAuthClient;
    private final KakaoMessageClient kakaoMessageClient;
    private final UserRepository userRepository;
    private final String frontendUrl;

    public MissedAlertService(KakaoOAuthClient kakaoOAuthClient, KakaoMessageClient kakaoMessageClient,
                              UserRepository userRepository, @Value("${cors.allowed-origin}") String frontendUrl) {
        this.kakaoOAuthClient = kakaoOAuthClient;
        this.kakaoMessageClient = kakaoMessageClient;
        this.userRepository = userRepository;
        this.frontendUrl = frontendUrl;
    }

    /** 같은 부모님, 같은 예정 시각의 미응답 기록들을 메시지 하나로 알린다. */
    public void alert(List<MedicationLog> missed) {
        MedicationLog first = missed.get(0);
        Parent parent = first.getSchedule().getParent();
        User child = parent.getUser();
        if (!child.isMissedAlertEnabled()) {
            return;
        }

        LocalDateTime now = LocalDateTime.now();
        String text = compose(parent.getName(),
                missed.stream().map(entry -> entry.getSchedule().getMedName()).toList(), first.getScheduledAt());
        String logsUrl = frontendUrl + "/schedules/" + first.getSchedule().getId() + "/logs";

        boolean sent = true;
        try {
            KakaoTokens tokens = child.getAlertTokens().refreshIfExpiring(kakaoOAuthClient, now);
            child.updateAlertTokens(tokens);
            sendWithOneRetry(tokens.accessToken(), text, logsUrl);
        } catch (KakaoApiException e) {
            log.warn("Failed to send missed alert to user {}: {}", child.getId(), e.getMessage());
            sent = false;
        }
        child.recordAlertResult(sent, now);
        userRepository.save(child);
    }

    private void sendWithOneRetry(String accessToken, String text, String logsUrl) {
        try {
            kakaoMessageClient.sendMissedAlert(accessToken, text, logsUrl);
        } catch (KakaoApiException firstFailure) {
            kakaoMessageClient.sendMissedAlert(accessToken, text, logsUrl);
        }
    }

    static String compose(String parentName, List<String> medNames, LocalDateTime scheduledAt) {
        String text = build(parentName, String.join(", ", medNames), scheduledAt);
        return text.length() <= ReminderText.MAX_LENGTH
                ? text
                : build(ReminderText.shorten(parentName), ReminderText.summarize(medNames), scheduledAt);
    }

    private static String build(String parentName, String meds, LocalDateTime scheduledAt) {
        return parentName + " 님이 아직 약을 확인하지 않으셨어요.\n"
                + ReminderText.formatTime(scheduledAt) + " · " + meds
                + "\n알림을 못 보셨을 수도 있으니 연락해 보세요.";
    }
}
