package com.aspso.mvp;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;

import com.aspso.mvp.auth.entity.User;
import com.aspso.mvp.auth.repository.UserRepository;
import com.aspso.mvp.auth.service.JwtService;

@SpringBootApplication
public class AspsoMvpApplication {

    public static void main(String[] args) {
        SpringApplication.run(AspsoMvpApplication.class, args);
    }

    @Bean
    CommandLineRunner init(JwtService jwtService,
                           @org.springframework.beans.factory.annotation.Value("${teacher.dev-login:}") String devLogin,
                           @org.springframework.beans.factory.annotation.Value("${teacher.dev-password-hash:}") String devPasswordHash) {
        return args -> {
            if (devLogin != null && !devLogin.isBlank() && devPasswordHash != null && !devPasswordHash.isBlank()) {
                jwtService.ensureDevTeacher(devLogin, devPasswordHash);
            }
        };
    }
}
