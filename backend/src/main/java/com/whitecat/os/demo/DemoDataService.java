package com.whitecat.os.demo;

import com.whitecat.os.audit.AuditService;
import com.whitecat.os.common.ApiException;
import com.whitecat.os.common.CurrentUser;
import com.whitecat.os.crm.Company;
import com.whitecat.os.crm.CompanyRepository;
import com.whitecat.os.crm.CompanyType;
import com.whitecat.os.crm.Contact;
import com.whitecat.os.crm.ContactRepository;
import com.whitecat.os.crm.Deal;
import com.whitecat.os.crm.DealRepository;
import com.whitecat.os.crm.PipelineStage;
import com.whitecat.os.crm.PipelineStageRepository;
import com.whitecat.os.crm.StageKind;
import com.whitecat.os.finance.Expense;
import com.whitecat.os.finance.ExpenseCategory;
import com.whitecat.os.finance.ExpenseRepository;
import com.whitecat.os.finance.Invoice;
import com.whitecat.os.finance.InvoiceItem;
import com.whitecat.os.finance.InvoiceItemRepository;
import com.whitecat.os.finance.InvoiceRepository;
import com.whitecat.os.finance.InvoiceStatus;
import com.whitecat.os.project.Project;
import com.whitecat.os.project.ProjectRepository;
import com.whitecat.os.project.ProjectStatus;
import com.whitecat.os.project.Task;
import com.whitecat.os.project.TaskPriority;
import com.whitecat.os.project.TaskRepository;
import com.whitecat.os.project.TaskStatus;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads clearly-flagged EXAMPLE data (demo = true on every row, shown with an "Example" badge in the
 * UI) so a new organization can explore the product. It is explicit (never automatic), reversible,
 * and removes only rows it created. All company names are fictional.
 */
@Service
public class DemoDataService {

    public record DemoStatus(boolean loaded, long companies) {
    }

    private record CompanySeed(String name, CompanyType type, String industry, String website) {
    }

    private record ContactSeed(String company, String first, String last, String title) {
    }

    /** daysAhead: expected close offset for open deals; daysAgo: closed offset for won/lost deals. */
    private record DealSeed(String title, String company, String stage, int amount, int daysAhead, int daysAgo) {
    }

    private record ProjectSeed(String name, String company, ProjectStatus status, int startDaysAgo, int dueInDays,
                               int budget, List<TaskSeed> tasks) {
    }

    /** dueInDays is relative to today (negative = overdue). */
    private record TaskSeed(String title, TaskStatus status, TaskPriority priority, int dueInDays) {
    }

    private record LineSeed(String description, int quantity, int unitPrice) {
    }

    /** issuedDaysAgo/dueInDays are relative to today; paidDaysAgo only applies to PAID invoices. */
    private record InvoiceSeed(String company, String project, InvoiceStatus status, int issuedDaysAgo,
                               int dueInDays, int paidDaysAgo, List<LineSeed> lines) {
    }

    private record ExpenseSeed(String description, ExpenseCategory category, String vendor, int amount,
                               int daysAgo, String project) {
    }

    private static final List<InvoiceSeed> INVOICES = List.of(
            new InvoiceSeed("Northwind Labs", "Platform rebuild", InvoiceStatus.SENT, 40, -10, 0, List.of(
                    new LineSeed("Architecture and planning", 1, 12000), new LineSeed("Engineering hours", 80, 150))),
            new InvoiceSeed("Lumen Health Partners", "API integration", InvoiceStatus.PAID, 30, 0, 12, List.of(
                    new LineSeed("Milestone 1: data mapping", 1, 13500))),
            new InvoiceSeed("Lumen Health Partners", "API integration", InvoiceStatus.SENT, 5, 25, 0, List.of(
                    new LineSeed("Milestone 2: sync service", 1, 13500))),
            new InvoiceSeed("Quarry Street Studio", "Brand site", InvoiceStatus.PAID, 60, -30, 40, List.of(
                    new LineSeed("Brand site design and build", 1, 14000))),
            new InvoiceSeed("Northwind Labs", "Platform rebuild", InvoiceStatus.DRAFT, 0, 30, 0, List.of(
                    new LineSeed("Engineering hours, phase 2", 40, 150))));

