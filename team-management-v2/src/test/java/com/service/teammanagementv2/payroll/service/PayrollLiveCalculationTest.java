package com.service.teammanagementv2.payroll.service;

import com.service.teammanagementv2.audit.service.AuditService;
import com.service.teammanagementv2.common.exception.BusinessException;
import com.service.teammanagementv2.common.exception.ErrorCode;
import com.service.teammanagementv2.common.security.CurrentUser;
import com.service.teammanagementv2.common.security.UserRole;
import com.service.teammanagementv2.contract.service.RevenueCalculator;
import com.service.teammanagementv2.payroll.dto.PayrollDtos;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class PayrollLiveCalculationTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AuditService audit = mock(AuditService.class);
    private final CurrentUser admin = new CurrentUser(1L, "admin", UserRole.ADMIN, null);
    private final Clock clock = Clock.fixed(Instant.parse("2026-10-23T03:00:00Z"), ZoneOffset.UTC);
    private final PayrollService service = new PayrollService(jdbc, new RevenueCalculator(), new PayrollCalculator(), audit, clock);
    private final Map<String,Object> period = new HashMap<>();
    private final List<Map<String,Object>> members = new ArrayList<>();
    private final Map<String,Object> contract = new HashMap<>();

    @BeforeEach
    void setup() {
        period.putAll(Map.of("id",3L,"period_start",LocalDate.of(2026,10,10),"period_end_exclusive",LocalDate.of(2026,11,10),
                "version",0L,"configuration_revision",1L));
        members.add(member(1L,"ADMIN",null,"DEPARTMENT_HEAD"));
        members.add(member(2L,"LEADER",7L,"LEADER"));
        members.add(member(3L,"USER",7L,"PERCENT_50"));
        members.add(member(4L,"USER",8L,"PERCENT_60"));
        contract.putAll(Map.of("id",100L,"version",1L,"owner_user_id",3L,"team_id",7L,"owner_role_at_close","USER",
                "closed_date",LocalDate.of(2026,10,20),"room_price",new BigDecimal("10000000.00"),
                "commission",new BigDecimal("10.00"),"discount_amount",new BigDecimal("0.00")));
        when(jdbc.queryForMap("SELECT * FROM app.payroll_periods WHERE id=?",3L)).thenReturn(period);
        when(jdbc.queryForList(contains("FROM app.payroll_period_members WHERE period_id=?"),eq(3L))).thenReturn(members);
        when(jdbc.queryForList(contains("FROM app.contracts c JOIN"),any(LocalDate.class),any(LocalDate.class))).thenReturn(List.of(contract));
    }

    @Test
    void repeatedViewsComputeLiveWithoutSavingRunsOrAuditEvents() {
        var first = service.preview(admin,3L,0,20,null,null);
        assertThat(first.isComplete()).isTrue();
        assertThat(first.getSummary().getRevenue()).isEqualTo("1000000.00");
        assertThat(first.getSummary().getTotalSalary()).isEqualTo("2900000.00");
        assertThat(first.getSummary().getRun()).isNull();
        assertThat(first.getPage().getContent()).allSatisfy(item -> {
            assertThat(item.getId()).isNull(); assertThat(item.getRunId()).isNull(); assertThat(item.getRevision()).isNull();
        });
        contract.put("room_price",new BigDecimal("20000000.00"));
        var second = service.preview(admin,3L,0,20,null,null);
        assertThat(second.getSummary().getRevenue()).isEqualTo("2000000.00");
        assertThat(second.getSummary().getTotalSalary()).isEqualTo("3400000.00");
        verify(jdbc,never()).update(anyString(),any(Object[].class));
        verifyNoInteractions(audit);
    }

    @Test
    void leaderSeesOnlyTeamAndMemberOnlyOwnSalaryWithMaskedFinancials() {
        var leader = service.preview(new CurrentUser(2L,"leader",UserRole.LEADER,7L),3L,0,20,null,null);
        assertThat(leader.getPage().getContent()).extracting(PayrollDtos.ItemResponse::getUserId).containsExactlyInAnyOrder(2L,3L);
        assertThat(leader.getPage().getContent()).allSatisfy(item -> assertThat(item.getDepartmentRevenueBasis()).isNull());
        var member = service.preview(new CurrentUser(3L,"member",UserRole.USER,7L),3L,0,20,null,null);
        assertThat(member.getPage().getContent()).extracting(PayrollDtos.ItemResponse::getUserId).containsExactly(3L);
        assertThat(member.getPage().getContent().getFirst().getTeamRevenue()).isNull();
        assertThat(member.getSummary().getTotalSalary()).isEqualTo("500000.00");
        assertThat(service.preview(new CurrentUser(3L,"member",UserRole.USER,7L),3L,0,20,null,4L).getPage().getContent()).isEmpty();
    }

    @Test
    void missingPolicyShowsIncompletePreviewRatherThanInventingSalary() {
        members.get(2).put("policy",null);
        var preview = service.preview(admin,3L,0,20,null,null);
        assertThat(preview.isComplete()).isFalse();
        assertThat(preview.getPage().getContent()).extracting(PayrollDtos.ItemResponse::getUserId).doesNotContain(3L);
        assertThat(preview.getSummary().getRevenue()).isEqualTo("1000000.00");
        verify(jdbc,never()).update(anyString(),any(Object[].class));
    }

    @Test
    void hugePageReturnsEmptyPageWithoutIntegerOverflow() {
        var preview = service.preview(admin,3L,Integer.MAX_VALUE,100,null,null);
        assertThat(preview.getPage().getContent()).isEmpty();
        assertThat(preview.getPage().isLast()).isTrue();
    }

    @Test
    void foreignMemberCannotReadOrSaveThePeriod() {
        CurrentUser outsider = new CurrentUser(99L,"outsider",UserRole.USER,8L);
        assertThatThrownBy(() -> service.preview(outsider,3L,0,20,null,null)).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.PAYROLL_PERIOD_NOT_FOUND));
        assertThatThrownBy(() -> service.calculate(outsider,3L,0L)).isInstanceOfSatisfying(BusinessException.class,
                error -> assertThat(error.getErrorCode()).isEqualTo(ErrorCode.AUTH_FORBIDDEN));
    }

    private Map<String,Object> member(Long id,String role,Long team,String policy) {
        Map<String,Object> member = new HashMap<>();
        member.putAll(Map.of("id",id,"user_id",id,"username_snapshot","user"+id,"full_name_snapshot","User "+id,
                "role_snapshot",role,"policy",policy,"included",true));
        member.put("team_id_snapshot",team); member.put("team_name_snapshot",team == null ? null : "Team "+team);
        return member;
    }
}
