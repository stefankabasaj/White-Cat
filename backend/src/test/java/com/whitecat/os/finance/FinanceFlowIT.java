package com.whitecat.os.finance;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.whitecat.os.AbstractIntegrationTest;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FinanceFlowIT extends AbstractIntegrationTest {

    private static Map<String, Object> item(String description, double quantity, double unitPrice) {
        return Map.of("description", description, "quantity", quantity, "unitPrice", unitPrice);
    }

    private Map<String, Object> invoiceBody(String issue, String due, List<Map<String, Object>> items) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("issueDate", issue);
        body.put("dueDate", due);
        body.put("items", items);
        return body;
    }

    private JsonNode createInvoice(Account who, String issue, String due, double quantity, double unitPrice)
            throws Exception {
        return read(call(who, post("/api/invoices"),
                invoiceBody(issue, due, List.of(item("Work", quantity, unitPrice)))).andExpect(status().isCreated()));
    }

    private JsonNode setStatus(Account who, String id, String status) throws Exception {
        return read(call(who, patch("/api/invoices/" + id + "/status"), Map.of("status", status))
                .andExpect(status().isOk()));
    }

    @Test
    void totalsAreComputedFromItemsAndNumbersAreSequentialPerOrganization() throws Exception {
        Account a = register();
        Account b = register();
        String today = LocalDate.now().toString();
        String later = LocalDate.now().plusDays(14).toString();

        JsonNode first = read(call(a, post("/api/invoices"), invoiceBody(today, later,
                List.of(item("Design", 2.5, 100), item("Hosting", 1, 49.99)))).andExpect(status().isCreated()));
        JsonNode second = createInvoice(a, today, later, 1, 10);
        JsonNode otherOrg = createInvoice(b, today, later, 1, 10);

        assertThat(first.get("number").asText()).isEqualTo("INV-0001");
        assertThat(first.get("status").asText()).isEqualTo("DRAFT");
        assertThat(first.get("total").decimalValue()).isEqualByComparingTo("299.99");
        assertThat(first.get("items")).hasSize(2);
        assertThat(second.get("number").asText()).isEqualTo("INV-0002");
        assertThat(otherOrg.get("number").asText()).isEqualTo("INV-0001");
    }

    @Test
    void deletedInvoiceNumbersAreNeverReallocated() throws Exception {
        Account owner = register();
        String today = LocalDate.now().toString();
        JsonNode first = createInvoice(owner, today, today, 1, 10);
        call(owner, delete("/api/invoices/" + first.get("id").asText()), null)
                .andExpect(status().isNoContent());

        JsonNode next = createInvoice(owner, today, today, 1, 10);
        assertThat(first.get("number").asText()).isEqualTo("INV-0001");
        assertThat(next.get("number").asText()).isEqualTo("INV-0002");
    }

    @Test
    void statusWorkflowStampsPaymentAndRejectsInvalidTransitions() throws Exception {
        Account a = register();
        String id = createInvoice(a, LocalDate.now().toString(), LocalDate.now().plusDays(7).toString(), 1, 100)
                .get("id").asText();

        // a draft cannot be marked paid directly
        call(a, patch("/api/invoices/" + id + "/status"), Map.of("status", "PAID"))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_TRANSITION"));

        setStatus(a, id, "SENT");
        JsonNode paid = setStatus(a, id, "PAID");
        assertThat(paid.get("paidAt").isNull()).isFalse();

        JsonNode undone = setStatus(a, id, "SENT");
        assertThat(undone.get("paidAt").isNull()).isTrue();

        setStatus(a, id, "VOID");
        call(a, patch("/api/invoices/" + id + "/status"), Map.of("status", "SENT"))
                .andExpect(status().isConflict());
    }

    @Test
    void sentInvoicesAreLockedAndCannotBeDeleted() throws Exception {
        Account a = register();
        String today = LocalDate.now().toString();
        String id = createInvoice(a, today, LocalDate.now().plusDays(7).toString(), 1, 100).get("id").asText();
        setStatus(a, id, "SENT");

        call(a, put("/api/invoices/" + id), invoiceBody(today, today, List.of(item("Changed", 1, 1))))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVOICE_LOCKED"));
        call(a, delete("/api/invoices/" + id), null)
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVOICE_LOCKED"));

        // back to draft: editable again, and the items are replaced, not appended
        setStatus(a, id, "DRAFT");
        JsonNode edited = read(call(a, put("/api/invoices/" + id), invoiceBody(today, today,
                List.of(item("Only line", 3, 20)))).andExpect(status().isOk()));
        assertThat(edited.get("items")).hasSize(1);
        assertThat(edited.get("total").decimalValue()).isEqualByComparingTo("60.00");

        call(a, delete("/api/invoices/" + id), null).andExpect(status().isNoContent());
        call(a, get("/api/invoices/" + id), null).andExpect(status().isNotFound());
    }

    @Test
    void zeroValueInvoicesCannotBeSent() throws Exception {
        Account a = register();
        String id = createInvoice(a, LocalDate.now().toString(), LocalDate.now().toString(), 1, 0)
                .get("id").asText();
        call(a, patch("/api/invoices/" + id + "/status"), Map.of("status", "SENT"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("EMPTY_INVOICE"));
    }

    @Test
    void overdueIsComputedAndFilterable() throws Exception {
        Account a = register();
        String late = createInvoice(a, "2020-01-01", "2020-01-31", 1, 100).get("id").asText();
        String notDue = createInvoice(a, LocalDate.now().toString(), LocalDate.now().plusDays(30).toString(), 1, 50)
                .get("id").asText();
        createInvoice(a, "2020-01-01", "2020-01-31", 1, 5); // stays a draft: never overdue
        setStatus(a, late, "SENT");
        setStatus(a, notDue, "SENT");

        JsonNode overdue = read(call(a, get("/api/invoices").param("overdue", "true"), null));
        assertThat(overdue.get("totalItems").asInt()).isEqualTo(1);
        assertThat(overdue.at("/items/0/overdue").asBoolean()).isTrue();

        JsonNode summary = read(call(a, get("/api/finance/summary"), null).andExpect(status().isOk()));
        assertThat(summary.get("outstanding").decimalValue()).isEqualByComparingTo("150.00");
        assertThat(summary.get("overdue").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(summary.get("overdueCount").asInt()).isEqualTo(1);
        assertThat(summary.get("months")).hasSize(6);

        JsonNode dashboard = read(call(a, get("/api/dashboard/summary"), null));
        assertThat(dashboard.get("empty").asBoolean()).isFalse();
        assertThat(dashboard.get("signals").toString()).contains("overdue-invoices");
    }

    @Test
    void paymentsAndExpensesFeedTheSummary() throws Exception {
        Account a = register();
        String id = createInvoice(a, LocalDate.now().toString(), LocalDate.now().plusDays(7).toString(), 1, 1000)
                .get("id").asText();
        setStatus(a, id, "SENT");
        setStatus(a, id, "PAID");
        call(a, post("/api/expenses"), Map.of("description", "Hosting", "category", "SOFTWARE",
                "amount", 150.5, "expenseDate", LocalDate.now().toString())).andExpect(status().isCreated());

        call(a, post("/api/expenses"), Map.of("description", "Next month", "category", "SOFTWARE",
                "amount", 50, "expenseDate", LocalDate.now().plusMonths(1).toString())).andExpect(status().isCreated());

        JsonNode summary = read(call(a, get("/api/finance/summary"), null));
        assertThat(summary.get("receivedThisMonth").decimalValue()).isEqualByComparingTo("1000.00");
        assertThat(summary.get("spentThisMonth").decimalValue()).isEqualByComparingTo("150.50");
        assertThat(summary.get("netThisMonth").decimalValue()).isEqualByComparingTo("849.50");
        assertThat(summary.get("outstanding").decimalValue()).isEqualByComparingTo("0");
    }

    @Test
    void expensesAreFilteredValidatedAndEditable() throws Exception {
        Account a = register();
        JsonNode software = read(call(a, post("/api/expenses"), Map.of("description", "Licenses",
                "category", "SOFTWARE", "vendor", "Acme", "amount", 40, "expenseDate", "2026-03-10"))
                .andExpect(status().isCreated()));
        call(a, post("/api/expenses"), Map.of("description", "Flights", "category", "TRAVEL",
                "amount", 300, "expenseDate", "2026-04-02")).andExpect(status().isCreated());

        assertThat(read(call(a, get("/api/expenses").param("category", "TRAVEL"), null)).get("totalItems").asInt())
                .isEqualTo(1);
        assertThat(read(call(a, get("/api/expenses").param("from", "2026-04-01"), null)).get("totalItems").asInt())
                .isEqualTo(1);
        assertThat(read(call(a, get("/api/expenses").param("q", "acme"), null)).get("totalItems").asInt())
                .isEqualTo(1);

        call(a, post("/api/expenses"), Map.of("description", "Free", "category", "OTHER", "amount", 0,
                "expenseDate", "2026-04-02")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.amount").exists());
        call(a, put("/api/expenses/" + software.get("id").asText()), Map.of("description", "Licenses v2",
                "category", "SOFTWARE", "amount", 45, "expenseDate", "2026-03-10")).andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Licenses v2"));
    }

    @Test
    void validationAndReferenceChecks() throws Exception {
        Account a = register();
        Account other = register();
        String foreignCompany = createCompany(other, "Foreign Co", "CLIENT").get("id").asText();
        String today = LocalDate.now().toString();

        call(a, post("/api/invoices"), invoiceBody(today, today, List.of()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors").exists());
        call(a, post("/api/invoices"), invoiceBody(today, "2000-01-01", List.of(item("x", 1, 1))))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_DATES"));
        call(a, post("/api/invoices"), invoiceBody(today, today, List.of(item("x", 0, 1))))
                .andExpect(status().isBadRequest());
        call(a, post("/api/invoices"), invoiceBody(today, today, List.of(item("x", 1, -5))))
                .andExpect(status().isBadRequest());
        Map<String, Object> sneaky = invoiceBody(today, today, List.of(item("x", 1, 1)));
        sneaky.put("companyId", foreignCompany);
        call(a, post("/api/invoices"), sneaky)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_COMPANY"));
    }

    @Test
    void anotherOrganizationCannotSeeOrTouchFinanceData() throws Exception {
        Account a = register();
        Account b = register();
        String today = LocalDate.now().toString();
        String invoiceId = createInvoice(a, today, today, 1, 100).get("id").asText();
        String expenseId = read(call(a, post("/api/expenses"), Map.of("description", "Secret",
                "category", "OTHER", "amount", 10, "expenseDate", today)).andExpect(status().isCreated()))
                .get("id").asText();

        call(b, get("/api/invoices/" + invoiceId), null).andExpect(status().isNotFound());
        call(b, patch("/api/invoices/" + invoiceId + "/status"), Map.of("status", "SENT"))
                .andExpect(status().isNotFound());
        call(b, delete("/api/invoices/" + invoiceId), null).andExpect(status().isNotFound());
        call(b, delete("/api/expenses/" + expenseId), null).andExpect(status().isNotFound());
        assertThat(read(call(b, get("/api/invoices"), null)).get("totalItems").asInt()).isZero();
        assertThat(read(call(b, get("/api/expenses"), null)).get("totalItems").asInt()).isZero();
        assertThat(read(call(b, get("/api/finance/summary"), null)).get("outstanding").decimalValue())
                .isEqualByComparingTo("0");
    }

    @Test
    void viewerReadsButCannotWriteAndOnlyAdminsDelete() throws Exception {
        Account owner = register();
        String today = LocalDate.now().toString();
        String invoiceId = createInvoice(owner, today, today, 1, 100).get("id").asText();
        String viewerEmail = uniqueEmail();
        Account viewer = acceptAsNewUser(invite(owner, viewerEmail, "VIEWER"), viewerEmail);
        String memberEmail = uniqueEmail();
        Account member = acceptAsNewUser(invite(owner, memberEmail, "MEMBER"), memberEmail);

        call(viewer, get("/api/invoices/" + invoiceId), null).andExpect(status().isOk());
        call(viewer, get("/api/finance/summary"), null).andExpect(status().isOk());
        call(viewer, patch("/api/invoices/" + invoiceId + "/status"), Map.of("status", "SENT"))
                .andExpect(status().isForbidden());
        call(viewer, post("/api/expenses"), Map.of("description", "x", "category", "OTHER", "amount", 1,
                "expenseDate", today)).andExpect(status().isForbidden());

        call(member, patch("/api/invoices/" + invoiceId + "/status"), Map.of("status", "SENT"))
                .andExpect(status().isOk());
        setStatus(member, invoiceId, "DRAFT");
        call(member, delete("/api/invoices/" + invoiceId), null).andExpect(status().isForbidden());
    }

    @Test
    void exampleDataIncludesInvoicesAndExpensesAndRemovalClearsThem() throws Exception {
        Account a = register();

        call(a, post("/api/demo-data"), null).andExpect(status().isCreated());
        JsonNode invoices = read(call(a, get("/api/invoices"), null));
        assertThat(invoices.get("totalItems").asInt()).isEqualTo(5);
        assertThat(invoices.at("/items/0/demo").asBoolean()).isTrue();
        assertThat(read(call(a, get("/api/expenses"), null)).get("totalItems").asInt()).isEqualTo(6);
        assertThat(read(call(a, get("/api/finance/summary"), null)).get("overdueCount").asInt()).isEqualTo(1);

        call(a, delete("/api/demo-data"), null).andExpect(status().isOk());
        assertThat(read(call(a, get("/api/invoices"), null)).get("totalItems").asInt()).isZero();
        assertThat(read(call(a, get("/api/expenses"), null)).get("totalItems").asInt()).isZero();
    }
}
