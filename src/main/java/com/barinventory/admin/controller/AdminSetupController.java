package com.barinventory.admin.controller;

import java.util.Optional;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import com.barinventory.common.service.BarService;
import com.barinventory.inventory.entity.InventorySession;
import com.barinventory.inventory.service.InventorySessionService;

import lombok.RequiredArgsConstructor;

@Controller
@RequestMapping("/admin/setup")
@RequiredArgsConstructor
public class AdminSetupController {

	private final InventorySessionService sessionService;

	private final BarService barService;

	@GetMapping("/{barId}/setup")
	public String showSetupLanding(@PathVariable Long barId, Model model) {
		model.addAttribute("bar", barService.getBarById(barId));
		Optional<InventorySession> existing = sessionService.getSetupSession(barId);
		model.addAttribute("setupSession", existing.orElse(null));
		return "admin/setup-landing";
	}

	@PostMapping("/{barId}/activate")
	public String activateBar(@PathVariable Long barId) {
		barService.activateBar(barId);
		return "redirect:/dashboard?activated=" + barId;
	}
}