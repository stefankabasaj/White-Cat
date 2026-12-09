package com.whitecat.os.finance;

import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.finance.FinanceDtos.ExpenseRequest;
import com.whitecat.os.finance.FinanceDtos.ExpenseView;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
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
@RequestMapping("/api/expenses")
public class ExpenseController {

    private final ExpenseService expenseService;

    public ExpenseController(ExpenseService expenseService) {
        this.expenseService = expenseService;
    }

    @GetMapping
    public PageResponse<ExpenseView> list(@AuthenticationPrincipal CurrentUser user,
                                          @RequestParam(required = false) String q,
                                          @RequestParam(required = false) ExpenseCategory category,
                                          @RequestParam(required = false) UUID projectId,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "25") int size,
                                          @RequestParam(required = false) String sort,
                                          @RequestParam(required = false) String dir) {
        return expenseService.list(user.organizationId(), q, category, projectId, from, to, page, size, sort, dir);
    }

    @PostMapping
    @PreAuthorize("hasRole('MEMBER')")
    @ResponseStatus(HttpStatus.CREATED)
    public ExpenseView create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody ExpenseRequest request) {
        return expenseService.create(user, request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MEMBER')")
    public ExpenseView update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
                              @Valid @RequestBody ExpenseRequest request) {
        return expenseService.update(user, id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        expenseService.delete(user, id);
    }
}
