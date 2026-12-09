package com.whitecat.os.finance;

import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.finance.FinanceDtos.InvoiceRequest;
import com.whitecat.os.finance.FinanceDtos.InvoiceStatusRequest;
import com.whitecat.os.finance.FinanceDtos.InvoiceView;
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

/** Read: any member (VIEWER+). Create/edit/change status: MEMBER+. Delete: ADMIN+. */
@RestController
@RequestMapping("/api/invoices")
public class InvoiceController {

    private final InvoiceService invoiceService;

    public InvoiceController(InvoiceService invoiceService) {
        this.invoiceService = invoiceService;
    }

    @GetMapping
    public PageResponse<InvoiceView> list(@AuthenticationPrincipal CurrentUser user,
                                          @RequestParam(required = false) String q,
                                          @RequestParam(required = false) InvoiceStatus status,
                                          @RequestParam(required = false) UUID companyId,
                                          @RequestParam(required = false) UUID projectId,
                                          @RequestParam(required = false) Boolean overdue,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "25") int size,
                                          @RequestParam(required = false) String sort,
                                          @RequestParam(required = false) String dir) {
        return invoiceService.list(user.organizationId(), q, status, companyId, projectId, overdue,
                page, size, sort, dir);
    }

    @GetMapping("/{id}")
    public InvoiceView get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return invoiceService.get(user.organizationId(), id);
    }

    @PostMapping
    @PreAuthorize("hasRole('MEMBER')")
    @ResponseStatus(HttpStatus.CREATED)
    public InvoiceView create(@AuthenticationPrincipal CurrentUser user, @Valid @RequestBody InvoiceRequest request) {
        return invoiceService.create(user, request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MEMBER')")
    public InvoiceView update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
                              @Valid @RequestBody InvoiceRequest request) {
        return invoiceService.update(user, id, request);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasRole('MEMBER')")
    public InvoiceView changeStatus(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
                                    @Valid @RequestBody InvoiceStatusRequest request) {
        return invoiceService.changeStatus(user, id, request.status());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        invoiceService.delete(user, id);
    }
}