    private static final List<ExpenseSeed> EXPENSES = List.of(
            new ExpenseSeed("Cloud hosting", ExpenseCategory.SOFTWARE, "Example Cloud Inc.", 840, 3, null),
            new ExpenseSeed("Design contractor", ExpenseCategory.CONTRACTORS, "Quarry Street Studio", 3200, 18, "Brand site"),
            new ExpenseSeed("Team laptops", ExpenseCategory.HARDWARE, "Example Hardware Co.", 2400, 35, null),
            new ExpenseSeed("Conference travel", ExpenseCategory.TRAVEL, "Example Airlines", 950, 50, null),
            new ExpenseSeed("Issue tracker licenses", ExpenseCategory.SOFTWARE, "Example Tools Ltd.", 310, 8, "Platform rebuild"),
            new ExpenseSeed("Launch campaign", ExpenseCategory.MARKETING, "Example Ads", 1500, 70, null));

    private static final List<ProjectSeed> PROJECTS = List.of(
            new ProjectSeed("Platform rebuild", "Northwind Labs", ProjectStatus.ACTIVE, 30, 60, 48000, List.of(
                    new TaskSeed("Architecture review", TaskStatus.DONE, TaskPriority.HIGH, -20),
                    new TaskSeed("Set up CI pipeline", TaskStatus.DONE, TaskPriority.MEDIUM, -14),
                    new TaskSeed("Migrate authentication", TaskStatus.IN_PROGRESS, TaskPriority.HIGH, 5),
                    new TaskSeed("Rebuild billing screens", TaskStatus.IN_REVIEW, TaskPriority.MEDIUM, 2),
                    new TaskSeed("Load testing", TaskStatus.TODO, TaskPriority.MEDIUM, 25),
                    new TaskSeed("Update runbooks", TaskStatus.TODO, TaskPriority.LOW, -2))),
            new ProjectSeed("API integration", "Lumen Health Partners", ProjectStatus.ACTIVE, 14, 30, 27000, List.of(
                    new TaskSeed("Map data fields", TaskStatus.DONE, TaskPriority.MEDIUM, -7),
                    new TaskSeed("Build sync service", TaskStatus.IN_PROGRESS, TaskPriority.HIGH, 9),
                    new TaskSeed("Error handling and retries", TaskStatus.TODO, TaskPriority.HIGH, 14))),
            new ProjectSeed("Brand site", "Quarry Street Studio", ProjectStatus.COMPLETED, 90, -30, 14000, List.of(
                    new TaskSeed("Design handoff", TaskStatus.DONE, TaskPriority.MEDIUM, -60),
                    new TaskSeed("Launch", TaskStatus.DONE, TaskPriority.HIGH, -35))));

    private static final List<CompanySeed> COMPANIES = List.of(
            new CompanySeed("Northwind Labs", CompanyType.CLIENT, "Software", "northwind-labs.example"),
            new CompanySeed("Harbor & Pine Logistics", CompanyType.CLIENT, "Logistics", "harborpine.example"),
            new CompanySeed("Lumen Health Partners", CompanyType.CLIENT, "Healthcare", "lumenhealth.example"),
            new CompanySeed("Cobalt Financial", CompanyType.CLIENT, "Finance", "cobaltfin.example"),
            new CompanySeed("Atlas Retail Group", CompanyType.PROSPECT, "Retail", "atlasretail.example"),
            new CompanySeed("Verdant Energy Co.", CompanyType.PROSPECT, "Energy", "verdantenergy.example"),
            new CompanySeed("Brightline Media", CompanyType.PROSPECT, "Media", "brightline.example"),
            new CompanySeed("Meridian Education", CompanyType.PROSPECT, "Education", "meridianedu.example"),
            new CompanySeed("Quarry Street Studio", CompanyType.PARTNER, "Design", "quarrystreet.example"),
            new CompanySeed("Tidewater Foods", CompanyType.INACTIVE, "Food & Beverage", "tidewaterfoods.example"));

    private static final List<ContactSeed> CONTACTS = List.of(
            new ContactSeed("Northwind Labs", "Maya", "Okafor", "CTO"),
            new ContactSeed("Northwind Labs", "Daniel", "Reyes", "Product Lead"),
            new ContactSeed("Harbor & Pine Logistics", "Elena", "Petrov", "Head of Operations"),
            new ContactSeed("Lumen Health Partners", "Samuel", "Ibrahim", "IT Director"),
            new ContactSeed("Lumen Health Partners", "Priya", "Nair", "Procurement Manager"),
            new ContactSeed("Cobalt Financial", "Thomas", "Lindqvist", "CISO"),
            new ContactSeed("Atlas Retail Group", "Grace", "Whitfield", "VP Digital"),
            new ContactSeed("Verdant Energy Co.", "Marcus", "Duarte", "Engineering Manager"),
            new ContactSeed("Brightline Media", "Sofia", "Marchetti", "Marketing Director"),
            new ContactSeed("Meridian Education", "Noah", "Abernathy", "Operations Lead"),
            new ContactSeed("Quarry Street Studio", "Lena", "Hoffmann", "Founder"),
            new ContactSeed("Tidewater Foods", "Omar", "Haddad", "Managing Director"));

