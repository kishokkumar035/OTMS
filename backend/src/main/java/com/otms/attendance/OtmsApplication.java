package com.otms.attendance;

import com.otms.attendance.repository.EmployeeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.data.mongodb.core.MongoTemplate;

@SpringBootApplication
public class OtmsApplication {

    private static final Logger log = LoggerFactory.getLogger(OtmsApplication.class);

    public static void main(String[] args) {
        SpringApplication.run(OtmsApplication.class, args);
    }

    @Bean
    public CommandLineRunner printDatabaseStatus(
            MongoTemplate mongoTemplate,
            EmployeeRepository employeeRepository) {
        return args -> {
            log.info("==========================================================");
            log.info("   OTMS Admin Backend - Startup Verification");
            log.info("==========================================================");
            try {
                mongoTemplate.executeCommand(new org.bson.Document("ping", 1));
                long empCount = employeeRepository.count();
                log.info("  [OK] Primary datastore connected ({} employees indexed)", empCount);
            } catch (Exception ex) {
                log.warn("  [!!] Primary datastore unreachable during startup");
            }
            log.info("==========================================================");
        };
    }
}
