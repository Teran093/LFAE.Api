package com.lfae.api.controllers;

import com.lfae.api.models.dto.CountryResponse;
import com.lfae.api.services.PublicCountryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The countries for the website and the church form: anyone reads them; owners change them in the dashboard. */
@RestController
@RequestMapping("/api/countries")
public class CountryController {

    private final PublicCountryService publicCountryService;

    public CountryController(PublicCountryService publicCountryService) {
        this.publicCountryService = publicCountryService;
    }

    /** Every country with its name in ?lang=es, sorted by that name. */
    @GetMapping
    public List<CountryResponse> getCountries(@RequestParam(required = false) String lang) {
        return publicCountryService.findAll(lang);
    }
}
