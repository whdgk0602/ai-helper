package com.chaenggyeodeurim;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableScheduling
@SpringBootApplication
public class ChaenggyeodeurimApplication {
    public static void main(String[] args) {
        SpringApplication.run(ChaenggyeodeurimApplication.class, args);
    }
}
