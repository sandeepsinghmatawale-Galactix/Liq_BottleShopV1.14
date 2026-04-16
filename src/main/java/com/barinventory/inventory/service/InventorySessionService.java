package com.barinventory.inventory.service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.barinventory.admin.entity.Bar;
import com.barinventory.admin.enums.DistributionStatus;
import com.barinventory.admin.enums.SessionStatus;
import com.barinventory.admin.repository.BarRepository;
import com.barinventory.admin.repository.SalesRecordRepository;
import com.barinventory.brands.entity.BrandSize;
import com.barinventory.brands.repository.BrandSizeRepository;
import com.barinventory.inventory.entity.BarWell;
import com.barinventory.inventory.entity.DistributionRecord;
import com.barinventory.inventory.entity.InventorySession;
import com.barinventory.inventory.entity.StockroomInventory;
import com.barinventory.inventory.entity.WellInventory;
import com.barinventory.inventory.repository.BarWellRepository;
import com.barinventory.inventory.repository.DistributionRecordRepository;
import com.barinventory.inventory.repository.InventorySessionRepository;
import com.barinventory.inventory.repository.StockroomInventoryRepository;
import com.barinventory.inventory.repository.WellInventoryRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Service
@RequiredArgsConstructor
@Slf4j
public class InventorySessionService {

	// =========================================================
	// REPOSITORIES
	// =========================================================
	private final StockroomInventoryRepository stockroomRepository;
	private final WellInventoryRepository wellRepository;
	private final DistributionRecordRepository distributionRepository;
	private final InventorySessionRepository sessionRepository;
	private final SalesRecordRepository salesRepository;
	private final BrandSizeRepository brandSizeRepository;
	private final BarWellRepository barWellRepository;
	private final BarRepository barRepository;

	// =========================================================
	// SESSION MANAGEMENT
	// =========================================================
	
	 @Transactional
	    public InventorySession initializeSession(Long barId, String shiftType, String notes) {
	        if (barId == null) throw new IllegalArgumentException("Bar ID cannot be null");

	        Bar bar = barRepository.findById(barId)
	            .orElseThrow(() -> new RuntimeException("Bar not found"));

	        Optional<InventorySession> existingSession = sessionRepository
	            .findFirstByBarBarIdAndStatusOrderBySessionStartTimeDesc(barId, SessionStatus.IN_PROGRESS);

	        if (existingSession.isPresent()) {
	            // ✅ FIX: use findByIdWithBar to ensure bar is loaded
	            return sessionRepository.findByIdWithBar(existingSession.get().getSessionId())
	                .orElseThrow(() -> new RuntimeException("Session not found"));
	        }

	        InventorySession session = InventorySession.builder()
	            .bar(bar)
	            .sessionStartTime(LocalDateTime.now())
	            .status(SessionStatus.IN_PROGRESS)
	            .shiftType(shiftType)
	            .notes(notes)
	            .stockroomInventories(new ArrayList<>())
	            .distributionRecords(new ArrayList<>())
	            .wellInventories(new ArrayList<>())
	            .salesRecords(new ArrayList<>())
	            .build();

	        return sessionRepository.save(session);
	    }

	
	/**
	 * Get session with all related data (eager load to avoid N+1)
	 */
	public InventorySession getSession(Long sessionId) {
		return sessionRepository.findByIdWithBar(sessionId)
				.orElseThrow(() -> new RuntimeException("Session not found with id: " + sessionId));
	}

	/**
	 * Create new inventory session for a bar
	 */
	@Transactional
	public InventorySession createSession(Long barId) {
		Bar bar = barRepository.findById(barId).orElseThrow(() -> new RuntimeException("Bar not found: " + barId));

		InventorySession session = InventorySession.builder().bar(bar).status(SessionStatus.IN_PROGRESS)
				.sessionStartTime(LocalDateTime.now()).build();

		return sessionRepository.save(session);
	}

	/**
	 * Get the previous session (for reference closing stock)
	 */
	public Optional<InventorySession> getPreviousSession(Long barId) {
		List<InventorySession> completedSessions = sessionRepository.findCompletedSessionsByBar(barId);

		if (completedSessions.isEmpty()) {
			return Optional.empty();
		}

		// Return the first (latest) completed session
		return Optional.of(completedSessions.get(0));
	}

