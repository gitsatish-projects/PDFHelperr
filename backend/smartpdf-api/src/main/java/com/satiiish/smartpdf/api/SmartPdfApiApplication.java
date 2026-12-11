package com.satiiish.smartpdf.api;

import com.satiiish.smartpdf.api.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class SmartPdfApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(SmartPdfApiApplication.class, args);
    }
}
