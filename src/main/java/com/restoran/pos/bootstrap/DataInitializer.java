package com.restoran.pos.bootstrap;

import com.restoran.pos.service.DataSeedService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Uygulama ayağa kalktığında örnek verilerin yüklenmesini tetikler.
 */
@Component
public class DataInitializer implements ApplicationRunner {

    private final DataSeedService dataSeedService;

    private final boolean seedDemoData;

    public DataInitializer(DataSeedService dataSeedService,
                           @Value("${pos.seed.demo-data}") boolean seedDemoData) {
        this.dataSeedService = dataSeedService;
        this.seedDemoData = seedDemoData;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (seedDemoData) {
            dataSeedService.seed();
        }
    }
}