	/**
	 * Get all active sessions for a bar
	 */
	public List<InventorySession> getSessionsByBar(Long barId) {
		return sessionRepository.findByBarBarIdOrderBySessionStartTimeDesc(barId);
	}

	/**
	 * Update session status
	 */
	@Transactional
	public void updateSessionStatus(Long sessionId, SessionStatus status) {
		InventorySession session = getSession(sessionId);
		session.setStatus(status);
		sessionRepository.save(session);
	}

	// =========================================================
	// STOCKROOM OPERATIONS
	// =========================================================

	/**
	 * Parse and save stockroom form data Form pattern: brandSize_[id]_opening,
	 * brandSize_[id]_received, etc.
	 */
	@Transactional
	public void saveStockroomFromForm(Long sessionId, Map<String, String> formData) {
		InventorySession session = getSession(sessionId);
		List<StockroomInventory> stockroomList = new ArrayList<>();

		// Group form data by brandSizeId
		Map<Long, Map<String, String>> groupedData = groupFormDataByKey(formData, "brandSize");

		for (Map.Entry<Long, Map<String, String>> entry : groupedData.entrySet()) {
			Long brandSizeId = entry.getKey();
			Map<String, String> data = entry.getValue();

			com.barinventory.brands.entity.BrandSize brandSize = brandSizeRepository.findByIdAndActiveTrue(brandSizeId)
					.orElseThrow(() -> new RuntimeException("BrandSize not found: " + brandSizeId));

			// Validate before creating
			BigDecimal opening = parseDecimal(data.get("opening"));
			BigDecimal received = parseDecimal(data.get("received"));
			BigDecimal closing = parseDecimal(data.get("closing"));
			BigDecimal transferred = parseDecimal(data.get("transferred"));

			validateStock(opening, received, closing);

			StockroomInventory stockroom = StockroomInventory.builder().session(session).brandSize(brandSize)
					.openingStock(opening).receivedStock(received).closingStock(closing).transferredOut(transferred)
					.build();

			stockroomList.add(stockroom);
		}

		saveStockroomInventory(sessionId, stockroomList);
	}

	/**
	 * Save multiple stockroom records and create/update distribution
	 */
	@Transactional
	public void saveStockroomInventory(Long sessionId, List<StockroomInventory> stockroomList) {
		InventorySession session = getSession(sessionId);

		for (StockroomInventory stockroom : stockroomList) {
			stockroom.setSession(session);

			// Default null values to zero
			if (stockroom.getOpeningStock() == null)
				stockroom.setOpeningStock(BigDecimal.ZERO);
			if (stockroom.getReceivedStock() == null)
				stockroom.setReceivedStock(BigDecimal.ZERO);
			if (stockroom.getClosingStock() == null)
				stockroom.setClosingStock(BigDecimal.ZERO);
			if (stockroom.getTransferredOut() == null)
				stockroom.setTransferredOut(BigDecimal.ZERO);

			Optional<StockroomInventory> existing = stockroomRepository.findBySessionSessionIdAndBrandSizeId(sessionId,
					stockroom.getBrandSize().getId());

			StockroomInventory entity = existing.orElse(new StockroomInventory());

			entity.setSession(session);
			entity.setBrandSize(stockroom.getBrandSize());
			entity.setOpeningStock(stockroom.getOpeningStock());
			entity.setReceivedStock(stockroom.getReceivedStock());
			entity.setClosingStock(stockroom.getClosingStock());
			entity.setTransferredOut(stockroom.getTransferredOut());

			stockroomRepository.save(entity);
		}

		// Auto-create/update distribution records
		createOrUpdateDistribution(sessionId);
	}

	/**
	 * Get all stockroom records for a session
	 */
	public List<StockroomInventory> getStockroomBySession(Long sessionId) {
		return stockroomRepository.findBySessionSessionId(sessionId);
	}
	
	 
	
