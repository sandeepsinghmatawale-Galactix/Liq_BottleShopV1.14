package com.barinventory.admin.entity;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.barinventory.admin.enums.BarSubscriptionStatus;
import com.barinventory.brands.entity.Brand;
import com.barinventory.inventory.entity.BarWell;
import com.barinventory.inventory.entity.InventorySession;
import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

@Entity
@Table(name = "bars")
@Getter @Setter
@NoArgsConstructor @AllArgsConstructor
@Builder
@ToString(exclude = {"sessions", "productPrices", "wells", "users"})
public class Bar {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long barId;

    // ── BASIC INFO ──────────────────────────────────────────
    @Column(nullable = false, unique = true, length = 100)
    private String barName;

    @Column(length = 50)
    private String barType;          // STANDALONE, HOTEL_BAR, RESTAURANT_BAR, CLUB

    @Column(length = 100)
    private String ownerName;

    @Column(length = 20)
    private String contactNumber;

    @Column(length = 100)
    private String email;

    // ── ADDRESS ─────────────────────────────────────────────
    @Column(length = 200)
    private String addressLine;

    @Column(length = 100)
    private String city;

    @Column(length = 100)
    private String state;

    @Column(length = 10)
    private String pinCode;

    // convenience getter used in templates
    public String getLocation() {
        return city != null ? city + (state != null ? ", " + state : "") : addressLine;
    }

    // ── LICENSE & COMPLIANCE ────────────────────────────────
    @Column(length = 50)
    private String licenseNumber;

    @Column(length = 50)
    private String licenseType;      // FL-2, FL-3, CL-9, etc.

    private LocalDate licenseExpiryDate;

    @Column(length = 20)
    private String gstin;

    // ── OPERATIONAL CONFIG ──────────────────────────────────
    @Column(length = 20)
    private String shiftConfig;      // SINGLE, DOUBLE

    private LocalDate openingDate;

    @Column(nullable = false)
    @Builder.Default
    private Boolean active = false;  // false until fully onboarded

    @Column(nullable = false)
    @Builder.Default
    private Boolean setupComplete = false;   // true after opening stock saved

    @Column(length = 30)
    @Builder.Default
    private String onboardingStep = "BASIC_INFO"; // tracks wizard progress

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    @Builder.Default
    private BarSubscriptionStatus subscriptionStatus = BarSubscriptionStatus.TRIAL;

    private LocalDate subscriptionStartDate;

    private LocalDate subscriptionEndDate;

    @Builder.Default
    private Integer freeLoginLimit = 0;

    @Builder.Default
    private Integer freeLoginUsed = 0;

    @Builder.Default
    private Boolean adminBlocked = false;

    @Builder.Default
    private Boolean hiddenOnPlatform = false;

    @Column(length = 255)
    private String subscriptionNotes;

    // ── RELATIONSHIPS ────────────────────────────────────────
    @OneToMany(mappedBy = "bar", cascade = CascadeType.ALL)
    @JsonIgnore
    private List<BarProductPrice> productPrices;

    @OneToMany(mappedBy = "bar", cascade = CascadeType.ALL, fetch = FetchType.LAZY)
    @Builder.Default
    private List<BarWell> wells = new ArrayList<>();

 // ✅ Correct — mapped through UserBarAccess
    @OneToMany(mappedBy = "bar", fetch = FetchType.LAZY, cascade = CascadeType.ALL)
    @JsonIgnore
    @Builder.Default
    private List<UserBarAccess> userAccesses = new ArrayList<>();

    @OneToMany(mappedBy = "bar")
    @JsonIgnore
    private List<InventorySession> sessions;
    
    @ManyToOne(fetch = FetchType.EAGER)
    private Brand brand;
    
 
    
    public String getStatusClass() {

        if (active == null || !active) {
            return "onboard-pending";
        }

        if (setupComplete != null && setupComplete) {
            return "onboard-active";
        }

        return "onboard-stock";
    }

    public BarSubscriptionStatus getSubscriptionStatus() {
        return subscriptionStatus == null ? BarSubscriptionStatus.TRIAL : subscriptionStatus;
    }

    public Integer getFreeLoginLimit() {
        return freeLoginLimit == null ? 0 : freeLoginLimit;
    }

    public Integer getFreeLoginUsed() {
        return freeLoginUsed == null ? 0 : freeLoginUsed;
    }

    public Boolean getAdminBlocked() {
        return adminBlocked != null && adminBlocked;
    }

    public Boolean getHiddenOnPlatform() {
        return hiddenOnPlatform != null && hiddenOnPlatform;
    }

    public int getRemainingFreeLogins() {
        int limit = getFreeLoginLimit();
        int used = getFreeLoginUsed();
        return Math.max(0, limit - used);
    }

    public boolean hasRemainingFreeLogins() {
        return getRemainingFreeLogins() > 0;
    }
}
