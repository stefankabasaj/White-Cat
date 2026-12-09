package com.whitecat.os.crm;

import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.common.PageResponse;
import com.whitecat.os.crm.CrmDtos.CompanyRequest;
import com.whitecat.os.crm.CrmDtos.CompanyView;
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
@RequestMapping("/api/crm/companies")
public class CompanyController {

    private final CompanyService companyService;

    public CompanyController(CompanyService companyService) {
        this.companyService = companyService;
    }

    @GetMapping
    public PageResponse<CompanyView> list(@AuthenticationPrincipal CurrentUser user,
                                          @RequestParam(required = false) String q,
                                          @RequestParam(required = false) CompanyType type,
                                          @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "25") int size,
                                          @RequestParam(required = false) String sort,
                                          @RequestParam(required = false) String dir) {
        return companyService.list(user.organizationId(), q, type, page, size, sort, dir);
    }

    @GetMapping("/{id}")
    public CompanyView get(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        return companyService.get(user.organizationId(), id);
    }

    @PostMapping
    @PreAuthorize("hasRole('MEMBER')")
    @ResponseStatus(HttpStatus.CREATED)
    public CompanyView create(@AuthenticationPrincipal CurrentUser user,
                              @Valid @RequestBody CompanyRequest request) {
        return companyService.create(user, request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('MEMBER')")
    public CompanyView update(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id,
                              @Valid @RequestBody CompanyRequest request) {
        return companyService.update(user, id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal CurrentUser user, @PathVariable UUID id) {
        companyService.delete(user, id);
    }
}
