package com.barinventory.admin.entity;

import java.math.BigDecimal;

import com.barinventory.brands.entity.BrandSize;
import com.barinventory.inventory.entity.InventorySession;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "sales_records")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SalesRecord {
    
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "session_id", nullable = false)
    private InventorySession session;
    
    
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "brand_size_id", nullable = false)
    private BrandSize brandSize; // Specific SKU/variant
    
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal quantitySold = BigDecimal.ZERO;
    
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal sellingPricePerUnit = BigDecimal.ZERO;
    
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal totalRevenue = BigDecimal.ZERO;
    
    @Column(precision = 10, scale = 2)
    private BigDecimal costPricePerUnit = BigDecimal.ZERO;
    
    @Column(precision = 10, scale = 2)
    private BigDecimal totalCost = BigDecimal.ZERO;
    
    @Column(precision = 10, scale = 2)
    private BigDecimal profit = BigDecimal.ZERO;
    
    @PrePersist
    @PreUpdate
    public void calculateTotals() {
        this.totalRevenue = this.quantitySold.multiply(this.sellingPricePerUnit);
        this.totalCost = this.quantitySold.multiply(this.costPricePerUnit);
        this.profit = this.totalRevenue.subtract(this.totalCost);
    }
}