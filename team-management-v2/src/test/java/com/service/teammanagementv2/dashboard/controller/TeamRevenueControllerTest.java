package com.service.teammanagementv2.dashboard.controller;

import com.service.teammanagementv2.common.api.DataResponseAdvice;
import com.service.teammanagementv2.common.api.DataResponseFactory;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.exception.GlobalExceptionHandler;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.CurrentUserProvider;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.contract.repository.ContractRepository;
import com.service.teammanagementv2.contract.service.RevenueCalculator;
import com.service.teammanagementv2.dashboard.service.TeamRevenueService;
import com.service.teammanagementv2.user.repository.TeamRepository;
import com.service.teammanagementv2.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TeamRevenueControllerTest {
    private final CurrentUserProvider actor = mock(CurrentUserProvider.class);
    private final ContractRepository contracts = mock(ContractRepository.class);
    private final TeamRepository teams = mock(TeamRepository.class);
    private final TeamRevenueService service = new TeamRevenueService(contracts,teams,mock(UserAccountRepository.class),
            new RevenueCalculator(),Clock.fixed(Instant.parse("2026-10-26T00:00:00Z"),ZoneOffset.UTC));
    private final DataResponseFactory responses = new DataResponseFactory();
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new TeamRevenueController(service,actor))
            .setControllerAdvice(new DataResponseAdvice(responses, new MockHttpServletRequest("GET", "/service/dashboard/team-revenue")),new GlobalExceptionHandler(responses)).build();

    @Test
    void returnsStandardEnvelopeWithDecimalStringsAndDefaultSixthBasedPeriod() throws Exception {
        when(actor.getRequiredUser()).thenReturn(new CurrentUser(1L,"admin",UserRole.ADMIN,null));
        mvc.perform(get("/service/dashboard/team-revenue"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.periodStart").value("2026-10-06"))
                .andExpect(jsonPath("$.data.periodEndExclusive").value("2026-11-06"))
                .andExpect(jsonPath("$.data.totalRevenue").value("0.00"))
                .andExpect(jsonPath("$.data.teams").isEmpty());
    }

    @Test
    void leaderCannotRequestAllTeamsOrGuessAnotherTeamId() throws Exception {
        when(actor.getRequiredUser()).thenReturn(new CurrentUser(2L,"leader",UserRole.LEADER,1L));
        mvc.perform(get("/service/dashboard/team-revenue").param("periodStart","2026-10-06"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ERROR.AUTH.FORBIDDEN"));
        mvc.perform(get("/service/dashboard/team-revenue/2").param("periodStart","2026-10-06"))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ERROR.AUTH.FORBIDDEN"));
        verifyNoInteractions(contracts,teams);
    }

    @Test
    void unauthenticatedRequestsReturn401() throws Exception {
        when(actor.getRequiredUser()).thenThrow(new BusinessException(ErrorCode.AUTH_UNAUTHORIZED));
        mvc.perform(get("/service/dashboard/team-revenue"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value("ERROR"));
        verifyNoInteractions(contracts,teams);
    }

    @Test
    void malformedDateAndWrongCycleReturn400() throws Exception {
        when(actor.getRequiredUser()).thenReturn(new CurrentUser(1L,"admin",UserRole.ADMIN,null));
        mvc.perform(get("/service/dashboard/team-revenue").param("periodStart","wrong-date")).andExpect(status().isBadRequest());
        mvc.perform(get("/service/dashboard/team-revenue").param("periodStart","2026-10-10"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("ERROR.PAYROLL.PERIOD_INVALID"));
        verifyNoInteractions(contracts,teams);
    }
}
