package com.rikkei.express.tool;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.rikkei.express")
public class CustomToolApplication {

    public static void main(String[] args) {
        SpringApplication.run(CustomToolApplication.class, args);
    }
}