package com.barinventory.inventory.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.barinventory.common.service.BarService;
import com.barinventory.inventory.entity.InventorySession;
import com.barinventory.inventory.service.InventorySessionService;

import lombok.RequiredArgsConstructor;

@Controller
@RequestMapping("/sessions")
@RequiredArgsConstructor
public class InventorySessionController {

	private final InventorySessionService sessionService;
	private final BarService barService;

	@GetMapping("/{barId}")
	public String listSessions(@PathVariable Long barId, Model model) {
		model.addAttribute("sessions", sessionService.getSessionsByBar(barId));
		model.addAttribute("bar", barService.getBarById(barId));
		return "owner/sessions/list";
	}

	@GetMapping("/{barId}/new")
	public String newSessionForm(@PathVariable Long barId, Model model) {
		model.addAttribute("bar", barService.getBarById(barId));
		return "owner/sessions/new";
	}

	@PostMapping("/{barId}/new")
	public String createSession(@PathVariable Long barId, @RequestParam String shiftType,
			@RequestParam(required = false) String notes) {
		InventorySession inv = sessionService.initializeSession(barId, shiftType, notes);
		return "redirect:/stockroom/" + inv.getSessionId();
	}
}