package com.lfae.api.models.dto;

import jakarta.validation.constraints.NotNull;

/** Puts an event on the website (true) or takes it off, back to a draft (false). */
public record PublishRequest(@NotNull Boolean published) {
}
