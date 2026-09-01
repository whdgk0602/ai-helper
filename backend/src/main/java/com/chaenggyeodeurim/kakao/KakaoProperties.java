package com.chaenggyeodeurim.kakao;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "kakao")
public class KakaoProperties {

    private String restApiKey;
    private String confirmBaseUrl;
    private final Oauth oauth = new Oauth();
    private final Message message = new Message();

    public String getRestApiKey() {
        return restApiKey;
    }

    public void setRestApiKey(String restApiKey) {
        this.restApiKey = restApiKey;
    }

    public String getConfirmBaseUrl() {
        return confirmBaseUrl;
    }

    public void setConfirmBaseUrl(String confirmBaseUrl) {
        this.confirmBaseUrl = confirmBaseUrl;
    }

    public Oauth getOauth() {
        return oauth;
    }

    public Message getMessage() {
        return message;
    }

    public static class Oauth {
        private String tokenUri;
        private String profileUri;

        public String getTokenUri() {
            return tokenUri;
        }

        public void setTokenUri(String tokenUri) {
            this.tokenUri = tokenUri;
        }

        public String getProfileUri() {
            return profileUri;
        }

        public void setProfileUri(String profileUri) {
            this.profileUri = profileUri;
        }
    }

    public static class Message {
        private String sendUri;

        public String getSendUri() {
            return sendUri;
        }

        public void setSendUri(String sendUri) {
            this.sendUri = sendUri;
        }
    }
}
