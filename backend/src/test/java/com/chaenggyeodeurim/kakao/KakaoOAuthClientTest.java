package com.chaenggyeodeurim.kakao;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KakaoOAuthClientTest {

    private KakaoProperties properties() {
        KakaoProperties properties = new KakaoProperties();
        properties.setRestApiKey("test-key");
        properties.getOauth().setTokenUri("http://kakao-test.invalid/oauth/token");
        properties.getOauth().setProfileUri("http://kakao-test.invalid/v2/user/me");
        return properties;
    }

    @Test
    void exchangeToken_parsesAccessAndRefreshToken() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoOAuthClient client = new KakaoOAuthClient(restTemplate, properties());

        server.expect(requestTo("http://kakao-test.invalid/oauth/token"))
                .andExpect(method(POST))
                .andRespond(withSuccess(
                        "{\"access_token\":\"acc-1\",\"refresh_token\":\"ref-1\",\"expires_in\":21599}",
                        MediaType.APPLICATION_JSON));

        KakaoTokenResponse result = client.exchangeToken("auth-code", "http://localhost:3000/callback");

        assertThat(result.accessToken()).isEqualTo("acc-1");
        assertThat(result.refreshToken()).isEqualTo("ref-1");
        assertThat(result.expiresInSeconds()).isEqualTo(21599);
        server.verify();
    }

    @Test
    void refreshToken_parsesNewAccessToken() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoOAuthClient client = new KakaoOAuthClient(restTemplate, properties());

        server.expect(requestTo("http://kakao-test.invalid/oauth/token"))
                .andExpect(method(POST))
                .andRespond(withSuccess(
                        "{\"access_token\":\"acc-2\",\"refresh_token\":\"ref-1\",\"expires_in\":21599}",
                        MediaType.APPLICATION_JSON));

        KakaoTokenResponse result = client.refreshToken("ref-1");

        assertThat(result.accessToken()).isEqualTo("acc-2");
        server.verify();
    }

    @Test
    void getProfile_parsesKakaoIdNicknameAndEmail() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoOAuthClient client = new KakaoOAuthClient(restTemplate, properties());

        server.expect(requestTo("http://kakao-test.invalid/v2/user/me"))
                .andExpect(method(GET))
                .andRespond(withSuccess(
                        "{\"id\":123456,\"kakao_account\":{\"email\":\"a@example.com\",\"profile\":{\"nickname\":\"홍길동\"}}}",
                        MediaType.APPLICATION_JSON));

        KakaoProfileResponse result = client.getProfile("acc-1");

        assertThat(result.kakaoId()).isEqualTo("123456");
        assertThat(result.nickname()).isEqualTo("홍길동");
        assertThat(result.email()).isEqualTo("a@example.com");
        server.verify();
    }

    @Test
    void exchangeToken_wrapsHttpErrorAsKakaoApiException() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoOAuthClient client = new KakaoOAuthClient(restTemplate, properties());

        server.expect(requestTo("http://kakao-test.invalid/oauth/token"))
                .andRespond(withBadRequest());

        assertThatThrownBy(() -> client.exchangeToken("bad-code", "http://localhost/cb"))
                .isInstanceOf(KakaoApiException.class);
    }
}
