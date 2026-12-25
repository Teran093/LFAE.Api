package com.lfae.api.repositories;

import com.lfae.api.models.entities.Church;
import com.lfae.api.models.entities.ChurchMeeting;
import com.lfae.api.models.entities.MeetingType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

/** Reads and writes the meeting types catalog, and tells which churches use each type. */
public interface MeetingTypeRepository extends JpaRepository<MeetingType, UUID> {
    /**
     * How many churches have a meeting of this type. Churches in the trash count too: their meetings
     * still block deleting the type.
     */
    @Query("select count(distinct m.church) from ChurchMeeting m where m.meetingType.id = :typeId")
    long countChurchesUsing(UUID typeId);

    /** The church count of every type that has meetings; a type nobody uses isn't in the list. */
    @Query("select new com.lfae.api.repositories.MeetingTypeUsage(m.meetingType.id, count(distinct m.church))"
            + " from ChurchMeeting m group by m.meetingType.id")
    List<MeetingTypeUsage> countChurchesPerType();

    /**
     * The types that already have this name in any language, ignoring case. Stricter than the table's
     * index (per language): a list falling back to English could otherwise show two types with one name.
     * The name must come trimmed.
     */
    @Query("select distinct t.meetingType.id from MeetingTypeTranslation t where lower(t.name) = lower(:name)")
    List<UUID> findIdsByName(String name);

    /** Every meeting of this type, in any church (the trash included), for "Replace with…". */
    @Query("select m from ChurchMeeting m join fetch m.church where m.meetingType.id = :typeId")
    List<ChurchMeeting> findMeetingsOfType(UUID typeId);

    /** The churches with a meeting of this type, for the catalog page and the "in use" error. */
    @Query("select distinct m.church from ChurchMeeting m where m.meetingType.id = :typeId")
    List<Church> findChurchesUsing(UUID typeId);
}
