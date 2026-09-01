package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.kakao.KakaoApiException;
import com.chaenggyeodeurim.kakao.KakaoMessageClient;
import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoProperties;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.parent.ParentRepository;
import com.chaenggyeodeurim.user.User;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.lang.reflect.Field;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReminderMessageServiceTest {

    @Mock
    private KakaoOAuthClient kakaoOAuthClient;

    @Mock
    private KakaoMessageClient kakaoMessageClient;

    @Mock
    private ParentRepository parentRepository;

    @Mock
    private MedicationLogRepository logRepository;

    private long logIdCounter = 1L;

    @BeforeEach
    void setUp() throws NoSuchFieldException, IllegalAccessException {
        logIdCounter = 1L;
        when(logRepository.save(any(MedicationLog.class))).thenAnswer(inv -> {
            MedicationLog log = inv.getArgument(0);
            // Assign ID using reflection if not already set
            if (log.getId() == null) {
                Field idField = MedicationLog.class.getDeclaredField("id");
                idField.setAccessible(true);
                idField.set(log, logIdCounter++);
            }
            return log;
        });
    }

    private KakaoProperties properties() {
        KakaoProperties properties = new KakaoProperties();
        properties.setConfirmBaseUrl("http://localhost:8080");
        return properties;
    }

    private ReminderMessageService service() {
        return new ReminderMessageService(kakaoOAuthClient, kakaoMessageClient, properties(), parentRepository, logRepository);
    }

    private MedicationLog logWithLinkedParent(LocalDateTime tokenExpiresAt) throws NoSuchFieldException, IllegalAccessException {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        parent.updateKakaoTokens("acc-1", "ref-1", tokenExpiresAt);
        MedicationSchedule schedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 10, 24, 8, 0));
        // Pre-assign ID for testing
        Field idField = MedicationLog.class.getDeclaredField("id");
        idField.setAccessible(true);
        idField.set(log, logIdCounter++);
        return log;
    }

    @Test
    void sendReminder_withoutKakaoLink_marksFailedWithoutCallingClient() {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-0000-0000");
        MedicationSchedule schedule = new MedicationSchedule(parent, "혈압약", LocalTime.of(8, 0), Set.of(DayOfWeek.MONDAY));
        MedicationLog log = new MedicationLog(schedule, LocalDateTime.of(2026, 10, 24, 8, 0));

        service().sendReminder(log);

        assertThat(log.getSendFailureReason()).isEqualTo("카카오 계정 미연동");
        assertThat(log.getNotifiedAt()).isNotNull();
        verify(kakaoMessageClient, never()).sendReminder(anyString(), anyString(), anyString());
        verify(logRepository).save(log);
    }

    @Test
    void sendReminder_withValidToken_sendsAndMarksNotified() throws NoSuchFieldException, IllegalAccessException {
        MedicationLog log = logWithLinkedParent(LocalDateTime.now().plusYears(1));

        service().sendReminder(log);

        verify(kakaoMessageClient).sendReminder("acc-1", "혈압약",
                "http://localhost:8080/api/logs/" + log.getId() + "/confirm?token=" + log.getConfirmToken());
        assertThat(log.getNotifiedAt()).isNotNull();
        assertThat(log.getSendFailureReason()).isNull();
        verify(logRepository).save(log);
    }

    @Test
    void sendReminder_withExpiredToken_refreshesBeforeSending() throws NoSuchFieldException, IllegalAccessException {
        MedicationLog log = logWithLinkedParent(LocalDateTime.of(2026, 8, 24, 8, 30));
        when(kakaoOAuthClient.refreshToken("ref-1")).thenReturn(new KakaoTokenResponse("acc-2", "ref-2", 3600));

        service().sendReminder(log);

        verify(kakaoMessageClient).sendReminder("acc-2", "혈압약",
                "http://localhost:8080/api/logs/" + log.getId() + "/confirm?token=" + log.getConfirmToken());
        verify(parentRepository).save(log.getSchedule().getParent());
        assertThat(log.getSchedule().getParent().getKakaoAccessToken()).isEqualTo("acc-2");
        assertThat(log.getNotifiedAt()).isNotNull();
        assertThat(log.getSendFailureReason()).isNull();
        verify(logRepository).save(log);
    }

    @Test
    void sendReminder_retriesOnceThenMarksFailed() throws NoSuchFieldException, IllegalAccessException {
        MedicationLog log = logWithLinkedParent(LocalDateTime.of(2026, 10, 24, 9, 0));
        doThrow(new KakaoApiException("일시적 오류"))
                .when(kakaoMessageClient).sendReminder(anyString(), anyString(), anyString());

        service().sendReminder(log);

        verify(kakaoMessageClient, times(2)).sendReminder(anyString(), anyString(), anyString());
        assertThat(log.getSendFailureReason()).isEqualTo("일시적 오류");
        assertThat(log.getNotifiedAt()).isNotNull();
        verify(logRepository).save(log);
    }

    @Test
    void sendReminder_whenTokenRefreshFails_marksFailedWithoutSending() throws NoSuchFieldException, IllegalAccessException {
        MedicationLog log = logWithLinkedParent(LocalDateTime.of(2026, 8, 24, 8, 30));
        doThrow(new KakaoApiException("토큰 갱신 실패"))
                .when(kakaoOAuthClient).refreshToken("ref-1");

        service().sendReminder(log);

        assertThat(log.getSendFailureReason()).isEqualTo("토큰 갱신 실패");
        assertThat(log.getNotifiedAt()).isNotNull();
        verify(kakaoMessageClient, never()).sendReminder(anyString(), anyString(), anyString());
        verify(logRepository).save(log);
    }
}
