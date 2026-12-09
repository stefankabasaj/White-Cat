package com.whitecat.os.project;

import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.project.ProjectDtos.ProjectRequest;
import com.whitecat.os.project.ProjectDtos.ProjectView;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Read: any member (VIEWER+). Create/edit: MEMBER+. Delete: ADMIN+. */
@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;

    public ProjectController(ProjectService projectService) {
        this.projectService = projectService;
    }

    @GetMapping
    public PageResponse<ProjectView> list(@AuthenticationPrincipal CurrentUser user,
                                          @RequestParam(required = false) String q,
                                          @RequestParam(required = false) ProjectStatus status,
                                          @RequestParam(required = false) UUID companyId,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "25") int size,
                                          @RequestParam(required = false) String sort,
                                          @RequestParam(required = false) String dir) {
        return projectService.list(user.organizationId(), q, status, companyId, page, size, sort, dir);
    }

    @GetMapping("/{id}")
    public ProjectView get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return projectService.get(user.organizationId(), id);
    }

    @PostMapping
    @PreAuthorize("hasRole('MEMBER')")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectView create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody ProjectRequest request) {
        return projectService.create(user, request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MEMBER')")
    public ProjectView update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
                              @Valid @RequestBody ProjectRequest request) {
        return projectService.update(user, id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        projectService.delete(user, id);
    }
}
