package com.service.teammanagementv2.payroll.dto;

import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import com.service.teammanagementv2.common.api.PageResponse;

public final class PayrollDtos {
    private PayrollDtos() { }

    @Getter @Setter
    public static class PeriodCreateRequest {
        private LocalDate periodStart;
    }

    @Getter @Setter
    public static class MemberUpdateRequest {
        private String policy;
        private String baseSalaryInput;
        private boolean included;
        private String note;
        private Long expectedVersion;
    }

    @Getter @Setter
    public static class CalculateRequest {
        private Long expectedVersion;
    }

    @Getter @Setter
    public static class CopyConfigurationRequest {
        private Long sourcePeriodId;
        private Long expectedVersion;
        private boolean confirmed;
    }

    @Getter
    public static class CurrentPeriodResponse {
        private final Long id;
        private final LocalDate periodStart;
        private final LocalDate periodEndExclusive;
        public CurrentPeriodResponse(Long id, LocalDate periodStart, LocalDate periodEndExclusive) {
            this.id = id; this.periodStart = periodStart; this.periodEndExclusive = periodEndExclusive;
        }
    }

    @Getter
    public static class PeriodResponse {
        private final Long id;
        private final LocalDate periodStart;
        private final LocalDate periodEndExclusive;
        private final Long version;
        private final Long configurationRevision;
        private final Long currentRunId;
        private final Long currentRevision;
        private final Instant calculatedAt;
        private final boolean needsRecalculation;
        @Setter
        private Instant automaticallySavedAt;
        public PeriodResponse(Long id, LocalDate start, LocalDate end, Long version, Long configurationRevision,
                              Long currentRunId, Long currentRevision, Instant calculatedAt, boolean needsRecalculation) {
            this.id = id; this.periodStart = start; this.periodEndExclusive = end; this.version = version;
            this.configurationRevision = configurationRevision; this.currentRunId = currentRunId;
            this.currentRevision = currentRevision; this.calculatedAt = calculatedAt;
            this.needsRecalculation = needsRecalculation;
        }
    }

    @Getter
    public static class PreviewResponse {
        private final SummaryResponse summary;
        private final PageResponse<ItemResponse> page;
        private final Instant calculatedAt;
        private final boolean complete;
        public PreviewResponse(SummaryResponse summary, PageResponse<ItemResponse> page, Instant calculatedAt, boolean complete) {
            this.summary = summary; this.page = page; this.calculatedAt = calculatedAt; this.complete = complete;
        }
    }

    @Getter
    public static class MemberResponse {
        private final Long id;
        private final Long userId;
        private final String username;
        private final String fullName;
        private final Long teamId;
        private final String teamName;
        private final String role;
        private final String policy;
        private final String baseSalaryInput;
        private final boolean included;
        private final String note;
        public MemberResponse(Long id, Long userId, String username, String fullName, Long teamId, String teamName,
                              String role, String policy, String baseSalaryInput, boolean included, String note) {
            this.id = id; this.userId = userId; this.username = username; this.fullName = fullName;
            this.teamId = teamId; this.teamName = teamName; this.role = role; this.policy = policy;
            this.baseSalaryInput = baseSalaryInput; this.included = included; this.note = note;
        }
    }

    @Getter
    public static class ConfigurationResponse {
        private final PeriodResponse period;
        private final List<MemberResponse> members;
        public ConfigurationResponse(PeriodResponse period, List<MemberResponse> members) {
            this.period = period; this.members = members;
        }
    }

    @Getter
    public static class RunResponse {
        private final Long id;
        private final Long periodId;
        private final Long revision;
        private final Long configurationRevision;
        private final String ruleSetVersion;
        private final String departmentRevenue;
        private final Long departmentDealCount;
        private final String sourceFingerprint;
        private final Long calculatedBy;
        private final Instant calculatedAt;
        public RunResponse(Long id, Long periodId, Long revision, Long configurationRevision, String ruleSetVersion,
                           String departmentRevenue, Long departmentDealCount, String sourceFingerprint,
                           Long calculatedBy, Instant calculatedAt) {
            this.id=id; this.periodId=periodId; this.revision=revision; this.configurationRevision=configurationRevision;
            this.ruleSetVersion=ruleSetVersion; this.departmentRevenue=departmentRevenue;
            this.departmentDealCount=departmentDealCount; this.sourceFingerprint=sourceFingerprint;
            this.calculatedBy=calculatedBy; this.calculatedAt=calculatedAt;
        }
    }

