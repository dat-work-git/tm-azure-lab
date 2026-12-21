package com.service.teammanagementv2.team.dto;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.service.teammanagementv2.user.domain.Team;
import lombok.Getter;

@Getter
public class TeamResponse {

    private final Long id;
    private final String code;
    private final String name;
    private final String description;
    private final String status;
    private final Long version;
    private final Long leaderUserId;

    public TeamResponse(Team team) {
        this(team.getId(), team.getCode(), team.getName(), team.getDescription(), team.getStatus(),
                team.getVersion(), team.getLeader() == null ? null : team.getLeader().getId());
    }

    @JsonCreator
    public TeamResponse(
            @JsonProperty("id") Long id,
            @JsonProperty("code") String code,
            @JsonProperty("name") String name,
            @JsonProperty("description") String description,
            @JsonProperty("status") String status,
            @JsonProperty("version") Long version,
            @JsonProperty("leaderUserId") Long leaderUserId
    ) {
        this.id = id;
        this.code = code;
        this.name = name;
        this.description = description;
        this.status = status;
        this.version = version;
        this.leaderUserId = leaderUserId;
    }
}