	public Map<Long, BigDecimal> getStockroomTransferMap(Long sessionId) {
	    return distributionRepository.findAllWithBrand(sessionId)
	            .stream()
	            .collect(Collectors.toMap(
	                    d -> d.getBrandSize().getId(),
	                    d -> safe(d.getQuantityFromStockroom())
	            ));
	}

	// =========================================================
	// DISTRIBUTION OPERATIONS
	// =========================================================

	/**
	 * Create or update distribution records based on stockroom transferred
	 * quantities
	 */
	@Transactional
	public void createOrUpdateDistribution(Long sessionId) {
		InventorySession session = getSession(sessionId);
		List<StockroomInventory> stockrooms = getStockroomBySession(sessionId);

		for (StockroomInventory stockroom : stockrooms) {
			BigDecimal transferred = safe(stockroom.getTransferredOut());
			Long brandSizeId = stockroom.getBrandSize().getId();

			Optional<DistributionRecord> existing = distributionRepository
					.findBySessionSessionIdAndBrandSizeId(sessionId, brandSizeId);

			DistributionRecord dr = existing.orElse(new DistributionRecord());

			dr.setSession(session);
			dr.setBrandSize(stockroom.getBrandSize());
			dr.setQuantityFromStockroom(transferred);
			dr.setTotalAllocated(BigDecimal.ZERO);
			dr.setUnallocated(transferred);
			dr.setStatus(DistributionStatus.PENDING_ALLOCATION);

			distributionRepository.save(dr);

		}

		log.info("Distribution created/updated for session: {}", sessionId);
	}

	/**
	 * Parse and save distribution allocations Form pattern:
	 * dist_[brandSizeId]_well_[wellId]=[quantity]
	 */
	@Transactional
	public void saveDistributionAllocations(Long sessionId, Map<String, String> formData) {

	    InventorySession session = getSession(sessionId);

	    // 🔥 STEP 1: Get stockroom available
	    Map<Long, BigDecimal> stockMap = stockroomRepository.findBySessionSessionId(sessionId)
	            .stream()
	            .collect(Collectors.toMap(
	                    s -> s.getBrandSize().getId(),
	                    s -> safe(s.getTransferredOut())
	            ));

	    // 🔥 STEP 2: Calculate total allocation per brandSize
	    Map<Long, BigDecimal> allocationMap = new HashMap<>();

	    for (Map.Entry<String, String> entry : formData.entrySet()) {

	        String key = entry.getKey();

	        if (key.startsWith("alloc_")) {

	            String[] parts = key.split("_");

	            if (parts.length >= 3) {
	                try {
	                    Long brandSizeId = Long.parseLong(parts[1]);
	                    BigDecimal qty = parseDecimal(entry.getValue());

	                    allocationMap.merge(brandSizeId, qty, BigDecimal::add);

	                } catch (Exception e) {
	                    log.warn("Parse error: {}", key);
	                }
	            }
	        }
	    }

	    // 🔥 STEP 3: VALIDATION (CRITICAL)
	    for (Long bsId : stockMap.keySet()) {

	        BigDecimal available = stockMap.getOrDefault(bsId, BigDecimal.ZERO);
	        BigDecimal allocated = allocationMap.getOrDefault(bsId, BigDecimal.ZERO);

	        if (allocated.compareTo(available) != 0) {
	            throw new RuntimeException(
	                    "❌ توزيع غير صحيح (Stock mismatch) for BrandSize ID: " + bsId +
	                    " | Available=" + available +
	                    " | Allocated=" + allocated
	            );
	        }
	    }

	    // 🔥 STEP 4: CLEAR OLD DATA
	    wellRepository.deleteBySessionSessionId(sessionId);

	    // 🔥 STEP 5: SAVE NEW ALLOCATIONS
	    for (Map.Entry<String, String> entry : formData.entrySet()) {

	        String key = entry.getKey();
	        String value = entry.getValue();

	        if (key.startsWith("alloc_")) {

	            String[] parts = key.split("_");

	            if (parts.length >= 3) {
	                try {
	                    Long brandSizeId = Long.parseLong(parts[1]);
	                    Long barWellId = Long.parseLong(parts[2]);

	                    BigDecimal qty = parseDecimal(value);

	                    if (qty.compareTo(BigDecimal.ZERO) > 0) {

	                        BrandSize bs = brandSizeRepository.findById(brandSizeId).orElseThrow();
	                        BarWell well = barWellRepository.findById(barWellId).orElseThrow();

	                        WellInventory wi = new WellInventory();
	                        wi.setSession(session);
	                        wi.setBrandSize(bs);
	                        wi.setBarWell(well);
	                        wi.setReceivedFromDistribution(qty);

	                        // 🔥 IMPORTANT FIX
	                        wi.setOpeningStock(BigDecimal.ZERO);
	                        wi.setClosingStock(qty);

	                        wellRepository.save(wi);
	                    }

	                } catch (Exception e) {
	                    log.warn("Error parsing: {}", key);
	                }
	            }
	        }
	    }

	    // 🔥 STEP 6: UPDATE DISTRIBUTION TOTALS
	    updateDistributionTotals(sessionId);
	}
	@Transactional
	private void updateDistributionTotals(Long sessionId) {
		List<DistributionRecord> distributions = getDistributionsBySession(sessionId);

		for (DistributionRecord dr : distributions) {
			BigDecimal total = wellRepository.sumReceivedBySessionAndBrandSize(sessionId, dr.getBrandSize().getId());

			dr.setTotalAllocated(safe(total));
			dr.setUnallocated(safe(dr.getQuantityFromStockroom()).subtract(safe(total)));

			distributionRepository.save(dr);
		}
	}

