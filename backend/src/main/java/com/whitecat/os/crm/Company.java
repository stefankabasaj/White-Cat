package com.whitecat.os.crm;

import com.whitecat.os.common.Timestamped;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "companies")
public class Company extends Timestamped {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CompanyType type;

    private String website;
    private String industry;
    private String email;
    private String phone;
    private String notes;

    @Column(nullable = false, updatable = false)
    private boolean demo;

    @Column(name = "created_by", updatable = false)
    private UUID createdBy;

    protected Company() {
    }

    public Company(UUID organizationId, UUID createdBy, boolean demo) {
        this.organizationId = organizationId;
        this.createdBy = createdBy;
        this.demo = demo;
    }

    public void apply(String name, CompanyType type, String website, String industry, String email,
                      String phone, String notes) {
        this.name = name;
        this.type = type;
        this.website = website;
        this.industry = industry;
        this.email = email;
        this.phone = phone;
        this.notes = notes;
    }

    public UUID getId() {
        return id;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public String getName() {
        return name;
    }

    public CompanyType getType() {
        return type;
    }

    public String getWebsite() {
        return website;
    }

    public String getIndustry() {
        return industry;
    }

    public String getEmail() {
        return email;
    }

    public String getPhone() {
        return phone;
    }

    public String getNotes() {
        return notes;
    }

    public boolean isDemo() {
        return demo;
    }
}
