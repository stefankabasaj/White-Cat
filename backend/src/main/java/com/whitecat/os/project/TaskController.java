package com.whitecat.os.project;

import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.project.ProjectDtos.MoveTaskRequest;
import com.whitecat.os.project.ProjectDtos.TaskRequest;
import com.whitecat.os.project.ProjectDtos.TaskView;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Read: any member (VIEWER+). Create/edit/move: MEMBER+. Delete: ADMIN+. */
@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService taskService;

    public TaskController(TaskService taskService) {
        this.taskService = taskService;
    }

    @GetMapping
    public PageResponse<TaskView> list(@AuthenticationPrincipal CurrentUser user,
                                       @RequestParam(required = false) String q,
                                       @RequestParam(required = false) UUID projectId,
                                       @RequestParam(required = false) TaskStatus status,
                                       @RequestParam(required = false) TaskPriority priority,
                                       @RequestParam(required = false) UUID assigneeId,
                                       @RequestParam(defaultValue = "0") int page,
                                       @RequestParam(defaultValue = "25") int size,
                                       @RequestParam(required = false) String sort,
                                       @RequestParam(required = false) String dir) {
        return taskService.list(user.organizationId(), q, projectId, status, priority, assigneeId,
                page, size, sort, dir);
    }

    @PostMapping
    @PreAuthorize("hasRole('MEMBER')")
    @ResponseStatus(HttpStatus.CREATED)
    public TaskView create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody TaskRequest request) {
        return taskService.create(user, request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MEMBER')")
    public TaskView update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
                           @Valid @RequestBody TaskRequest request) {
        return taskService.update(user, id, request);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('MEMBER')")
    public TaskView move(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
                         @Valid @RequestBody MoveTaskRequest request) {
        return taskService.moveToStatus(user, id, request.status());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        taskService.delete(user, id);
    }
}