	/**
	 * Get all distributions for a session
	 */
	public List<DistributionRecord> getDistributionsBySession(Long sessionId) {
		return distributionRepository.findBySessionSessionId(sessionId);
	}

	/**
	 * Get distribution map (brandSizeId -> allocated quantity)
	 */
	public Map<Long, BigDecimal> getDistributionMapForSession(Long sessionId) {
		return wellRepository.findBySessionSessionId(sessionId).stream()
				.filter(w -> w.getReceivedFromDistribution() != null
						&& w.getReceivedFromDistribution().compareTo(BigDecimal.ZERO) > 0)
				.collect(Collectors.groupingBy(w -> w.getBrandSize().getId(),
						Collectors.mapping(WellInventory::getReceivedFromDistribution,
								Collectors.reducing(BigDecimal.ZERO, BigDecimal::add))));
	}

	// =========================================================
	// WELL OPERATIONS
	// =========================================================

	/**
	 * Parse and save well inventory form data Form pattern: well_[wellId]_opening,
	 * well_[wellId]_received, etc.
	 */
	@Transactional
	public void saveWellInventoryFromForm(Long sessionId, Map<String, String> formData) {

	    InventorySession session = getSession(sessionId);

	    for (Map.Entry<String, String> entry : formData.entrySet()) {

	        String key = entry.getKey();

	        if (!key.startsWith("closing_")) continue;

	        try {
	            String[] parts = key.split("_");

	            Long brandSizeId = Long.parseLong(parts[1]);
	            Long wellId = Long.parseLong(parts[2]);

	            BigDecimal closing = parseDecimal(entry.getValue());
	            BigDecimal opening = parseDecimal(formData.get("opening_" + brandSizeId + "_" + wellId));
	            BigDecimal received = parseDecimal(formData.get("received_" + brandSizeId + "_" + wellId));

	            // ✅ skip empty rows
	            if (opening.compareTo(BigDecimal.ZERO) == 0 &&
	                received.compareTo(BigDecimal.ZERO) == 0 &&
	                closing.compareTo(BigDecimal.ZERO) == 0) {
	                continue;
	            }

	            // ✅ validation
	            if (closing.compareTo(opening.add(received)) > 0) {
	                throw new RuntimeException("Invalid stock for BS=" + brandSizeId + " Well=" + wellId);
	            }

	            BrandSize bs = brandSizeRepository.findById(brandSizeId).orElseThrow();
	            BarWell well = barWellRepository.findById(wellId).orElseThrow();

	            Optional<WellInventory> existing =
	                    wellRepository.findBySessionAndBarWellAndBrandSize(session, well, bs);

	            WellInventory wi = existing.orElse(new WellInventory());

	            wi.setSession(session);
	            wi.setBrandSize(bs);
	            wi.setBarWell(well);
	            wi.setOpeningStock(opening);
	            wi.setReceivedFromDistribution(received);
	            wi.setClosingStock(closing);
	            wi.setConsumed(opening.add(received).subtract(closing));

	            wellRepository.save(wi);

	        } catch (Exception e) {
	            log.warn("Error parsing key: {}", key);
	        }
	    }

	    log.info("Well inventory saved (FORM DRIVEN) for session: {}", sessionId);
	}

