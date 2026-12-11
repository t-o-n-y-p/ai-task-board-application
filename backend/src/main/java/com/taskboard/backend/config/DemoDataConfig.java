package com.taskboard.backend.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/** Binds the {@link DemoDataProperties} used by the demo data seeding on the first start. */
@Configuration
@EnableConfigurationProperties(DemoDataProperties.class)
public class DemoDataConfig {}
