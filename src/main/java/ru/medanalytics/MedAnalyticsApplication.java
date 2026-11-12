package ru.medanalytics;

import org.apache.logging.log4j.LogManager;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class MedAnalyticsApplication {

    public static void main(String[] args) {
        try {
            SpringApplication.run(MedAnalyticsApplication.class, args);
        } catch (RuntimeException ex) {
            LogManager.getLogger(MedAnalyticsApplication.class)
                    .fatal("Application startup failed", ex);
            throw ex;
        }
    }
}