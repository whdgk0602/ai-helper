package com.chaenggyeodeurim.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;
    private final String allowedOrigin;

    public WebConfig(AuthInterceptor authInterceptor, @Value("${cors.allowed-origin}") String allowedOrigin) {
        this.authInterceptor = authInterceptor;
        this.allowedOrigin = allowedOrigin;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/**", "/api/logs/*/confirm", "/api/parent-links/**", "/api/health");
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        // 부모님 확인 화면의 폼 전송. 프록시 뒤에서는 같은 서버로 보내도 다른 출처로 판정되므로 출처를
        // 제한하지 않는다 (쿠키를 쓰지 않고 confirmToken으로 보호). 먼저 등록한 경로가 우선한다.
        registry.addMapping("/api/logs/*/confirm")
                .allowedOrigins("*")
                .allowedMethods("GET", "POST");
        registry.addMapping("/api/**")
                .allowedOrigins(allowedOrigin)
                .allowedMethods("GET", "POST", "PATCH", "DELETE")
                .allowedHeaders("*");
    }
}
