package com.barinventory.inventory.repository;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import com.barinventory.brands.entity.BrandSize;
import com.barinventory.inventory.entity.BarWell;
import com.barinventory.inventory.entity.InventorySession;
import com.barinventory.inventory.entity.WellInventory;

@Repository
public interface WellInventoryRepository extends JpaRepository<WellInventory, Long> {

	// --------------------------
	// BASIC FINDERS
	// --------------------------

	List<WellInventory> findBySessionSessionId(Long sessionId);

	List<WellInventory> findBySessionSessionIdAndBrandSizeId(Long sessionId, Long brandSizeId);

	List<WellInventory> findBySessionSessionIdAndBrandSize(Long sessionId, BrandSize brandSize);

	List<WellInventory> findBySessionSessionIdAndBarWell_Id(Long sessionId, Long barWellId);

	List<WellInventory> findBySessionSessionIdAndBarWellAndBrandSize(Long sessionId, BarWell barWell,
			BrandSize brandSize);

	// --------------------------
	// OPTIONAL SINGLE RECORD
	// --------------------------

	Optional<WellInventory> findBySessionAndBarWellAndBrandSize(InventorySession session, BarWell barWell,
			BrandSize brandSize);

	// ✅ BEST METHOD (Replaces broken custom query)
	Optional<WellInventory> findBySession_SessionIdAndBarWell_Id(Long sessionId, Long barWellId);

	// --------------------------
	// AGGREGATE SUMS
	// --------------------------

	@Query("SELECT COALESCE(SUM(w.receivedFromDistribution), 0) " + "FROM WellInventory w "
			+ "WHERE w.session.sessionId = :sessionId " + "AND w.brandSize.id = :brandSizeId")
	BigDecimal sumReceivedBySessionAndBrandSize(@Param("sessionId") Long sessionId,
			@Param("brandSizeId") Long brandSizeId);

	@Query("SELECT COALESCE(SUM(w.consumed), 0) " + "FROM WellInventory w " + "WHERE w.session.sessionId = :sessionId "
			+ "AND w.brandSize.id = :brandSizeId")
	BigDecimal sumConsumedBySessionAndBrandSize(@Param("sessionId") Long sessionId,
			@Param("brandSizeId") Long brandSizeId);

	/*
	 * SELECT w.brand, w.size, w.opening_stock,
	 * 
	 * ( w.received_stock + COALESCE(s.sale_stock, 0) ) AS received_stock,
	 * 
	 * w.closing_stock, w.sale_stock, w.sale
	 * 
	 * FROM warehouse_stock w LEFT JOIN stockroom s ON w.brand = s.brand AND w.size
	 * = s.size
	 * 
	 * 
	 * UNION
	 * 
	 * 
	 * -- Brands present only in stockroom but not in warehouse SELECT s.brand,
	 * s.size, 0 AS opening_stock, s.sale_stock AS received_stock, 0 AS
	 * closing_stock, 0 AS sale_stock, 0 AS sale
	 * 
	 * FROM stockroom s LEFT JOIN warehouse_stock w ON s.brand = w.brand AND s.size
	 * = w.size
	 * 
	 * WHERE w.brand IS NULL AND s.sale_stock > 0;
	 */

	// --------------------------
	// DELETE & COUNT
	// --------------------------

	@Modifying
	@Transactional
	void deleteBySessionSessionId(Long sessionId);

	long countBySessionSessionId(Long sessionId);
}