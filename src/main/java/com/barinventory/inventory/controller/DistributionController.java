package com.barinventory.inventory.controller;

 

import java.util.List;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.barinventory.inventory.entity.InventorySession;
import com.barinventory.inventory.service.InventorySessionService;

import lombok.RequiredArgsConstructor;

@Controller
@RequestMapping("/sessions/distribution")
@RequiredArgsConstructor
public class DistributionController {

    private final InventorySessionService sessionService;

    @GetMapping("/{sessionId}")
    public String distributionPage(@PathVariable Long sessionId, Model model) {
        InventorySession inv = sessionService.getSession(sessionId);

        if (inv == null)
            throw new RuntimeException("Session not found: " + sessionId);
        if (inv.getBar() == null)
            throw new RuntimeException("Bar not mapped to session: " + sessionId);

        model.addAttribute("session", inv);
        model.addAttribute("inv", inv);
        model.addAttribute("bar", inv.getBar());
        model.addAttribute("sessionId", sessionId);
        model.addAttribute("wellNames", sessionService.getWellNamesForBar(inv.getBar().getBarId()));
        model.addAttribute("distributions",
                inv.getDistributionRecords() != null ? inv.getDistributionRecords() : List.of());
        return "owner/sessions/stockroom/distribution";
    }

    @PostMapping("/{sessionId}/save")
    public String saveDistributionAllocations(@PathVariable Long sessionId,
            @RequestParam java.util.Map<String, String> formData, Model model) {
        try {
            sessionService.saveDistributionAllocations(sessionId, formData);
            return "redirect:/sessions/wells/" + sessionId;

        } catch (Exception e) {
            InventorySession inv = sessionService.getSession(sessionId);
            model.addAttribute("inv", inv);
            model.addAttribute("bar", inv.getBar());
            model.addAttribute("sessionId", sessionId);
            model.addAttribute("wellNames", sessionService.getWellNamesForBar(inv.getBar().getBarId()));
            model.addAttribute("distributions",
                    inv.getDistributionRecords() != null ? inv.getDistributionRecords() : List.of());
            model.addAttribute("error", e.getMessage());
            return "owner/sessions/new";
        }
    }
}