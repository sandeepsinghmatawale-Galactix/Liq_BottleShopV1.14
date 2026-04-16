package com.barinventory.admin.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.barinventory.admin.entity.Bar;
import com.barinventory.common.service.BarService;
import com.barinventory.common.service.PricingService;
import com.barinventory.inventory.repository.BarWellRepository;

import lombok.RequiredArgsConstructor;

@Controller
@RequestMapping("/admin/bars")
@RequiredArgsConstructor
public class AdminBarManagementController {

	private final BarService barService;

	private final PricingService pricingService;
	private final BarWellRepository barWellRepository;

	@GetMapping("/register")
	public String showRegisterBar(Model model) {
		model.addAttribute("barTypes", List.of("STANDALONE", "HOTEL_BAR", "RESTAURANT_BAR", "CLUB", "OTHER"));
		model.addAttribute("shiftConfigs", List.of("SINGLE", "DOUBLE"));
		return "admin/bar-register";
	}

	@PostMapping("/register")
	public String saveRegisterBar(@RequestParam Map<String, String> form) {
		Bar bar = Bar.builder().barName(form.get("barName")).barType(form.get("barType"))
				.ownerName(form.get("ownerName")).contactNumber(form.get("contactNumber")).email(form.get("email"))
				.addressLine(form.get("addressLine")).city(form.get("city")).state(form.get("state"))
				.pinCode(form.get("pinCode")).licenseNumber(form.get("licenseNumber"))
				.licenseType(form.get("licenseType"))
				.licenseExpiryDate(form.get("licenseExpiryDate") != null && !form.get("licenseExpiryDate").isEmpty()
						? LocalDate.parse(form.get("licenseExpiryDate"))
						: null)
				.gstin(form.get("gstin")).shiftConfig(form.get("shiftConfig"))
				.openingDate(form.get("openingDate") != null && !form.get("openingDate").isEmpty()
						? LocalDate.parse(form.get("openingDate"))
						: null)
				.active(false).setupComplete(false).onboardingStep("WELL_CONFIG").build();

		Bar saved = barService.createBar(bar);
		return "redirect:/admin/bars/" + saved.getBarId() + "/wells-config";
	}

	@GetMapping("/{barId}/wells-config")
	public String showWellsConfig(@PathVariable Long barId, Model model) {
		model.addAttribute("bar", barService.getBarById(barId));
		model.addAttribute("existingWells", barWellRepository.findByBarBarIdAndActiveTrue(barId));
		return "admin/bar-wells-config";
	}

	@PostMapping("/{barId}/wells-config")
	public String saveWellsConfig(@PathVariable Long barId, @RequestParam Map<String, String> form) {
		barService.saveWellsConfig(barId, form);
		barService.updateOnboardingStep(barId, "PRICING");
		return "redirect:/admin/bars/" + barId + "/pricing";
	}

	@GetMapping("/{barId}/pricing")
	public String showPricing(@PathVariable Long barId, Model model) {
		model.addAttribute("bar", barService.getBarById(barId));
		// model.addAttribute("products", productService.getAllActiveProducts());
		model.addAttribute("existingPrices", pricingService.getPricesForBar(barId));
		return "admin/bar-pricing";
	}

	@PostMapping("/{barId}/pricing")
	public String savePricing(@PathVariable Long barId, @RequestParam Map<String, String> form) {
		pricingService.savePricesFromForm(barId, form);
		barService.updateOnboardingStep(barId, "OPENING_STOCK");
		return "redirect:/admin/bars/" + barId + "/setup";
	}

	@PostMapping("/{barId}/activate")
	public String activateBar(@PathVariable Long barId, RedirectAttributes redirectAttributes) {
		barService.activateBar(barId);
		redirectAttributes.addFlashAttribute("success", "Bar activated successfully");
		return "redirect:/admin/dashboard";
	}

	@PostMapping("/{barId}/hide")
	public String hideBar(@PathVariable Long barId, RedirectAttributes redirectAttributes) {
		barService.hideBar(barId);
		redirectAttributes.addFlashAttribute("success", "Bar hidden successfully");
		return "redirect:/admin/dashboard";
	}

	@PostMapping("/{barId}/unhide")
	public String unhideBar(@PathVariable Long barId, RedirectAttributes redirectAttributes) {
		barService.unhideBar(barId);
		redirectAttributes.addFlashAttribute("success", "Bar unhidden successfully");
		return "redirect:/admin/dashboard";
	}
}