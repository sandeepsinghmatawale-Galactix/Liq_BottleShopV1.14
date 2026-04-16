package com.barinventory.inventory.controller;

import java.math.BigDecimal;
import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import com.barinventory.admin.entity.BarProductPrice;
import com.barinventory.brands.service.BrandService; // ✅ NEW
import com.barinventory.common.service.PricingService;
import com.barinventory.inventory.entity.InventorySession;
import com.barinventory.inventory.service.InventorySessionService;

import lombok.RequiredArgsConstructor;

@Controller
@RequestMapping("/sessions/wells")
@RequiredArgsConstructor
public class WellsController {

    private final InventorySessionService sessionService;
    private final PricingService pricingService;
    private final BrandService brandService; // ✅ REPLACED

    @GetMapping("/{sessionId}")
    public String wellsPage(@PathVariable Long sessionId, Model model) {

        InventorySession inv = sessionService.getSession(sessionId);
        var bar = inv.getBar();

        Map<Long, BarProductPrice> prices =
                pricingService.getPriceMapForBar(bar.getBarId());

        model.addAttribute("session", inv);
        model.addAttribute("bar", bar);
        model.addAttribute("sessionId", sessionId);

        model.addAttribute("products",
                brandService.getAllActiveProducts());

        model.addAttribute("distributionMap",
                sessionService.getDistributionByWellMap(sessionId)); // ✅ FIXED

        model.addAttribute("previousClosing",
                sessionService.getPreviousClosingForWells(bar.getBarId()));

        model.addAttribute("wells",
                sessionService.getWellsByBar(bar.getBarId())); // ✅ ONLY THIS

        model.addAttribute("prices", prices);

        return "owner/sessions/wells";
    }

    @PostMapping("/{sessionId}/save")
    @ResponseBody
    public ResponseEntity<?> saveWellInventory(
            @PathVariable Long sessionId,
            @RequestParam Map<String, String> formData) {

        try {
            sessionService.saveWellInventoryFromForm(sessionId, formData);
            return ResponseEntity.ok().build();
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(e.getMessage());
        }
    }
}