package com.workbookly;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class WorkbooklyApplication {

    public static void main(String[] args) {
        SpringApplication.run(WorkbooklyApplication.class, args);
    }
}
