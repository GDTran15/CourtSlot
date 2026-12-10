package com.courtslot.courtslot_backend.user.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Service;

@Component
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(prefix = "app.bootstrap.admin" , name = "enabled" , havingValue = "true")
public class AdminInitializer implements ApplicationRunner {

    @Value("${app.bootstrap.admin.email}")
    private String adminEmail;

    @Value("${app.bootstrap.admin.password}")
    private String adminPassword;

    private final AdminBootstrapService adminBootstrapService;

    @Override
    public void run(ApplicationArguments args) throws Exception {

        log.info("Starting admin bootstrap");

        adminBootstrapService.initializeOwnerUser(adminEmail,adminPassword);

        log.info("Admin bootstrap completed");
    }
}
