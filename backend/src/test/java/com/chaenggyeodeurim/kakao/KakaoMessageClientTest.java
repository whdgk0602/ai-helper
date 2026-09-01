package com.chaenggyeodeurim.kakao;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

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

        client.sendReminder("acc-1", "혈압약", "http://localhost:8080/api/logs/1/confirm?token=abc");

        server.verify();
    }

    @Test
    void sendReminder_wrapsHttpErrorAsKakaoApiException() {
        RestTemplate restTemplate = new RestTemplate();
        MockRestServiceServer server = MockRestServiceServer.bindTo(restTemplate).build();
        KakaoMessageClient client = new KakaoMessageClient(restTemplate, properties());

        server.expect(requestTo("http://kakao-test.invalid/v2/api/talk/memo/default/send"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.sendReminder("acc-1", "혈압약", "http://localhost:8080/api/logs/1/confirm?token=abc"))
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

        assertThatThrownBy(() -> client.sendReminder("acc-1", "혈압약", "http://localhost:8080/api/logs/1/confirm?token=abc"))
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
}
