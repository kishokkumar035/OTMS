package com.otms.employeeportal;

import com.otms.employeeportal.database.OtmsExistingDbService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;

import javax.sql.DataSource;
import java.sql.Connection;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class OtmsEmployeePortalApplication {

    private static final Logger log = LoggerFactory.getLogger(OtmsEmployeePortalApplication.class);

    public static void main(String[] args) {
        SpringApplication.run(OtmsEmployeePortalApplication.class, args);
    }

    @Bean
    public CommandLineRunner printDatabaseStatus(
            DataSource dataSource,
            OtmsExistingDbService existingDbService) {
        return args -> {
            log.info("==========================================================");
            log.info("   OTMS Employee Portal Backend - Startup Check");
            log.info("==========================================================");

            try (Connection conn = dataSource.getConnection()) {
                if (conn.isValid(3)) {
                    log.info("  [OK] Employee relational datastore verified");
                }
            } catch (Exception ex) {
                log.warn("  [!!] Employee relational datastore unavailable at startup");
            }

            if (existingDbService.isExistingDbReachable()) {
                log.info("  [OK] Existing OTMS directory integration active");
            } else {
                log.warn("  [!!] Existing OTMS directory integration unreachable");
            }

            log.info("==========================================================");
        };
    }
}