    private static final List<DealSeed> DEALS = List.of(
            new DealSeed("Platform rebuild", "Northwind Labs", "Proposal", 48000, 21, 0),
            new DealSeed("Data pipeline audit", "Harbor & Pine Logistics", "Qualified", 12500, 30, 0),
            new DealSeed("Mobile app MVP", "Atlas Retail Group", "Lead", 36000, 60, 0),
            new DealSeed("Security assessment", "Cobalt Financial", "Negotiation", 22000, 5, 0),
            new DealSeed("Cloud migration", "Lumen Health Partners", "Proposal", 64000, 35, 0),
            new DealSeed("Analytics dashboard", "Brightline Media", "Qualified", 18000, 45, 0),
            new DealSeed("Support retainer", "Verdant Energy Co.", "Lead", 9000, 50, 0),
            new DealSeed("Website refresh", "Meridian Education", "Negotiation", 15000, -6, 0),
            new DealSeed("Discovery workshop", "Northwind Labs", "Won", 8500, 0, 12),
            new DealSeed("API integration", "Lumen Health Partners", "Won", 27000, 0, 20),
            new DealSeed("Brand site", "Quarry Street Studio", "Won", 14000, 0, 45),
            new DealSeed("Infrastructure review", "Cobalt Financial", "Won", 19500, 0, 75),
            new DealSeed("CRM implementation", "Harbor & Pine Logistics", "Won", 31000, 0, 110),
            new DealSeed("Pilot project", "Northwind Labs", "Won", 11000, 0, 140),
            new DealSeed("Legacy rewrite", "Tidewater Foods", "Lost", 40000, 0, 30),
            new DealSeed("Ops tooling", "Atlas Retail Group", "Lost", 12000, 0, 50));

    private final CompanyRepository companies;
    private final ContactRepository contacts;
    private final DealRepository deals;
    private final PipelineStageRepository stages;
    private final ProjectRepository projects;
    private final TaskRepository tasks;
    private final InvoiceRepository invoices;
    private final InvoiceItemRepository invoiceItems;
    private final ExpenseRepository expenses;
    private final AuditService audit;

