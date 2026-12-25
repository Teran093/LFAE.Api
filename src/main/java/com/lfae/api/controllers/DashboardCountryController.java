package com.lfae.api.controllers;

import com.lfae.api.models.dto.CountryNamesRequest;
import com.lfae.api.models.dto.CountryRequest;
import com.lfae.api.models.dto.DashboardCountryResponse;
import com.lfae.api.models.dto.DashboardCountrySummaryResponse;
import com.lfae.api.security.LfaeUser;
import com.lfae.api.services.DashboardCountryService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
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

    /** The ISO codes not added yet, for the "Add country" select; the browser names them. */
    @GetMapping("/available")
    public List<String> findAvailableCodes() {
        return dashboardCountryService.findAvailableCodes();
    }

    /** One country with every name, and the churches in it. */
    @GetMapping("/{code}")
    public DashboardCountryResponse findByCode(@PathVariable String code) {
        return dashboardCountryService.findByCode(code);
    }

    /** 201 with Location pointing to the new country, usable at once in every church's form. */
    @PostMapping
    public ResponseEntity<DashboardCountryResponse> create(
            @AuthenticationPrincipal LfaeUser currentUser,
            @Valid @RequestBody CountryRequest request
    ) {
        DashboardCountryResponse created = dashboardCountryService.create(currentUser.id(), request);
        return ResponseEntity.created(URI.create("/api/dashboard/countries/" + created.code())).body(created);
    }

    /** Saves every name; the code can't change. The website shows the new names at once. */
    @PutMapping("/{code}")
    public DashboardCountryResponse update(
            @AuthenticationPrincipal LfaeUser currentUser,
            @PathVariable String code,
            @Valid @RequestBody CountryNamesRequest request
    ) {
        return dashboardCountryService.update(currentUser.id(), code, request);
    }

    /** Deletes a country no church uses; 409 COUNTRY_IN_USE otherwise, the trash included. */
    @DeleteMapping("/{code}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal LfaeUser currentUser, @PathVariable String code) {
        dashboardCountryService.delete(currentUser.id(), code);
    }
}
