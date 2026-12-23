package com.chaenggyeodeurim.parent;

import com.chaenggyeodeurim.auth.TokenService;
import com.chaenggyeodeurim.kakao.KakaoApiException;
import com.chaenggyeodeurim.kakao.KakaoOAuthClient;
import com.chaenggyeodeurim.kakao.KakaoProfileResponse;
import com.chaenggyeodeurim.kakao.KakaoTokenResponse;
import com.chaenggyeodeurim.user.User;
import com.chaenggyeodeurim.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 운영과 같은 트랜잭션 경계를 확인하려고 테스트에 @Transactional을 붙이지 않는다. */
@SpringBootTest
@AutoConfigureMockMvc
class ParentLinkControllerTest {

    private static final String REDIRECT = "http://localhost:3000/parents/kakao-callback";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ParentRepository parentRepository;

    @Autowired
    private TokenService tokenService;

    @MockBean
    private KakaoOAuthClient kakaoOAuthClient;

    private User child;
    private Parent parent;

    @BeforeEach
    void setUp() {
        child = userRepository.save(new User("child-" + UUID.randomUUID(), "박지훈", null));
        parent = parentRepository.save(new Parent(child, "김영숙", null, null));
    }

    @Test
    void parentOpensInviteAndLinksWithoutLoggingIn() throws Exception {
        String token = invite();
        kakaoReturns("profile_nickname talk_message", "mother-kakao");

        mockMvc.perform(get("/api/parent-links/" + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.parentName").value("김영숙"))
                .andExpect(jsonPath("$.childName").value("박지훈"));

        link(token).andExpect(status().isNoContent());

        Parent linked = reload();
        assertThat(linked.getKakaoAccessToken()).isEqualTo("acc-1");
        assertThat(linked.getKakaoRefreshToken()).isEqualTo("ref-1");
        assertThat(linked.getKakaoTokenExpiresAt()).isAfter(LocalDateTime.now());

        // 한 번 쓴 링크는 다시 쓸 수 없다
        mockMvc.perform(get("/api/parent-links/" + token)).andExpect(status().isNotFound());
        link(token).andExpect(status().isNotFound());
    }

    @Test
    void askingAgainKeepsTheLinkAlreadySent() throws Exception {
        assertThat(invite()).isEqualTo(invite());
    }

    @Test
    void expiredInviteIsRejectedAndReplacedByANewOne() throws Exception {
        String old = parent.issueLinkToken(LocalDateTime.now().minusDays(8));
        parentRepository.save(parent);

        mockMvc.perform(get("/api/parent-links/" + old)).andExpect(status().isNotFound());
        link(old).andExpect(status().isNotFound());
        assertThat(invite()).isNotEqualTo(old);
    }

    @Test
    void childsOwnKakaoAccountIsRejectedAndTheLinkStaysUsable() throws Exception {
        String token = invite();
        kakaoReturns("profile_nickname talk_message", child.getKakaoId());

        link(token).andExpect(status().isForbidden()).andExpect(jsonPath("$.error").exists());

        assertThat(reload().isKakaoLinked()).isFalse();
        mockMvc.perform(get("/api/parent-links/" + token)).andExpect(status().isOk());
    }

    @Test
    void missingMessageConsentIsRejected() throws Exception {
        String token = invite();
        kakaoReturns("profile_nickname", "mother-kakao");

        link(token).andExpect(status().isForbidden());

        assertThat(reload().isKakaoLinked()).isFalse();
    }

    @Test
    void kakaoFailureReturnsBadGateway() throws Exception {
        String token = invite();
        when(kakaoOAuthClient.exchangeToken("code", REDIRECT)).thenThrow(new KakaoApiException("실패"));

        link(token).andExpect(status().isBadGateway());
    }

    @Test
    void onlyTheOwnerCanCreateAnInvite() throws Exception {
        mockMvc.perform(post("/api/parents/" + parent.getId() + "/link-invite"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/parents/" + parent.getId() + "/link-invite")
                        .header("Authorization", "Bearer " + tokenService.issue(child.getId() + 999)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/parents/999999/link-invite")
                        .header("Authorization", "Bearer " + tokenService.issue(child.getId())))
                .andExpect(status().isNotFound());
    }

    private String invite() throws Exception {
        String body = mockMvc.perform(post("/api/parents/" + parent.getId() + "/link-invite")
                        .header("Authorization", "Bearer " + tokenService.issue(child.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.expiresAt").exists())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(body).get("token").asText();
    }

    private ResultActions link(String token) throws Exception {
        return mockMvc.perform(post("/api/parent-links/" + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new KakaoLinkRequest("code", REDIRECT))));
    }

    private void kakaoReturns(String scope, String kakaoId) {
        when(kakaoOAuthClient.exchangeToken("code", REDIRECT))
                .thenReturn(new KakaoTokenResponse("acc-1", "ref-1", 21599, scope));
        when(kakaoOAuthClient.getProfile("acc-1")).thenReturn(new KakaoProfileResponse(kakaoId, "이름", null));
    }

    private Parent reload() {
        return parentRepository.findById(parent.getId()).orElseThrow();
    }
}
