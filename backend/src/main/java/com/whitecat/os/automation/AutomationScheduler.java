package com.whitecat.os.automation;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Runs every enabled rule periodically. Disable with app.automations.scheduler-enabled=false (tests do). */
@Component
@ConditionalOnProperty(name = "app.automations.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class AutomationScheduler {

    private static final Logger log = LoggerFactory.getLogger(AutomationScheduler.class);

    private final AutomationEngine engine;

    public AutomationScheduler(AutomationEngine engine) {
        this.engine = engine;
    }

    @Scheduled(initialDelayString = "${app.automations.initial-delay:PT2M}",
            fixedDelayString = "${app.automations.interval:PT1H}")
    public void runAll() {
        try {
            var result = engine.run(null);
            if (result.tasksCreated() > 0) {
                log.info("Automations created {} task(s) from {} rule(s)", result.tasksCreated(), result.rulesChecked());
            }
        } catch (RuntimeException e) {
            log.error("Automation run failed", e);
        }
    }
}
