package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.medication.MedicationLogRepository;
import com.chaenggyeodeurim.medication.MedicationScheduleRepository;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParentServiceTest {

    @Mock
    private ParentRepository parentRepository;

    @Mock
    private UserService userService;

    @Mock
    private MedicationScheduleRepository scheduleRepository;

    @Mock
    private MedicationLogRepository logRepository;

    @Mock
    private KakaoOAuthClient kakaoOAuthClient;

    @InjectMocks
    private ParentService parentService;

    @Test
    void registerParent_savesParentLinkedToUser() {
        User user = new User("kakao-1", "자녀A", "a@example.com");
        when(userService.getUser(1L)).thenReturn(user);
        when(parentRepository.save(any(Parent.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Parent result = parentService.registerParent(1L, "엄마", "kakao-test-1", "010-1111-2222");

        assertThat(result.getName()).isEqualTo("엄마");
        assertThat(result.getUser()).isSameAs(user);
    }

    @Test
    void listParents_delegatesToRepository() {
        Parent parent = new Parent(new User("kakao-1", "자녀A", "a@example.com"), "엄마", "kakao-test-1", "010-1111-2222");
        when(parentRepository.findByUserId(1L)).thenReturn(List.of(parent));

        List<Parent> result = parentService.listParents(1L);

        assertThat(result).containsExactly(parent);
    }

    @Test
    void deleteParent_delegatesToRepository() {
        User user = mock(User.class);
        when(user.getId()).thenReturn(1L);
        Parent parent = new Parent(user, "엄마", "kakao-test-1", "010-1111-2222");
        when(parentRepository.findById(5L)).thenReturn(Optional.of(parent));
        when(scheduleRepository.findByParentId(5L)).thenReturn(List.of());

        parentService.deleteParent(5L, 1L);

        verify(scheduleRepository).deleteByParentId(5L);
        verify(parentRepository).deleteById(5L);
    }

    @Test
    void linkKakaoAccount_exchangesCodeAndStoresTokensOnParent() {
        User user = mock(User.class);
        when(user.getId()).thenReturn(1L);
        Parent parent = new Parent(user, "엄마", "kakao-test-1", "010-0000-0000");
        when(parentRepository.findById(1L)).thenReturn(Optional.of(parent));
        when(kakaoOAuthClient.exchangeToken("auth-code", "http://localhost:3000/cb"))
                .thenReturn(new KakaoTokenResponse("acc-1", "ref-1", 21599));
        when(parentRepository.save(any(Parent.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Parent result = parentService.linkKakaoAccount(1L, "auth-code", "http://localhost:3000/cb", 1L);

        assertThat(result.getKakaoAccessToken()).isEqualTo("acc-1");
        assertThat(result.getKakaoRefreshToken()).isEqualTo("ref-1");
        assertThat(result.isKakaoLinked()).isTrue();
    }
}
