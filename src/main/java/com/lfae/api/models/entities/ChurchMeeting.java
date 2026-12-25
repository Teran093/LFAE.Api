package com.lfae.api.models.entities;

import jakarta.persistence.*;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.UUID;

/** A weekly meeting of one church: its type, the day and the start time (the church's local time). */
@Entity
@Table(name = "church_meetings")
public class ChurchMeeting {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "church_id", nullable = false, updatable = false)
    private Church church;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "meeting_type_id", nullable = false)
    private MeetingType meetingType;

    @Convert(converter = WeekdayConverter.class)
    @Column(name = "weekday", nullable = false)
    private DayOfWeek weekday;

    @Column(name = "start_time", nullable = false)
    private LocalTime startTime;

    protected ChurchMeeting() {
    }

    public ChurchMeeting(Church church, MeetingType meetingType, DayOfWeek weekday, LocalTime startTime) {
        this.church = church;
        this.meetingType = meetingType;
        this.weekday = weekday;
        this.startTime = startTime;
    }

    public UUID getId() {
        return id;
    }

    public Church getChurch() {
        return church;
    }

    public MeetingType getMeetingType() {
        return meetingType;
    }

    public DayOfWeek getWeekday() {
        return weekday;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public void setMeetingType(MeetingType meetingType) {
        this.meetingType = meetingType;
    }

    public void setWeekday(DayOfWeek weekday) {
        this.weekday = weekday;
    }

    public void setStartTime(LocalTime startTime) {
        this.startTime = startTime;
    }
}
