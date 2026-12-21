package com.service.teammanagementv2.contract.dto;

import com.service.teammanagementv2.contract.domain.Contract;
import com.service.teammanagementv2.contract.service.RevenueCalculator;
import com.service.teammanagementv2.common.security.UserRole;
import lombok.Getter;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
public class ContractResponse {

    private final Long id;
    private final Long ownerUserId;
    private final Long teamId;
    private final String ownerDisplayName;
    private final String teamName;
    private final String address;
    private final LocalDate closedDate;
    private final LocalDate cleanDate;
    private final BigDecimal roomPrice;
    private final String depositType;
    private final BigDecimal deposit;
    private final Integer contractDuration;
    private final String source;
    private final String customerSupport;
    private final BigDecimal commission;
    private final BigDecimal discountAmount;
    private final boolean commissionCollected;
    private final String note;
    private final BigDecimal revenue;
    private final BigDecimal leaderShare;
    private final String status;
    private final Long version;
    private final String ownerRoleAtClose;
    private final String roleSnapshotSource;

    public ContractResponse(Contract contract, RevenueCalculator calculator) {
        RevenueCalculator.Breakdown breakdown = calculator.calculate(
                contract.getRoomPrice(),
                contract.getCommission(),
                contract.getDiscountAmount(),
                contract.getOwnerRoleAtClose() == null || contract.getOwnerRoleAtClose() != UserRole.LEADER
        );
        this.id = contract.getId();
        this.ownerUserId = contract.getOwner().getId();
        this.teamId = contract.getTeam().getId();
        this.ownerDisplayName = contract.getOwner().getFullName();
        this.teamName = contract.getTeam().getName();
        this.address = contract.getAddress();
        this.closedDate = contract.getClosedDate();
        this.cleanDate = contract.getCleanDate();
        this.roomPrice = contract.getRoomPrice();
        this.depositType = contract.getDepositType().name();
        this.deposit = contract.getDeposit();
        this.contractDuration = contract.getContractDuration();
        this.source = contract.getSource();
        this.customerSupport = contract.getCustomerSupport();
        this.commission = contract.getCommission();
        this.discountAmount = contract.getDiscountAmount();
        this.commissionCollected = contract.isCommissionCollected();
        this.note = contract.getNote();
        this.revenue = breakdown.revenue();
        this.leaderShare = contract.getOwnerRoleAtClose() == null ? null : breakdown.leaderShare();
        this.status = contract.getStatus().name();
        this.version = contract.getVersion();
        this.ownerRoleAtClose = contract.getOwnerRoleAtClose() == null ? null : contract.getOwnerRoleAtClose().name();
        this.roleSnapshotSource = contract.getRoleSnapshotSource();
    }
}
