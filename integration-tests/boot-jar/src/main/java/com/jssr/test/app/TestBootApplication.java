package com.jssr.test.app;

import com.jssr.spring.EnableJssr;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnableJssr
public class TestBootApplication {
    public static void main(String[] args) {
        SpringApplication.run(TestBootApplication.class, args);
    }
}
