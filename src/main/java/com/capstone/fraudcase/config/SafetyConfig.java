package com.capstone.fraudcase.config;

import com.capstone.fraudcase.persistence.CaseChatMessageRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;

/**
 * Enforces out-of-scope controls at startup: financial actions, customer contact and optional human review cannot be
 * enabled. Also applies the case-memory retention policy.
 */
@Configuration
public class SafetyConfig {

    private static final Logger log = LoggerFactory.getLogger(SafetyConfig.class);

    private final CaseChatMessageRepository chatMessages;
    private final CapstoneProperties properties;
    private final Clock clock;

    public SafetyConfig(CapstoneProperties properties, CaseChatMessageRepository chatMessages, Clock clock) {
        if (properties.getSafety().isAllowFinancialActions() || properties.getSafety().isAllowCustomerContact()
                || !properties.isHumanReviewRequired()) {
            throw new IllegalStateException("Out of scope: financial actions, customer contact and skipping human "
                    + "review cannot be enabled in this capstone");
        }
        this.properties = properties;
        this.chatMessages = chatMessages;
        this.clock = clock;
    }

    @Scheduled(cron = "${capstone.memory.retention-cron:0 15 2 * * *}")
    @Transactional
    public void applyMemoryRetention() {
        int removed = chatMessages.deleteOlderThan(clock.instant()
                .minus(Duration.ofDays(properties.getMemory().getRetentionDays())));
        if (removed > 0) {
            log.info("Case memory retention removed {} message(s)", removed);
        }
    }
}
