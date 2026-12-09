package com.whitecat.os;

import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class WhiteCatApplication {

    public static void main(String[] args) {
        // One clock for "today": LocalDate.now() in Java and current_date in PostgreSQL (the JDBC driver sends the
        // JVM zone as the session TimeZone). Due dates therefore roll over at midnight UTC.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(WhiteCatApplication.class, args);
    }
}
