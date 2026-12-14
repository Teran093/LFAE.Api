package com.lfae.api.repositories;

import com.lfae.api.models.entities.Church;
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

    /** The churches with a meeting of this type, for the catalog page and the "in use" error. */
    @Query("select distinct m.church from ChurchMeeting m where m.meetingType.id = :typeId")
    List<Church> findChurchesUsing(UUID typeId);
}
