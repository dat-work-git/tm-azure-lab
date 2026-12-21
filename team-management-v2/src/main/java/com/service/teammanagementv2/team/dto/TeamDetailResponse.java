package com.service.teammanagementv2.team.dto;

import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.dto.UserSummaryResponse;
import lombok.Getter;

import java.util.List;

@Getter
public class TeamDetailResponse {

    private final TeamResponse team;
    private final UserSummaryResponse leader;
    private final List<UserSummaryResponse> members;

    public TeamDetailResponse(Team team, UserSummaryResponse leader, List<UserSummaryResponse> members) {
        this.team = new TeamResponse(team);
        this.leader = leader;
        this.members = members;
    }
}
