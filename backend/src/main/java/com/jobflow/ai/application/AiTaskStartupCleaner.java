package com.jobflow.ai.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class AiTaskStartupCleaner {

    private static final Logger log = LoggerFactory.getLogger(AiTaskStartupCleaner.class);

    private final AiTaskLifecycle lifecycle;

    public AiTaskStartupCleaner(AiTaskLifecycle lifecycle) {
        this.lifecycle = lifecycle;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void interruptOrphanedTasks() {
        int count = lifecycle.interruptOrphanedTasks();
        if (count > 0) {
            log.warn("Interrupted {} AI tasks left active by a previous run", count);
        }
    }
}
