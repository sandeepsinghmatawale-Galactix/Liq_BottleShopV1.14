package com.barinventory.inventory.controller;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;

import com.barinventory.admin.entity.Bar;
import com.barinventory.admin.entity.Role;
import com.barinventory.admin.entity.User;
import com.barinventory.admin.repository.BarRepository;
import com.barinventory.common.controller.BaseBarController;
import com.barinventory.inventory.service.InventorySessionService;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Controller
@RequestMapping("/owner")
@RequiredArgsConstructor
@Slf4j
public class OwnerDashboardController extends BaseBarController {
    
    private final BarRepository barRepository;
    private final InventorySessionService sessionService;
    
   
    @GetMapping("/dashboard")
    public String dashboard(@AuthenticationPrincipal User user,
                            HttpSession httpSession,
                            Model model) {

        Long barId = requireBar(httpSession);
        Bar bar = barRepository.findById(barId).orElseThrow();

        model.addAttribute("username", user.getName());
        model.addAttribute("bar", bar);
        model.addAttribute("recentSessions", sessionService.getRecentSessions(barId, 10));

        // ✅ ROLE-BASED ROUTING

        if (user.getRole() == Role.ADMIN) {
            return "admin/dashboard";
        }

        if (user.getRole() == Role.BAR_OWNER) {
            return "owner/owner-dashboard";
        }

        throw new RuntimeException("Unauthorized role: " + user.getRole());
    }
}