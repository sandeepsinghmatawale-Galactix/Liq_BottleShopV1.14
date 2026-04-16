package com.barinventory.admin.controller;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import com.barinventory.admin.entity.Bar;
import com.barinventory.admin.entity.Role;
import com.barinventory.admin.entity.User;
import com.barinventory.admin.repository.BarRepository;
import com.barinventory.admin.repository.UserRepository;
import com.barinventory.common.controller.BaseBarController;
import com.barinventory.common.service.BarService;

import lombok.RequiredArgsConstructor;

@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminDashboardController extends BaseBarController {

 
	private final BarService barService;


    private final BarRepository barRepository;
    private final UserRepository userRepository;
 
    @GetMapping("/login")
    public String showLogin() {
        return "login";
    }
 
    @GetMapping("/")
    public String redirectToDashboard(Authentication authentication) {
        if (authentication != null && authentication.isAuthenticated()) {
        	return "redirect:/admin/dashboard";
        }
        return "redirect:/login";
    }
 
    @GetMapping("/dashboard")
    public String showDashboard(@AuthenticationPrincipal User currentUser, Model model) {
        if (currentUser == null) {
            return "redirect:/login";
        }
 
        model.addAttribute("user", currentUser);
        model.addAttribute("username", currentUser.getName());
        model.addAttribute("role", currentUser.getRole());
 
        if (currentUser.getRole() == Role.ADMIN) {
            var bars = barRepository.findAll();
            model.addAttribute("bars", bars);
            model.addAttribute("totalBars", bars.size());
            model.addAttribute("totalUsers", userRepository.count());
            return "admin/dashboard";
        }
 
        Long barId = currentUser.getBarId();
        if (barId == null) {
            return "redirect:/login?error=bar_not_assigned";
        }
 
        Bar bar = barRepository.findById(barId).orElse(null);
        if (bar == null) {
            return "redirect:/login?error=invalid_bar";
        }
 
        model.addAttribute("bar", bar);
        model.addAttribute("barId", barId);
 
        if (currentUser.getRole() == Role.BAR_OWNER) {
            long staffCount = userRepository.countUsersByBarAndRole(barId, Role.BAR_STAFF);
            model.addAttribute("staffCount", staffCount);
        }
 
          return "admin/dashboard";
    }
}