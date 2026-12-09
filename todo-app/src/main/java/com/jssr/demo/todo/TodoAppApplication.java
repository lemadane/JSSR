package com.jssr.demo.todo;

import com.jssr.spring.EnableJssr;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@EnableJssr
public class TodoAppApplication {

   public static void main(String[] args) {
      SpringApplication.run(
            TodoAppApplication.class,
            args);
   }
}
