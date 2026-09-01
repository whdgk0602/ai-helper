package com.chaenggyeodeurim.kakao;

import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

@Component
public class KakaoMessageClient {

    private final RestTemplate restTemplate;
    private final KakaoProperties properties;

    public KakaoMessageClient(RestTemplate restTemplate, KakaoProperties properties) {
        this.restTemplate = restTemplate;
        this.properties = properties;
    }

    public void sendReminder(String accessToken, String medName, String confirmUrl) {
        String templateObject = "{"
                + "\"object_type\":\"text\","
                + "\"text\":\"" + medName + " 복용하셨나요? 아래 버튼을 눌러 확인해주세요.\","
                + "\"link\":{\"web_url\":\"" + confirmUrl + "\",\"mobile_web_url\":\"" + confirmUrl + "\"},"
                + "\"button_title\":\"복용 완료\""
                + "}";

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("template_object", templateObject);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.setBearerAuth(accessToken);
        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);

        try {
            restTemplate.postForEntity(properties.getMessage().getSendUri(), request, String.class);
        } catch (RestClientException e) {
            throw new KakaoApiException("카카오톡 메시지 발송 실패: " + e.getMessage(), e);
        }
    }
}
