package com.lfae.api.services;

import com.lfae.api.exceptions.BusinessValidationException;
import com.lfae.api.models.dto.ChurchMeetingRequest;
import com.lfae.api.models.dto.ChurchMeetingResponse;
import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchMeeting;
import com.lfae.api.models.entities.MeetingType;
import com.lfae.api.repositories.MeetingTypeRepository;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * A church's weekly meetings. DashboardChurchService calls it while saving the form, in its
 * transaction: findTypes checks the list first, then apply saves it.
 */
@Service
public class ChurchMeetingService {

    private final MeetingTypeRepository meetingTypeRepository;

    public ChurchMeetingService(MeetingTypeRepository meetingTypeRepository) {
        this.meetingTypeRepository = meetingTypeRepository;
    }

    /**
     * The types the form's meetings use, by id. Refuses an unknown type and the same meeting twice.
     * Changes nothing.
     */
    public Map<UUID, MeetingType> findTypes(List<ChurchMeetingRequest> sent) {
        Map<UUID, MeetingType> types = new HashMap<>();
        Set<MeetingKey> seen = new HashSet<>();
        for (ChurchMeetingRequest meeting : sent) {
            UUID typeId = meeting.meetingTypeId();
            if (!types.containsKey(typeId)) {
                MeetingType type = meetingTypeRepository.findById(typeId)
                        .orElseThrow(() -> new BusinessValidationException(
                                "Unknown meeting type: " + typeId, "UNKNOWN_MEETING_TYPE"));
                types.put(typeId, type);
            }
            boolean added = seen.add(MeetingKey.of(meeting));
            if (!added) {
                throw new BusinessValidationException(
                        "The same meeting is sent twice", "DUPLICATE_MEETING");
            }
        }
        return types;
    }

    /** Whether the form's meetings are exactly the stored ones, in any order. */
    public boolean isUnchanged(Church church, List<ChurchMeetingRequest> sent) {
        return storedKeys(church).equals(sentKeys(sent));
    }

    /**
     * Makes the church's meetings match the form. A meeting kept as it was keeps its row; the rest
     * are added or deleted.
     *
     * @param types what findTypes returned for the same list
     */
    public void apply(Church church, List<ChurchMeetingRequest> sent, Map<UUID, MeetingType> types) {
        Set<MeetingKey> wanted = sentKeys(sent);
        church.getMeetings().removeIf(stored -> !wanted.contains(MeetingKey.of(stored)));

        Set<MeetingKey> kept = storedKeys(church);
        for (MeetingKey key : wanted) {
            if (!kept.contains(key)) {
                MeetingType type = types.get(key.typeId());
                church.getMeetings().add(new ChurchMeeting(church, type, key.weekday(), key.startTime()));
            }
        }
    }

    /** The meetings for the church form, Monday first and then by time, as the website lists them. */
    public List<ChurchMeetingResponse> toResponse(Church church) {
        List<ChurchMeeting> sorted = new ArrayList<>(church.getMeetings());
        sorted.sort(Comparator.comparing(ChurchMeeting::getWeekday).thenComparing(ChurchMeeting::getStartTime));

        List<ChurchMeetingResponse> result = new ArrayList<>();
        for (ChurchMeeting meeting : sorted) {
            String weekday = meeting.getWeekday().name().toLowerCase(Locale.ROOT);
            result.add(new ChurchMeetingResponse(meeting.getMeetingType().getId(), weekday, meeting.getStartTime()));
        }
        return result;
    }

    private static Set<MeetingKey> storedKeys(Church church) {
        Set<MeetingKey> keys = new HashSet<>();
        for (ChurchMeeting meeting : church.getMeetings()) {
            keys.add(MeetingKey.of(meeting));
        }
        return keys;
    }

    private static Set<MeetingKey> sentKeys(List<ChurchMeetingRequest> sent) {
        Set<MeetingKey> keys = new HashSet<>();
        for (ChurchMeetingRequest meeting : sent) {
            keys.add(MeetingKey.of(meeting));
        }
        return keys;
    }

    // What makes a meeting unique in a church, as the table's constraint says: type, day and time
    private record MeetingKey(UUID typeId, DayOfWeek weekday, LocalTime startTime) {

        static MeetingKey of(ChurchMeetingRequest meeting) {
            return new MeetingKey(meeting.meetingTypeId(), meeting.toDayOfWeek(), meeting.startTime());
        }

        static MeetingKey of(ChurchMeeting meeting) {
            return new MeetingKey(meeting.getMeetingType().getId(), meeting.getWeekday(), meeting.getStartTime());
        }
    }
}
