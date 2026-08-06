package com.ffms.resqeats.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Enables Spring's @Scheduled support (e.g. {@code TokensPurgeTask}).
 *
 * <p>Distributed task locking (ShedLock/Redis) was removed — this app is designed
 * to run as a single instance. If you later scale horizontally, reintroduce a
 * lock provider so scheduled jobs don't run on every node.</p>
 */
@Configuration
@EnableScheduling
public class SchedulingConfig {
}
