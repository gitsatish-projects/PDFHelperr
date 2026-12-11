package com.satiiish.smartpdf.api.controller;

import com.satiiish.smartpdf.api.dto.AppConfigResponse;
import com.satiiish.smartpdf.api.service.ConfigService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/config")
public class ConfigController {

    private final ConfigService configService;

    public ConfigController(ConfigService configService) {
        this.configService = configService;
    }

    @GetMapping
    public ResponseEntity<AppConfigResponse> getConfig(
            @RequestParam(required = false) String packageName
    ) {
        return ResponseEntity.ok(configService.getConfig(packageName));
    }
}
