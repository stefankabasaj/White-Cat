package com.whitecat.os.crm;

import com.whitecat.os.organization.OrganizationCreated;
import java.util.List;
import java.util.UUID;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Gives every new organization the default sales pipeline, inside the creating transaction. */
@Component
public class PipelineBootstrap {

    private final PipelineStageRepository stages;

    public PipelineBootstrap(PipelineStageRepository stages) {
        this.stages = stages;
    }

    @EventListener
    public void onOrganizationCreated(OrganizationCreated event) {
        UUID org = event.organizationId();
        stages.saveAll(List.of(
                new PipelineStage(org, "Lead", 0, StageKind.OPEN, 10),
                new PipelineStage(org, "Qualified", 1, StageKind.OPEN, 25),
                new PipelineStage(org, "Proposal", 2, StageKind.OPEN, 50),
                new PipelineStage(org, "Negotiation", 3, StageKind.OPEN, 75),
                new PipelineStage(org, "Won", 4, StageKind.WON, 100),
                new PipelineStage(org, "Lost", 5, StageKind.LOST, 0)));
    }
}
