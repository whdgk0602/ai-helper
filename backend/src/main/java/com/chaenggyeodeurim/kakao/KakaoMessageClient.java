package com.chaenggyeodeurim.kakao;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final Logger log = LoggerFactory.getLogger(KakaoMessageClient.class);

    private final RestTemplate restTemplate;
    private final KakaoProperties properties;
    private final ObjectMapper objectMapper;

    public KakaoMessageClient(RestTemplate restTemplate, KakaoProperties properties) {
        this.restTemplate = restTemplate;
        this.properties = properties;
        this.objectMapper = new ObjectMapper();
    }

    public void sendReminder(String accessToken, String medName, String confirmUrl) {
        String templateObjectJson;
        try {
            ObjectNode templateObject = objectMapper.createObjectNode();
            templateObject.put("object_type", "text");
            templateObject.put("text", medName + " 복용하셨나요? 아래 버튼을 눌러 확인해주세요.");
            ObjectNode link = templateObject.putObject("link");
            link.put("web_url", confirmUrl);
            link.put("mobile_web_url", confirmUrl);
            ObjectNode button = templateObject.putArray("buttons").addObject();
            button.put("title", "복용 완료");
            ObjectNode buttonLink = button.putObject("link");
            buttonLink.put("web_url", confirmUrl);
            buttonLink.put("mobile_web_url", confirmUrl);
            templateObjectJson = objectMapper.writeValueAsString(templateObject);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new KakaoApiException("카카오 메시지 템플릿 생성 실패", e);
        }

        MultiValueMap<String, String> body = new LinkedMultiValueMap<>();
        body.add("template_object", templateObjectJson);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
        headers.setBearerAuth(accessToken);
        HttpEntity<MultiValueMap<String, String>> request = new HttpEntity<>(body, headers);

        log.info("Kakao send template_object: {}", templateObjectJson);

        String responseBody;
        try {
            responseBody = restTemplate.postForEntity(properties.getMessage().getSendUri(), request, String.class).getBody();
        } catch (RestClientException e) {
            throw new KakaoApiException("카카오톡 메시지 발송 실패", e);
        }

        log.info("Kakao send response: {}", responseBody);

        verifyResultCode(responseBody);
    }

    /**
     * Kakao answers HTTP 200 even when it did not deliver the message — the real outcome is
     * the body's result_code, which is 0 only on success.
     */
    private void verifyResultCode(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return;
        }
        KakaoSendApiResponse response;
        try {
            response = objectMapper.readValue(responseBody, KakaoSendApiResponse.class);
        } catch (com.fasterxml.jackson.core.JsonProcessingException e) {
            throw new KakaoApiException("카카오톡 메시지 발송 응답 해석 실패", e);
        }
        if (response.resultCode() != 0) {
            throw new KakaoApiException("카카오톡 메시지 발송 실패 (result_code=" + response.resultCode() + ")");
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record KakaoSendApiResponse(@JsonProperty("result_code") int resultCode) {
    }
}