	/**
	 * Save well inventory list
	 */
	@Transactional
	public void saveWellInventory(Long sessionId, List<WellInventory> wells) {
		InventorySession session = getSession(sessionId);

		for (WellInventory well : wells) {
			well.setSession(session);

			if (well.getOpeningStock() == null)
				well.setOpeningStock(BigDecimal.ZERO);
			if (well.getReceivedFromDistribution() == null)
				well.setReceivedFromDistribution(BigDecimal.ZERO);
			if (well.getClosingStock() == null)
				well.setClosingStock(BigDecimal.ZERO);

			wellRepository.save(well);
		}

		log.info("Well inventory saved for session: {}", sessionId);
	}

	/**
	 * Get all wells for a session
	 */
	public List<WellInventory> getWellsBySession(Long sessionId) {
		return wellRepository.findBySessionSessionId(sessionId);
	}

	// =========================================================
	// DATA FETCH OPERATIONS
	// =========================================================

	/**
	 * Get all active brand sizes
	 */

	/**
	 * Get all well names for a bar
	 */
	public List<String> getWellNamesForBar(Long barId) {
		return barWellRepository.findByBarBarIdAndActiveTrue(barId).stream().map(BarWell::getWellName)
				.collect(Collectors.toList());
	}

	/**
	 * Get all wells for a bar (with IDs)
	 */

	/**
	 * Get previous session's closing stock for stockroom (reference)
	 */
	public BigDecimal getPreviousClosingForStockroom(Long barId) {
		Optional<InventorySession> previousSession = getPreviousSession(barId);

		if (previousSession.isEmpty()) {
			return BigDecimal.ZERO;
		}

		return stockroomRepository.findBySessionSessionId(previousSession.get().getSessionId()).stream()
				.map(s -> safe(s.getClosingStock())).reduce(BigDecimal.ZERO, BigDecimal::add);
	}

	/**
	 * Get previous session's closing stock for wells (reference)
	 */
	
	/**
	 * Get product-wise summary for a bar within date range
	 */
	public Map<String, Object> getProductWiseSummaryOptimized(Long barId, LocalDateTime startDate,
			LocalDateTime endDate) {

		List<Object[]> rows = salesRepository.getProductSummaryRaw(barId, startDate, endDate);

		Map<String, Map<String, Object>> result = new HashMap<>();

		for (Object[] r : rows) {
			String key = r[1] + " " + r[2]; // brandName + sizeLabel

			Map<String, Object> data = new HashMap<>();
			data.put("totalQuantity", r[3] != null ? r[3] : BigDecimal.ZERO);
			data.put("totalRevenue", r[4] != null ? r[4] : BigDecimal.ZERO);

			result.put(key, data);
		}

		return Map.of("productSummary", result);
	}

	// =========================================================
	// VALIDATION OPERATIONS
	// =========================================================

	/**
	 * Validate that stockroom transferred = distribution quantity
	 */
	public boolean validateStockroomToDistribution(Long sessionId, StringBuilder errors) {
		List<StockroomInventory> stockrooms = getStockroomBySession(sessionId);
		List<DistributionRecord> distributions = getDistributionsBySession(sessionId);

		for (StockroomInventory stockroom : stockrooms) {
			BigDecimal transferred = safe(stockroom.getTransferredOut());

			DistributionRecord distribution = distributions.stream()
					.filter(d -> d.getBrandSize().getId().equals(stockroom.getBrandSize().getId())).findFirst()
					.orElse(null);

			if (distribution == null && transferred.compareTo(BigDecimal.ZERO) > 0) {
				errors.append("BrandSize ").append(stockroom.getBrandSize().getId()).append(": Missing distribution. ");
				return false;
			}

			if (distribution != null && transferred.compareTo(distribution.getQuantityFromStockroom()) != 0) {
				errors.append("BrandSize ").append(stockroom.getBrandSize().getId()).append(": quantity mismatch. ");
				return false;
			}
		}

		return true;
	}

