package com.chaenggyeodeurim.medication;

import com.chaenggyeodeurim.kakao.KakaoApiException;
import com.chaenggyeodeurim.kakao.KakaoMessageClient;
import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.parent.Parent;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MissedAlertServiceTest {

    private static final LocalDateTime EIGHT = LocalDateTime.of(2026, 12, 23, 8, 0);

    @Mock
    private KakaoOAuthClient kakaoOAuthClient;

    @Mock
    private KakaoMessageClient kakaoMessageClient;

    @Mock
    private UserRepository userRepository;

    private MissedAlertService service;
    private final User child = new User("kakao-1", "박지훈", null);

    @BeforeEach
    void setUp() {
        service = new MissedAlertService(kakaoOAuthClient, kakaoMessageClient, userRepository, "https://front.example.com");
    }

    private MedicationLog log(String medName) {
        Parent parent = new Parent(child, "김영숙", null, null);
        return new MedicationLog(
                new MedicationSchedule(parent, medName, EIGHT.toLocalTime(), Set.of(DayOfWeek.WEDNESDAY)), EIGHT);
    }

    @Test
    void alert_doesNothingWhenTheChildHasNotTurnedItOn() {
        service.alert(List.of(log("혈압약")));

        verifyNoInteractions(kakaoMessageClient, kakaoOAuthClient, userRepository);
    }

    @Test
    void alert_sendsOneMessageForAllMeds() {
        child.enableMissedAlert("acc", "ref", LocalDateTime.now().plusHours(6));

        service.alert(List.of(log("혈압약"), log("당뇨약")));

        verify(kakaoMessageClient).sendMissedAlert(eq("acc"), eq("""
                김영숙 님이 아직 약을 확인하지 않으셨어요.
                12월 23일 오전 8시 · 혈압약, 당뇨약
                알림을 못 보셨을 수도 있으니 연락해 보세요."""), startsWith("https://front.example.com/schedules/"));
        assertThat(child.isMissedAlertFailed()).isFalse();
    }

    @Test
    void alert_refreshesAnExpiredTokenAndStoresIt() {
        child.enableMissedAlert("old", "ref", LocalDateTime.now().minusHours(1));
        when(kakaoOAuthClient.refreshToken("ref")).thenReturn(new KakaoTokenResponse("new", null, 3600));

        service.alert(List.of(log("혈압약")));

        verify(kakaoMessageClient).sendMissedAlert(eq("new"), anyString(), anyString());
        verify(userRepository).save(child);
        assertThat(child.getAlertTokens().accessToken()).isEqualTo("new");
        assertThat(child.getAlertTokens().refreshToken()).isEqualTo("ref");
    }

    @Test
    void alert_retriesOnceThenRemembersTheFailureUntilTheNextSuccess() {
        child.enableMissedAlert("acc", "ref", LocalDateTime.now().plusHours(6));
        doThrow(new KakaoApiException("x")).doThrow(new KakaoApiException("x")).doNothing()
                .when(kakaoMessageClient).sendMissedAlert(any(), any(), any());

        service.alert(List.of(log("혈압약")));
        verify(kakaoMessageClient, times(2)).sendMissedAlert(any(), any(), any());
        assertThat(child.isMissedAlertFailed()).isTrue();

        service.alert(List.of(log("혈압약")));
        assertThat(child.isMissedAlertFailed()).isFalse();
        verify(userRepository, times(2)).save(child);
    }

    @Test
    void alert_whenRefreshFails_marksFailedWithoutSending() {
        child.enableMissedAlert("old", "ref", LocalDateTime.now().minusHours(1));
        when(kakaoOAuthClient.refreshToken("ref")).thenThrow(new KakaoApiException("만료"));

        service.alert(List.of(log("혈압약")));

        assertThat(child.isMissedAlertFailed()).isTrue();
        verify(kakaoMessageClient, never()).sendMissedAlert(any(), any(), any());
    }

    @Test
    void text_staysWithinKakaosLimit() {
        String text = MissedAlertService.compose("가".repeat(255), Collections.nCopies(30, "아주긴이름의영양제"), EIGHT);

        assertThat(text).hasSizeLessThanOrEqualTo(200).endsWith("연락해 보세요.");
    }
}
