package com.lfae.api.controllers;

import com.lfae.api.models.dto.DashboardCountryResponse;
import com.lfae.api.models.dto.DashboardCountrySummaryResponse;
import com.lfae.api.services.DashboardCountryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The countries in the dashboard: every signed-in user reads them, only owners change them (rules in SecurityConfig). */
@RestController
@RequestMapping("/api/dashboard/countries")
public class DashboardCountryController {

    private final DashboardCountryService dashboardCountryService;

    public DashboardCountryController(DashboardCountryService dashboardCountryService) {
        this.dashboardCountryService = dashboardCountryService;
    }

    /** Every country with all its names and how many churches it has, sorted by name in ?lang=es. */
    @GetMapping
    public List<DashboardCountrySummaryResponse> findAll(@RequestParam(required = false) String lang) {
        return dashboardCountryService.findAll(lang);
    }

    /** One country with every name, and the churches in it. */
    @GetMapping("/{code}")
    public DashboardCountryResponse findByCode(@PathVariable String code) {
        return dashboardCountryService.findByCode(code);
    }
}