	/**
	 * Validate that distribution allocated = wells received
	 */
	public boolean validateDistributionToWells(Long sessionId, StringBuilder errors) {
		List<DistributionRecord> distributions = getDistributionsBySession(sessionId);

		for (DistributionRecord dr : distributions) {
			BigDecimal wellsTotal = wellRepository.sumReceivedBySessionAndBrandSize(sessionId,
					dr.getBrandSize().getId());

			if (safe(dr.getTotalAllocated()).compareTo(safe(wellsTotal)) != 0) {
				errors.append("BrandSize ").append(dr.getBrandSize().getId()).append(": allocation mismatch. ");
				return false;
			}
		}

		return true;
	}

	/**
	 * Validate no unallocated stock remains
	 */
	public boolean validateNoUnallocatedStock(Long sessionId, StringBuilder errors) {
		List<DistributionRecord> distributions = getDistributionsBySession(sessionId);

		for (DistributionRecord dr : distributions) {
			if (safe(dr.getUnallocated()).compareTo(BigDecimal.ZERO) > 0) {
				errors.append("BrandSize ").append(dr.getBrandSize().getId()).append(": unallocated stock detected. ");
				return false;
			}
		}

		return true;
	}

	@Transactional
	public InventorySession createSetupSession(Long barId) {
		Bar bar = barRepository.findById(barId).orElseThrow(() -> new RuntimeException("Bar not found: " + barId));

		Optional<InventorySession> existing = sessionRepository
				.findFirstByBarBarIdAndStatusOrderBySessionStartTimeDesc(barId, SessionStatus.SETUP);

		if (existing.isPresent()) {
			return sessionRepository.findByIdWithBar(existing.get().getSessionId())
					.orElseThrow(() -> new RuntimeException("Session not found"));
		}

		InventorySession session = InventorySession.builder().bar(bar).status(SessionStatus.SETUP)
				.sessionStartTime(LocalDateTime.now()).build();

		InventorySession saved = sessionRepository.save(session);
		return sessionRepository.findByIdWithBar(saved.getSessionId())
				.orElseThrow(() -> new RuntimeException("Session not found after save"));
	}

	public Optional<InventorySession> getSetupSession(Long barId) {
		Optional<InventorySession> found = sessionRepository
				.findFirstByBarBarIdAndStatusOrderBySessionStartTimeDesc(barId, SessionStatus.SETUP);

		return found.flatMap(s -> sessionRepository.findByIdWithBar(s.getSessionId()));
	}

	@Transactional
	public void finalizeSetupSession(Long sessionId) {
		InventorySession session = getSession(sessionId);

		if (session.getStatus() != SessionStatus.SETUP) {
			throw new RuntimeException("Not a setup session");
		}

		session.setStatus(SessionStatus.COMPLETED);
		session.setSessionEndTime(LocalDateTime.now());
		sessionRepository.save(session);
	}

	public List<BrandSize> getAllActiveBrandSizes() {
		return brandSizeRepository.findAll().stream().filter(BrandSize::isActive).collect(Collectors.toList());
	}

	public List<BarWell> getWellsByBar(Long barId) {
	    return barWellRepository.findByBarBarIdAndActiveTrue(barId);
	}
	 

