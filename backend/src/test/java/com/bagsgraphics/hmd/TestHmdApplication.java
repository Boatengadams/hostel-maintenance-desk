package com.bagsgraphics.hmd;

import org.springframework.boot.SpringApplication;

/** Run the API locally against a throwaway Postgres container: ./mvnw spring-boot:test-run */
public class TestHmdApplication {

    public static void main(String[] args) {
        SpringApplication.from(HmdApplication::main).with(TestcontainersConfiguration.class).run(args);
    }
}
