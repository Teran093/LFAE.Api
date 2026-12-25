package com.lfae.api.models.dto;

/** A church's own contact. Any field can be null: a contact may have only an email, for example. */
public record ChurchContactResponse(
        String name,
        String email,
        String phone
) {
}
