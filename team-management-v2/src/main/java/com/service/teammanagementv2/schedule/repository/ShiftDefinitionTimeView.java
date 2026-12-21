package com.service.teammanagementv2.schedule.repository;

public interface ShiftDefinitionTimeView {

    Long getId();

    String getCode();

    String getName();

    String getStartTime();

    String getEndTime();
}
