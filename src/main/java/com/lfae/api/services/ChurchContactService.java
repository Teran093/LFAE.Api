package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.models.dto.ChurchContactRequest;
import com.lfae.api.models.dto.ConsentResponse;
import com.lfae.api.models.dto.DashboardChurchContactResponse;
import com.lfae.api.models.dto.NewConsentRequest;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.Consent;
import com.lfae.api.repositories.ConsentRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * A church's contact and the consent that allows publishing it. DashboardChurchService calls it while
 * saving the form, in its transaction: check first, then apply.
 */
@Service
public class ChurchContactService {

    // The ministry's churches are on this time or an hour behind (Portugal), so their "today" always counts
    private static final ZoneId MINISTRY_ZONE = ZoneId.of("Europe/Madrid");

    private final ConsentRepository consentRepository;
    private final Clock clock;

    public ChurchContactService(ConsentRepository consentRepository, Clock clock) {
        this.consentRepository = consentRepository;
        this.clock = clock;
    }

    /**
     * Refuses a contact nobody gave permission to publish. Changes nothing.
     *
     * @param church the church as stored, or null when it's being created
     * @param sent   the form's contact, or null for none
     */
    public void check(Church church, ChurchContactRequest sent) {
        if (sent == null) {
            return;
        }
        if (sent.newConsent() == null) {
            if (needsNewConsent(church, sent)) {
                throw new BusinessValidationException(
                        "A new contact, email or phone needs the person's consent to be published",
                        "CONTACT_CONSENT_REQUIRED");
            }
            return;
        }
        LocalDate today = LocalDate.now(clock.withZone(MINISTRY_ZONE));
        if (sent.newConsent().givenAt().isAfter(today)) {
            throw new BusinessValidationException(
                    "The consent can't have been given in the future", "CONSENT_DATE_IN_FUTURE");
        }
    }

    /** Whether saving this contact would change nothing. A new consent is always a change. */
    public boolean isUnchanged(Church church, ChurchContactRequest sent) {
        if (sent == null) {
            return !hasContact(church);
        }
        return sent.newConsent() == null
                && Objects.equals(church.getContactName(), sent.name())
                && Objects.equals(church.getContactEmail(), sent.email())
                && Objects.equals(church.getContactPhone(), sent.phone());
    }

    /** Saves the contact and its consent; no contact deletes the data and withdraws the consent. */
    public void apply(UUID actorId, Church church, ChurchContactRequest sent, Instant now) {
        if (sent == null) {
            Optional<Consent> current = currentConsent(church);
            if (current.isPresent()) {
                current.get().withdraw(actorId, now);
            }
            church.setContact(null, null, null);
            return;
        }

        church.setContact(sent.name(), sent.email(), sent.phone());
        NewConsentRequest consent = sent.newConsent();
        if (consent != null) {
            // The current one stops counting now, so the housekeeping can delete it in time
            Optional<Consent> current = currentConsent(church);
            if (current.isPresent()) {
                current.get().end(now);
            }
            consentRepository.save(
                    Consent.forChurchContact(church, consent.givenAt(), consent.note(), actorId, now));
        }
    }

    /**
     * The contact for the dashboard form, with its current consent; null when the church has none.
     *
     * @param showNote false for contributors: the note can say where a signed paper is kept
     */
    public DashboardChurchContactResponse toResponse(Church church, boolean showNote) {
        if (!hasContact(church)) {
            return null;
        }
        ConsentResponse consent = null;
        Optional<Consent> current = currentConsent(church);
        if (current.isPresent()) {
            String note = null;
            if (showNote) {
                note = current.get().getNote();
            }
            consent = new ConsentResponse(current.get().getGivenAt(), note, current.get().getRecordedAt());
        }
        return new DashboardChurchContactResponse(
                church.getContactName(), church.getContactEmail(), church.getContactPhone(), consent);
    }

    // A new name alone needs none (a fixed typo), nor does removing the email or the phone (less is published)
    private boolean needsNewConsent(Church church, ChurchContactRequest sent) {
        if (church == null) {
            return true;
        }
        boolean newEmail = sent.email() != null && !sent.email().equals(church.getContactEmail());
        boolean newPhone = sent.phone() != null && !isSamePhone(sent.phone(), church.getContactPhone());
        if (newEmail || newPhone) {
            return true;
        }
        return currentConsent(church).isEmpty();
    }

    // "+351 912 345 678" and "+351912345678" are the same number, only written differently
    private static boolean isSamePhone(String sent, String stored) {
        if (stored == null) {
            return false;
        }
        return onlyDigits(sent).equals(onlyDigits(stored));
    }

    private static String onlyDigits(String phone) {
        return phone.replaceAll("[^0-9+]", "");
    }

    // Only the newest one counts, and only while it isn't withdrawn
    private Optional<Consent> currentConsent(Church church) {
        return consentRepository.findFirstByChurch_IdOrderByRecordedAtDesc(church.getId())
                .filter(consent -> !consent.isWithdrawn());
    }

    private static boolean hasContact(Church church) {
        return church.getContactName() != null
                || church.getContactEmail() != null
                || church.getContactPhone() != null;
    }
}
