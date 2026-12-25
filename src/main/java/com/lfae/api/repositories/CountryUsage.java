package com.lfae.api.repositories;

/** How many churches are in one country, read for every country in one query. */
public record CountryUsage(String countryCode, Long churchCount) {
}
