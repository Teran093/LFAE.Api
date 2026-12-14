package com.lfae.api.models.entities;

/** Any row of texts written in one language, so the same code can pick the right one for every resource. */
public interface Translation {
    Language getLanguage();
}
