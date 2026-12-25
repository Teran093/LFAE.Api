package com.lfae.api.controllers;

import com.lfae.api.models.dto.ChurchDetailResponse;
import com.lfae.api.models.dto.ChurchSummaryResponse;
import com.lfae.api.services.PublicChurchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The churches for the public website: anyone can read them, nobody writes here (the dashboard has its own routes). */
@RestController
@RequestMapping("/api/churches")
public class ChurchController {

    private final PublicChurchService publicChurchService;

    public ChurchController(PublicChurchService publicChurchService) {
        this.publicChurchService = publicChurchService;
    }

    /** Every church not in the trash; ?country=PT filters by country, ?lang=es picks the language. */
    @GetMapping
    public List<ChurchSummaryResponse> getChurches(
            @RequestParam(required = false) String country,
            @RequestParam(required = false) String lang) {
        return publicChurchService.findAll(country, lang);
    }

    /** One church's page; 404 if the slug is unknown or the church is in the trash. */
    @GetMapping("/{slug}")
    public ChurchDetailResponse getChurch(
            @PathVariable String slug,
            @RequestParam(required = false) String lang) {
        return publicChurchService.findBySlug(slug, lang);
    }
}