	@Transactional
	public void saveSetupStockroom(Long sessionId, Map<String, String> formData) {
		InventorySession session = sessionRepository.findByIdWithBar(sessionId)
				.orElseThrow(() -> new RuntimeException("Session not found"));

		if (session.getStatus() != SessionStatus.SETUP) {
			throw new RuntimeException("Not a setup session");
		}

		stockroomRepository.deleteBySessionSessionId(sessionId);

		List<BrandSize> brandSizes = getAllActiveBrandSizes();

		for (BrandSize brandSize : brandSizes) {
			String key = "opening_" + brandSize.getId();
			BigDecimal openingQty = parseDecimal(formData.get(key));

			if (openingQty.compareTo(BigDecimal.ZERO) > 0) {
				StockroomInventory si = StockroomInventory.builder().session(session).brandSize(brandSize)
						.openingStock(openingQty).receivedStock(BigDecimal.ZERO).closingStock(openingQty)
						.transferredOut(BigDecimal.ZERO).remarks("Admin initial setup").build();

				stockroomRepository.save(si);
			}
		}

		log.info("Saved setup stockroom for session {}", sessionId);
	}

	@Transactional
	public void saveSetupWells(Long sessionId, Map<String, String> formData) {
		InventorySession session = sessionRepository.findByIdWithBar(sessionId)
				.orElseThrow(() -> new RuntimeException("Session not found"));

		if (session.getStatus() != SessionStatus.SETUP) {
			throw new RuntimeException("Not a setup session");
		}

		wellRepository.deleteBySessionSessionId(sessionId);

		List<BrandSize> brandSizes = getAllActiveBrandSizes();
		List<BarWell> wells = getWellsByBar(session.getBar().getBarId());

		for (BarWell well : wells) {
			for (BrandSize brandSize : brandSizes) {
				String key = "opening_" + brandSize.getId() + "_" + well.getBarWellId();
				BigDecimal openingQty = parseDecimal(formData.get(key));

				if (openingQty.compareTo(BigDecimal.ZERO) > 0) {
					WellInventory wi = WellInventory.builder().session(session).brandSize(brandSize).barWell(well)
							.openingStock(openingQty).receivedFromDistribution(BigDecimal.ZERO).closingStock(openingQty)
							.consumed(BigDecimal.ZERO).remarks("Admin initial setup").build();

					wellRepository.save(wi);
				}
			}
		}

		log.info("Saved setup wells for session {}", sessionId);
	}

	public Map<Long, BigDecimal> getSetupStockroomData(Long sessionId) {
		return stockroomRepository.findBySessionSessionId(sessionId).stream().collect(
				Collectors.toMap(s -> s.getBrandSize().getId(), StockroomInventory::getClosingStock, (a, b) -> a));
	}

	public Map<String, BigDecimal> getSetupWellsData(Long sessionId) {
		return wellRepository.findBySessionSessionId(sessionId).stream()
				.collect(Collectors.toMap(w -> w.getBrandSize().getId() + "_" + w.getBarWell().getBarWellId(),
						WellInventory::getClosingStock, (a, b) -> a));
	}

	// =========================================================
	// HELPER METHODS
	// =========================================================

	/**
	 * Group form data by key prefix e.g., groupFormDataByKey(data, "brandSize")
	 * groups brandSize_1_opening, brandSize_1_received
	 */
	private Map<Long, Map<String, String>> groupFormDataByKey(Map<String, String> formData, String prefix) {
		Map<Long, Map<String, String>> grouped = new HashMap<>();

		for (Map.Entry<String, String> entry : formData.entrySet()) {
			String key = entry.getKey();
			String value = entry.getValue();

			if (key.startsWith(prefix + "_")) {
				String[] parts = key.split("_");
				if (parts.length >= 3) {
					try {
						Long id = Long.parseLong(parts[1]);
						String field = parts[2];

						grouped.computeIfAbsent(id, k -> new HashMap<>()).put(field, value);
					} catch (NumberFormatException e) {
						log.warn("Failed to parse form field: {}", key);
					}
				}
			}
		}

		return grouped;
	}

	/**
	 * Safe null-to-zero conversion
	 */
	private BigDecimal safe(BigDecimal val) {
		return val == null ? BigDecimal.ZERO : val;
	}

	/**
	 * Parse string to BigDecimal, default to ZERO
	 */
	private BigDecimal parseDecimal(String val) {
		if (val == null || val.trim().isEmpty()) {
			return BigDecimal.ZERO;
		}
		try {
			return new BigDecimal(val.trim());
		} catch (Exception e) {
			log.warn("Failed to parse decimal value: {}", val);
			return BigDecimal.ZERO;
		}
	}

