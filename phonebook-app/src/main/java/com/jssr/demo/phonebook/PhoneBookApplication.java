package com.jssr.demo.phonebook;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import com.jssr.spring.EnableJssr;

@SpringBootApplication
@EnableJssr
public class PhoneBookApplication {
    public static void main(String[] args) {
        SpringApplication.run(
          PhoneBookApplication.class,
          args);
    }
}