    public DemoDataService(CompanyRepository companies, ContactRepository contacts, DealRepository deals,
                           PipelineStageRepository stages, ProjectRepository projects, TaskRepository tasks,
                           InvoiceRepository invoices, InvoiceItemRepository invoiceItems,
                           ExpenseRepository expenses, AuditService audit) {
        this.companies = companies;
        this.contacts = contacts;
        this.deals = deals;
        this.stages = stages;
        this.projects = projects;
        this.tasks = tasks;
        this.invoices = invoices;
        this.invoiceItems = invoiceItems;
        this.expenses = expenses;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public DemoStatus status(UUID organizationId) {
        long count = companies.countByOrganizationIdAndDemoTrue(organizationId);
        return new DemoStatus(count > 0, count);
    }

    @Transactional
    public DemoStatus load(CurrentUser actor) {
        UUID org = actor.organizationId();
        if (companies.countByOrganizationIdAndDemoTrue(org) > 0) {
            throw ApiException.conflict("DEMO_ALREADY_LOADED", "Example data is already loaded");
        }
        List<PipelineStage> ordered = stages.findByOrganizationIdOrderByPositionAsc(org);
        Map<String, PipelineStage> stageByName = new HashMap<>();
        for (PipelineStage s : ordered) {
            stageByName.put(s.getName(), s);
        }
        PipelineStage fallbackOpen = firstOfKind(ordered, StageKind.OPEN);
        PipelineStage won = firstOfKind(ordered, StageKind.WON);
        PipelineStage lost = firstOfKind(ordered, StageKind.LOST);

        Map<String, Company> companyByName = new HashMap<>();
        for (CompanySeed seed : COMPANIES) {
            Company company = new Company(org, actor.userId(), true);
            company.apply(seed.name(), seed.type(), "https://" + seed.website(), seed.industry(), null, null,
                    "Example data: this is a fictional company.");
            companyByName.put(seed.name(), companies.save(company));
        }

        Map<String, Contact> firstContact = new HashMap<>();
        for (ContactSeed seed : CONTACTS) {
            Company company = companyByName.get(seed.company());
            Contact contact = new Contact(org, actor.userId(), true);
            String email = (seed.first() + "." + seed.last()).toLowerCase(Locale.ROOT).replace(" ", "") + "@"
                    + company.getWebsite().replace("https://", "");
            contact.apply(company.getId(), seed.first(), seed.last(), email, null, seed.title(),
                    "Example data: this is a fictional contact.");
            firstContact.putIfAbsent(seed.company(), contacts.save(contact));
        }

        Instant now = Instant.now();
        for (DealSeed seed : DEALS) {
            PipelineStage stage = switch (seed.stage()) {
                case "Won" -> won;
                case "Lost" -> lost;
                default -> stageByName.getOrDefault(seed.stage(), fallbackOpen);
            };
            Company company = companyByName.get(seed.company());
            Contact contact = firstContact.get(seed.company());
            Deal deal = new Deal(org, actor.userId(), true);
            deal.apply(seed.title(), company.getId(), contact == null ? null : contact.getId(),
                    BigDecimal.valueOf(seed.amount()).setScale(2),
                    stage.getKind() == StageKind.OPEN ? LocalDate.now().plusDays(seed.daysAhead()) : null,
                    actor.userId(), "Example data: this is a fictional deal.");
            deal.setStageId(stage.getId());
            if (stage.getKind() != StageKind.OPEN) {
                deal.setClosedAt(now.minus(Duration.ofDays(seed.daysAgo())));
            }
            deals.save(deal);
        }
        Map<String, Project> projectByName = new HashMap<>();
        for (ProjectSeed seed : PROJECTS) {
            Project project = new Project(org, actor.userId(), true);
            project.apply(seed.name(), "Example data: this is a fictional project.", seed.status(),
                    companyByName.get(seed.company()).getId(), actor.userId(),
                    LocalDate.now().minusDays(seed.startDaysAgo()), LocalDate.now().plusDays(seed.dueInDays()),
                    BigDecimal.valueOf(seed.budget()).setScale(2));
            projects.save(project);
            projectByName.put(seed.name(), project);
            for (TaskSeed t : seed.tasks()) {
                Task task = new Task(org, project.getId(), actor.userId(), true);
                task.apply(t.title(), null, t.priority(), actor.userId(), LocalDate.now().plusDays(t.dueInDays()));
                task.changeStatus(t.status(), now);
                tasks.save(task);
            }
        }
        invoices.lockNumbering(org);
        int nextNumber = invoices.highestNumber(org) + 1;
        for (InvoiceSeed seed : INVOICES) {
            Invoice invoice = new Invoice(org, "INV-%04d".formatted(nextNumber++), actor.userId(), true);
            invoice.apply(companyByName.get(seed.company()).getId(), projectByName.get(seed.project()).getId(),
                    LocalDate.now().minusDays(seed.issuedDaysAgo()), LocalDate.now().plusDays(seed.dueInDays()),
                    "Example data: this is a fictional invoice.");
            invoice.changeStatus(seed.status(), now.minus(Duration.ofDays(seed.paidDaysAgo())));
            invoices.save(invoice);
            int position = 1;
            for (LineSeed line : seed.lines()) {
                invoiceItems.save(new InvoiceItem(org, invoice.getId(), position++, line.description(),
                        BigDecimal.valueOf(line.quantity()).setScale(2), BigDecimal.valueOf(line.unitPrice()).setScale(2)));
            }
        }
        for (ExpenseSeed seed : EXPENSES) {
            Expense expense = new Expense(org, actor.userId(), true);
            expense.apply(seed.description(), seed.category(), seed.vendor(),
                    BigDecimal.valueOf(seed.amount()).setScale(2), LocalDate.now().minusDays(seed.daysAgo()),
                    seed.project() == null ? null : projectByName.get(seed.project()).getId());
            expenses.save(expense);
        }
        audit.record(org, actor.userId(), "demo.loaded", "organization", org, "Loaded example data");
        return status(org);
    }

    @Transactional
    public DemoStatus remove(CurrentUser actor) {
        UUID org = actor.organizationId();
        // children first; rows from the real data that referenced example rows simply lose the link
        invoices.deleteDemo(org); // line items go with their invoice (ON DELETE CASCADE)
        expenses.deleteDemo(org);
        projects.deleteDemo(org); // also removes everything inside example projects (ON DELETE CASCADE)
        deals.deleteDemo(org);
        contacts.deleteDemo(org);
        companies.deleteDemo(org);
        audit.record(org, actor.userId(), "demo.removed", "organization", org, "Removed example data");
        return status(org);
    }

    private static PipelineStage firstOfKind(List<PipelineStage> ordered, StageKind kind) {
        return ordered.stream().filter(s -> s.getKind() == kind).findFirst()
                .orElseThrow(() -> ApiException.conflict("PIPELINE_INCOMPLETE",
                        "The pipeline has no " + kind + " stage"));
    }
}
