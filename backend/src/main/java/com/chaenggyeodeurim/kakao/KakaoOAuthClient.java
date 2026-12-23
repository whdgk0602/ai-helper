package com.chaenggyeodeurim.kakao;

import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@Component
public class KakaoOAuthClient {

    private final RestTemplate restTemplate;
    private final KakaoProperties properties;

    public KakaoOAuthClient(RestTemplate restTemplate, KakaoProperties properties) {
        this.restTemplate = restTemplate;
        this.properties = properties;
    }

    public KakaoTokenResponse exchangeToken(String code, String redirectUri) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("grant_type", "authorization_code");
        body.add("client_id", properties.getRestApiKey());
        body.add("redirect_uri", redirectUri);
        body.add("code", code);
        return requestToken(body);
    }

    public KakaoTokenResponse refreshToken(String refreshToken) {
        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("grant_type", "refresh_token");
        body.add("client_id", properties.getRestApiKey());
        body.add("refresh_token", refreshToken);
        return requestToken(body);
    }

    private KakaoTokenResponse requestToken(MultiValueMap<String, String> body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);

        try {
            KakaoTokenApiResponse response = restTemplate.postForObject(
                    properties.getOauth().getTokenUri(), request, KakaoTokenApiResponse.class);
            if (response == null) {
                throw new KakaoApiException("카카오 토큰 응답이 비어있습니다");
            }
            return new KakaoTokenResponse(response.accessToken(), response.refreshToken(), response.expiresIn(),
                    response.scope());
        } catch (RestClientException e) {
            throw new KakaoApiException("카카오 토큰 발급 실패", e);
        }
    }

    public KakaoProfileResponse getProfile(String accessToken) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(accessToken);
        HttpEntity<Void> request = new HttpEntity<>(headers);

        try {
            KakaoProfileApiResponse response = restTemplate.exchange(
                    properties.getOauth().getProfileUri(), HttpMethod.GET, request, KakaoProfileApiResponse.class).getBody();
            if (response == null) {
                throw new KakaoApiException("카카오 프로필 응답이 비어있습니다");
            }
            String email = response.kakaoAccount() == null ? null : response.kakaoAccount().email();
            String nickname = response.kakaoAccount() == null || response.kakaoAccount().profile() == null
                    ? null : response.kakaoAccount().profile().nickname();
            return new KakaoProfileResponse(String.valueOf(response.id()), nickname, email);
        } catch (RestClientException e) {
            throw new KakaoApiException("카카오 프로필 조회 실패", e);
        }
    }

    private record KakaoTokenApiResponse(
            @JsonProperty("access_token") String accessToken,
            @JsonProperty("refresh_token") String refreshToken,
            @JsonProperty("expires_in") long expiresIn,
            String scope) {
    }

    private record KakaoProfileApiResponse(Long id, @JsonProperty("kakao_account") KakaoAccountApi kakaoAccount) {
    }

    private record KakaoAccountApi(String email, KakaoProfileApi profile) {
    }

    private record KakaoProfileApi(String nickname) {
    }
}