	/**
	 * Validate stock amounts (opening + received >= closing)
	 */
	private void validateStock(BigDecimal opening, BigDecimal received, BigDecimal closing) {
		if (opening == null)
			opening = BigDecimal.ZERO;
		if (received == null)
			received = BigDecimal.ZERO;
		if (closing == null)
			closing = BigDecimal.ZERO;

		BigDecimal total = opening.add(received);

		if (closing.compareTo(total) > 0) {
			throw new RuntimeException("Closing stock cannot be greater than available stock");
		}

		if (opening.compareTo(BigDecimal.ZERO) < 0 || received.compareTo(BigDecimal.ZERO) < 0
				|| closing.compareTo(BigDecimal.ZERO) < 0) {
			throw new RuntimeException("Stock values cannot be negative");
		}
	}

	@Transactional
	public void saveOpeningStock(Long barId, Map<String, String> formData) {

		Bar bar = barRepository.findById(barId).orElseThrow(() -> new RuntimeException("Bar not found"));

		stockroomRepository.deleteByBar_BarIdAndOpeningTrue(barId);

		for (Map.Entry<String, String> entry : formData.entrySet()) {

			String key = entry.getKey();
			String value = entry.getValue();

			if (key.startsWith("qty_") && value != null && !value.isBlank()) {

				Long brandSizeId = Long.parseLong(key.replace("qty_", ""));
				BigDecimal qty = new BigDecimal(value);

				if (qty.compareTo(BigDecimal.ZERO) > 0) {

					BrandSize brandSize = brandSizeRepository.findById(brandSizeId).orElseThrow();

					StockroomInventory inv = new StockroomInventory();

					inv.setBar(bar);
					inv.setBrandSize(brandSize); // ✅ FIXED
					inv.setOpening(true);
					inv.setSession(null);

					inv.setOpeningStock(qty);
					inv.setReceivedStock(BigDecimal.ZERO);
					inv.setClosingStock(qty);

					stockroomRepository.save(inv);
				}
			}
		}
	}

	public void preloadOpeningStock(Long sessionId) {

		InventorySession session = getSession(sessionId);
		Long barId = session.getBar().getBarId();

		List<StockroomInventory> openingStock = stockroomRepository.findByBar_BarIdAndOpeningTrue(barId);

		for (StockroomInventory os : openingStock) {

			StockroomInventory inv = new StockroomInventory();

			inv.setSession(session); // ✅ now session-based
			inv.setBrandSize(os.getBrandSize());
			inv.setOpeningStock(os.getOpeningStock());
			inv.setReceivedStock(BigDecimal.ZERO);
			inv.setClosingStock(os.getOpeningStock());

			stockroomRepository.save(inv);
		}
	}

	// In com.barinventory.common.service.InventorySessionService
	// In InventorySessionService.java

	@Transactional(readOnly = true)
	public List<InventorySession> getRecentSessions(Long barId, int limit) {
		return sessionRepository.findByBar_BarIdOrderBySessionStartTimeDesc(barId).stream().limit(limit)
				.collect(Collectors.toList());
	}
	
	public Map<String, BigDecimal> getPreviousClosingForWells(Long barId) {

	    Optional<InventorySession> previousSession = getPreviousSession(barId);

	    if (previousSession.isEmpty()) {
	        return new HashMap<>();
	    }

	    return wellRepository
	            .findBySessionSessionId(previousSession.get().getSessionId())
	            .stream()
	            .collect(Collectors.toMap(
	                    w -> w.getBrandSize().getId() + "_" + w.getBarWell().getBarWellId(),
	                    w -> safe(w.getClosingStock()),
	                    (a, b) -> a
	            ));
	}
	public Map<String, BigDecimal> getDistributionByWellMap(Long sessionId) {
	    return wellRepository.findBySessionSessionId(sessionId)
	            .stream()
	            .collect(Collectors.toMap(
	                    w -> w.getBrandSize().getId() + "_" + w.getBarWell().getBarWellId(),
	                    w -> safe(w.getReceivedFromDistribution()),
	                    (a, b) -> a
	            ));
	}

 

}