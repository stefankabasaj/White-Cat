package com.whitecat.os.crm;

import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.crm.CrmDtos.StageView;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/crm/pipeline")
public class PipelineController {

    private final PipelineStageRepository stages;

    public PipelineController(PipelineStageRepository stages) {
        this.stages = stages;
    }

    /** Stages are fixed per organization for now; editing the pipeline is a planned feature. */
    @GetMapping("/stages")
    public List<StageView> stages(@AuthenticationPrincipal CurrentUser user) {
        return stages.findByOrganizationIdOrderByPositionAsc(user.organizationId()).stream()
                .map(StageView::from).toList();
    }
}
