package com.barinventory.admin.controller;

import java.util.Map;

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
@RequestMapping("/admin/setup")
@RequiredArgsConstructor
public class InitialSetupController {

	private final InventorySessionService sessionService;

	@PostMapping
	public String startSetup(@RequestParam Long barId) {
		InventorySession session = sessionService.createSetupSession(barId);
		return "redirect:/admin/setup/" + session.getSessionId() + "/stockroom";
	}

	@GetMapping("/{sessionId}/stockroom")
	public String showSetupStockroom(@PathVariable Long sessionId, Model model) {
		InventorySession session = sessionService.getSession(sessionId);
		model.addAttribute("session", session);
		model.addAttribute("sessionId", sessionId);
		// model.addAttribute("products", productService.getAllActiveProducts());
		model.addAttribute("existingStock", sessionService.getSetupStockroomData(sessionId));
		return "admin/setup-stockroom";
	}

	@PostMapping("/{sessionId}/stockroom")
	public String saveSetupStockroom(@PathVariable Long sessionId, @RequestParam Map<String, String> formData,
			Model model) {
		try {
			sessionService.saveSetupStockroom(sessionId, formData);
			return "redirect:/admin/setup/" + sessionId + "/wells";
		} catch (Exception e) {
			InventorySession session = sessionService.getSession(sessionId);
			model.addAttribute("session", session);
			// model.addAttribute("products", productService.getAllActiveProducts());
			model.addAttribute("existingStock", sessionService.getSetupStockroomData(sessionId));
			model.addAttribute("error", e.getMessage());
			return "admin/setup-stockroom";
		}
	}

	@GetMapping("/{sessionId}/wells")
	public String showSetupWells(@PathVariable Long sessionId, Model model) {
		InventorySession session = sessionService.getSession(sessionId);
		model.addAttribute("session", session);
		model.addAttribute("sessionId", sessionId);
		// model.addAttribute("products", productService.getAllActiveProducts());
		model.addAttribute("wellNames", sessionService.getWellNamesForBar(session.getBar().getBarId()));
		model.addAttribute("existingStock", sessionService.getSetupWellsData(sessionId));
		return "admin/setup-wells";
	}

	@PostMapping("/{sessionId}/wells")
	public String saveSetupWells(@PathVariable Long sessionId, @RequestParam Map<String, String> formData) {
		sessionService.saveSetupWells(sessionId, formData);
		return "redirect:/admin/setup/" + sessionId + "/confirm";
	}

	@GetMapping("/{sessionId}/confirm")
	public String showSetupConfirm(@PathVariable Long sessionId, Model model) {
		InventorySession session = sessionService.getSession(sessionId);
		model.addAttribute("session", session);
		model.addAttribute("sessionId", sessionId);
		model.addAttribute("stockroomData", sessionService.getSetupStockroomData(sessionId));
		model.addAttribute("wellsData", sessionService.getSetupWellsData(sessionId));
		// model.addAttribute("products", productService.getAllActiveProducts());
		model.addAttribute("wellNames", sessionService.getWellNamesForBar(session.getBar().getBarId()));
		return "admin/setup-confirm";
	}

	@PostMapping("/{sessionId}/finalize")
	public String finalizeSetup(@PathVariable Long sessionId) {
		sessionService.finalizeSetupSession(sessionId);
		return "redirect:/dashboard?setupComplete=true";
	}
}