package com.lfae.api.controllers;

import com.lfae.api.models.dto.MeetingTypeRequest;
import com.lfae.api.models.dto.MeetingTypeResponse;
import com.lfae.api.models.dto.MeetingTypeSummaryResponse;
import com.lfae.api.models.dto.ReplaceMeetingTypeRequest;
import com.lfae.api.security.LfaeUser;
import com.lfae.api.services.MeetingTypeService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
import java.util.UUID;

/**
 * The meeting types catalog: every signed-in user reads it, owners and editors add types, and only
 * owners rename, replace or delete them (rules in SecurityConfig).
 */
@RestController
@RequestMapping("/api/dashboard/meeting-types")
public class MeetingTypeController {
    private final MeetingTypeService meetingTypeService;

    public MeetingTypeController(MeetingTypeService meetingTypeService) {
        this.meetingTypeService = meetingTypeService;
    }

    /** Every type in the dashboard's language (?lang=es), with how many churches use it. */
    @GetMapping
    public List<MeetingTypeSummaryResponse> findAll(@RequestParam(required = false) String lang) {
        return meetingTypeService.findAll(lang);
    }

    /** One type with every name, and the churches using it. */
    @GetMapping("/{id}")
    public MeetingTypeResponse findById(@PathVariable UUID id) {
        return meetingTypeService.findById(id);
    }

    /** 201 with Location pointing to the new type, usable at once in every church's form. */
    @PostMapping
    public ResponseEntity<MeetingTypeResponse> create(
            @AuthenticationPrincipal LfaeUser currentUser,
            @Valid @RequestBody MeetingTypeRequest request
    ) {
        MeetingTypeResponse created = meetingTypeService.create(currentUser.id(), request);
        return ResponseEntity.created(URI.create("/api/dashboard/meeting-types/" + created.id())).body(created);
    }

    /** Saves every name; every church using the type shows them at once. */
    @PutMapping("/{id}")
    public MeetingTypeResponse update(
            @AuthenticationPrincipal LfaeUser currentUser,
            @PathVariable UUID id,
            @Valid @RequestBody MeetingTypeRequest request
    ) {
        return meetingTypeService.update(currentUser.id(), id, request);
    }

    /** Moves every meeting of this type to the replacement, then deletes this type. */
    @PostMapping("/{id}/replace")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void replace(
            @AuthenticationPrincipal LfaeUser currentUser,
            @PathVariable UUID id,
            @Valid @RequestBody ReplaceMeetingTypeRequest request
    ) {
        meetingTypeService.replace(currentUser.id(), id, request.replacementId());
    }

    /** Deletes a type nobody uses; 409 MEETING_TYPE_IN_USE otherwise. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal LfaeUser currentUser, @PathVariable UUID id) {
        meetingTypeService.delete(currentUser.id(), id);
    }
}
