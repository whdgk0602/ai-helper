package com.chaenggyeodeurim.kakao;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class KakaoMessageClientTest {

    private KakaoProperties properties() {
        KakaoProperties properties = new KakaoProperties();
        properties.getMessage().setSendUri("http://kakao-test.invalid/v2/api/talk/memo/default/send");
        return properties;
    }

    @Test
    void sendReminder_postsWithBearerTokenAndTemplateObject() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoMessageClient client = new KakaoMessageClient(restTemplate, properties());

        server.expect(requestTo("http://kakao-test.invalid/v2/api/talk/memo/default/send"))
                .andExpect(method(POST))
                .andExpect(header("Authorization", "Bearer acc-1"))
                .andRespond(withSuccess("{\"result_code\":0}", MediaType.APPLICATION_JSON));

        client.sendReminder("acc-1", "혈압약 드실 시간이에요.", "http://localhost:8080/api/logs/1/confirm?token=abc");

        server.verify();
    }

    @Test
    void sendReminder_wrapsHttpErrorAsKakaoApiException() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoMessageClient client = new KakaoMessageClient(restTemplate, properties());

        server.expect(requestTo("http://kakao-test.invalid/v2/api/talk/memo/default/send"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.sendReminder("acc-1", "혈압약 드실 시간이에요.", "http://localhost:8080/api/logs/1/confirm?token=abc"))
                .isInstanceOf(KakaoApiException.class);
    }

    @Test
    void sendReminder_withNonZeroResultCodeThrowsEvenOnHttp200() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoMessageClient client = new KakaoMessageClient(restTemplate, properties());

        // Kakao answers 200 but did not deliver the message.
        server.expect(requestTo("http://kakao-test.invalid/v2/api/talk/memo/default/send"))
                .andExpect(method(POST))
                .andRespond(withSuccess("{\"result_code\":-1}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.sendReminder("acc-1", "혈압약 드실 시간이에요.", "http://localhost:8080/api/logs/1/confirm?token=abc"))
                .isInstanceOf(KakaoApiException.class)
                .hasMessageContaining("result_code=-1");

        server.verify();
    }

    @Test
    void sendReminder_handlesSpecialCharactersInMedicationName() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoMessageClient client = new KakaoMessageClient(restTemplate, properties());

        server.expect(requestTo("http://kakao-test.invalid/v2/api/talk/memo/default/send"))
                .andExpect(method(POST))
                .andExpect(header("Authorization", "Bearer acc-1"))
                .andRespond(withSuccess("{\"result_code\":0}", MediaType.APPLICATION_JSON));

        // medName with quotes - would break string concatenation
        client.sendReminder("acc-1", "메트포르민 500\"mg", "http://localhost:8080/api/logs/1/confirm?token=abc");

        server.verify();
    }

    @Test
    void sendReminder_templateObjectUsesButtonsArrayNotButtonTitle() throws IOException {
        // Kakao's "text" default template ignores the unsupported "button_title" field and
        // silently delivers a button-less message; a clickable button requires the "buttons" array.
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoMessageClient client = new KakaoMessageClient(restTemplate, properties());
        ObjectMapper objectMapper = new ObjectMapper();

        server.expect(requestTo("http://kakao-test.invalid/v2/api/talk/memo/default/send"))
                .andExpect(method(POST))
                .andExpect(request -> {
                    String body = ((org.springframework.mock.http.client.MockClientHttpRequest) request).getBodyAsString();
                    String encodedTemplate = body.substring(body.indexOf("template_object=") + "template_object=".length());
                    String templateJson = URLDecoder.decode(encodedTemplate, StandardCharsets.UTF_8);
                    JsonNode templateObject = objectMapper.readTree(templateJson);

                    assertThat(templateObject.has("button_title")).isFalse();
                    JsonNode buttons = templateObject.get("buttons");
                    assertThat(buttons).isNotNull();
                    assertThat(buttons.get(0).get("title").asText()).isEqualTo("약 먹었어요");
                    assertThat(templateObject.get("text").asText())
                            .isEqualTo("혈압약 드실 시간이에요.");
                    // 본문을 누르는 것만으로 복용 완료가 되지 않도록 본문 링크는 따로 구분한다
                    assertThat(templateObject.get("link").get("mobile_web_url").asText())
                            .isEqualTo("http://localhost:8080/api/logs/1/confirm?token=abc&from=message");
                    assertThat(buttons.get(0).get("link").get("web_url").asText())
                            .isEqualTo("http://localhost:8080/api/logs/1/confirm?token=abc");
                })
                .andRespond(withSuccess("{\"result_code\":0}", MediaType.APPLICATION_JSON));

        client.sendReminder("acc-1", "혈압약 드실 시간이에요.", "http://localhost:8080/api/logs/1/confirm?token=abc");

        server.verify();
    }
}