    @Getter
    public static class ItemResponse {
        private final Long id;
        private final Long runId;
        private final Long revision;
        private final Long userId;
        private final String username;
        private final String fullName;
        private final Long teamId;
        private final String teamName;
        private final String role;
        private final String policy;
        private final Long personalDealCount;
        private final String personalRevenue;
        private final String teamRevenue;
        private final String teamOtherRevenue;
        private final String departmentRevenueBasis;
        private final String baseSalaryInput;
        private final String baseSalaryApplied;
        private final String baseSalaryReduction;
        private final String personalCommissionRate;
        private final String personalCommissionAmount;
        private final String teamBonusRate;
        private final String teamBonusAmount;
        private final boolean teamBonusEligible;
        private final String headTier;
        private final String headRevenueBasis;
        private final String headCommissionRate;
        private final String headCommissionAmount;
        private final String totalSalary;
        private final Instant calculatedAt;
        public ItemResponse(Long id, Long runId, Long revision, Long userId, String username, String fullName,
                            Long teamId, String teamName, String role, String policy, Long deals,
                            String personalRevenue, String teamRevenue, String teamOtherRevenue,
                            String departmentRevenueBasis, String baseSalaryInput, String baseSalaryApplied,
                            String baseSalaryReduction, String personalCommissionRate, String personalCommissionAmount,
                            String teamBonusRate, String teamBonusAmount, boolean teamBonusEligible, String headTier,
                            String headRevenueBasis, String headCommissionRate, String headCommissionAmount,
                            String totalSalary, Instant calculatedAt) {
            this.id=id; this.runId=runId; this.revision=revision; this.userId=userId; this.username=username;
            this.fullName=fullName; this.teamId=teamId; this.teamName=teamName; this.role=role; this.policy=policy;
            this.personalDealCount=deals; this.personalRevenue=personalRevenue; this.teamRevenue=teamRevenue;
            this.teamOtherRevenue=teamOtherRevenue; this.departmentRevenueBasis=departmentRevenueBasis;
            this.baseSalaryInput=baseSalaryInput; this.baseSalaryApplied=baseSalaryApplied;
            this.baseSalaryReduction=baseSalaryReduction; this.personalCommissionRate=personalCommissionRate;
            this.personalCommissionAmount=personalCommissionAmount; this.teamBonusRate=teamBonusRate;
            this.teamBonusAmount=teamBonusAmount; this.teamBonusEligible=teamBonusEligible; this.headTier=headTier;
            this.headRevenueBasis=headRevenueBasis; this.headCommissionRate=headCommissionRate;
            this.headCommissionAmount=headCommissionAmount; this.totalSalary=totalSalary; this.calculatedAt=calculatedAt;
        }
    }

    @Getter
    public static class SummaryResponse {
        private final PeriodResponse period;
        private final RunResponse run;
        private final String revenue;
        private final Long dealCount;
        private final String totalSalary;
        private final List<ItemResponse> items;
        public SummaryResponse(PeriodResponse period, RunResponse run, String revenue, Long dealCount,
                               String totalSalary, List<ItemResponse> items) {
            this.period=period; this.run=run; this.revenue=revenue; this.dealCount=dealCount;
            this.totalSalary=totalSalary; this.items=items;
        }
    }

    @Getter
    public static class SourceStatusResponse {
        private final Long periodId;
        private final Long currentRunId;
        private final boolean changed;
        private final String currentFingerprint;
        public SourceStatusResponse(Long periodId, Long currentRunId, boolean changed, String currentFingerprint) {
            this.periodId=periodId; this.currentRunId=currentRunId; this.changed=changed;
            this.currentFingerprint=currentFingerprint;
        }
    }

    @Getter
    public static class ContractSourceResponse {
        private final Long contractId;
        private final Long ownerUserId;
        private final String ownerName;
        private final Long teamId;
        private final String teamName;
        private final String address;
        private final LocalDate closedDate;
        private final String status;
        private final String roomPrice;
        private final String commission;
        private final String discountAmount;
        private final String revenue;
        public ContractSourceResponse(Long contractId, Long ownerUserId, String ownerName, Long teamId,
                                      String teamName, String address, LocalDate closedDate, String status,
                                      String roomPrice, String commission, String discountAmount, String revenue) {
            this.contractId=contractId; this.ownerUserId=ownerUserId; this.ownerName=ownerName; this.teamId=teamId;
            this.teamName=teamName; this.address=address; this.closedDate=closedDate; this.status=status;
            this.roomPrice=roomPrice; this.commission=commission; this.discountAmount=discountAmount; this.revenue=revenue;
        }
    }
}
