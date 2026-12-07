package com.qidian.attendance;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class AttendanceCardCheckApplication {

    public static void main(String[] args) {
        SpringApplication.run(AttendanceCardCheckApplication.class, args);
    }
}
