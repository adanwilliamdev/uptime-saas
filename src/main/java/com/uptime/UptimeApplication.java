package com.uptime;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.vaadin.flow.component.page.AppShellConfigurator;
import com.vaadin.flow.component.page.Push;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
@Push
public class UptimeApplication implements AppShellConfigurator {

    public static void main(String[] args) {
        SpringApplication.run(UptimeApplication.class, args);
    }
}
