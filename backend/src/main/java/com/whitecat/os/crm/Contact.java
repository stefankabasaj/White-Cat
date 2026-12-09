package com.whitecat.os.crm;

import com.whitecat.os.common.Timestamped;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "contacts")
public class Contact extends Timestamped {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(name = "company_id")
    private UUID companyId;

    @Column(name = "first_name", nullable = false)
    private String firstName;

    @Column(name = "last_name", nullable = false)
    private String lastName;

    private String email;
    private String phone;

    @Column(name = "job_title")
    private String jobTitle;

    private String notes;

    @Column(nullable = false, updatable = false)
    private boolean demo;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    protected Contact() {
    }

    public Contact(UUID organizationId, UUID createdBy, boolean demo) {
        this.organizationId = organizationId;
        this.createdBy = createdBy;
        this.demo = demo;
    }

    public void apply(UUID companyId, String firstName, String lastName, String email, String phone,
                      String jobTitle, String notes) {
        this.companyId = companyId;
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.phone = phone;
        this.jobTitle = jobTitle;
        this.notes = notes;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getCompanyId() {
        return companyId;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getJobTitle() {
        return jobTitle;
    }

    public String getNotes() {
        return notes;
    }

    public boolean isDemo() {
        return demo;
    }
}
