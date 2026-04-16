package com.barinventory.reporting.controller;
 

import java.time.LocalDateTime;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import com.barinventory.common.service.BarService;
import com.barinventory.common.service.ReportService;

import lombok.RequiredArgsConstructor;

@Controller
@RequestMapping("/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;
    private final BarService barService;

    @GetMapping("/{barId}/daily")
    public String dailyReport(@PathVariable Long barId,
            @RequestParam(required = false) String date, Model model) {
        LocalDateTime reportDate = date != null ? LocalDateTime.parse(date) : LocalDateTime.now();
        model.addAttribute("bar", barService.getBarById(barId));
        model.addAttribute("report", reportService.getDailySalesReport(barId, reportDate));
        return "reports/daily";
    }
}