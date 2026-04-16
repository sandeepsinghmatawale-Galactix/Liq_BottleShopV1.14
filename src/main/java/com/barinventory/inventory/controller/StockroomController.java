package com.barinventory.inventory.controller;

import java.math.BigDecimal;
import java.util.Map;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import com.barinventory.brands.service.BrandService;
import com.barinventory.inventory.entity.InventorySession;
import com.barinventory.inventory.service.InventorySessionService;

import lombok.RequiredArgsConstructor;

@Controller
@RequestMapping("/stockroom")
@RequiredArgsConstructor
public class StockroomController {

    private final InventorySessionService sessionService;
    private final BrandService brandService; // ✅ NEW

    @GetMapping("/{sessionId}")
    public String viewStockroom(@PathVariable Long sessionId, Model model) {

        InventorySession inv = sessionService.getSession(sessionId);

        model.addAttribute("inv", inv);

        // ✅ BrandSize-based products
        model.addAttribute("products",
                brandService.getAllActiveProducts());

        // ✅ Previous closing (brandSizeId → qty)
        model.addAttribute("previousClosing",
                sessionService.getPreviousClosingForStockroom(inv.getBar().getBarId()));

        return "owner/sessions/stockroom";
    }

    @PostMapping("/{sessionId}")
    public String saveStockroom(@PathVariable Long sessionId,
                               @RequestParam Map<String, String> formData,
                               Model model) {

        try {
            // ✅ Let service handle everything (parsing + validation + save)
            sessionService.saveStockroomFromForm(sessionId, formData);

            // ✅ Distribution auto-created inside service
             return "redirect:/owner/sessions/" + sessionId + "/distribution";

        } catch (Exception e) {

            InventorySession inv = sessionService.getSession(sessionId);

            model.addAttribute("inv", inv);

            model.addAttribute("products",
                    brandService.getAllActiveProducts());

            model.addAttribute("previousClosing",
                    sessionService.getPreviousClosingForStockroom(inv.getBar().getBarId()));

            model.addAttribute("error", e.getMessage());

            return  "owner/sessions/stockroom";
        }
    }
}