package com.autobookkeeper.demo;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Creates the read-only demo account and its synthetic ledger at startup when
 * {@code autobookkeeper.demo.enabled=true}. No-op otherwise.
 */
@Component
public class DemoAccountInitializer implements ApplicationRunner {

    private final DemoAccountService demoAccountService;

    public DemoAccountInitializer(DemoAccountService demoAccountService) {
        this.demoAccountService = demoAccountService;
    }

    @Override
    public void run(ApplicationArguments args) {
        demoAccountService.ensureInitialized();
    }
}
