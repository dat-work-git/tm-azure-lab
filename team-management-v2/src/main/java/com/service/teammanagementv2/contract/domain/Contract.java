package com.service.teammanagementv2.contract.domain;

import com.service.teammanagementv2.common.persistence.BaseEntity;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import com.service.teammanagementv2.common.security.UserRole;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Getter
@NoArgsConstructor
@Entity
@Table(name = "contracts", schema = "app")
public class Contract extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_user_id", nullable = false)
    private UserAccount owner;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private UserAccount createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private UserAccount updatedBy;

    @Column(nullable = false)
    private String address;

    @Column(name = "closed_date")
    private LocalDate closedDate;

    @Column(name = "clean_date")
    private LocalDate cleanDate;

    @Column(name = "room_price", nullable = false, precision = 15, scale = 2)
    private BigDecimal roomPrice;

    @Enumerated(EnumType.STRING)
    @Column(name = "deposit_type", nullable = false, length = 20)
    private DepositType depositType;

    @Column(nullable = false, precision = 15, scale = 2)
    private BigDecimal deposit;

    @Column(name = "contract_duration", nullable = false)
    private Integer contractDuration;

    private String source;

    @Column(name = "customer_support")
    private String customerSupport;

    @Column(nullable = false, precision = 5, scale = 2)
    private BigDecimal commission;

    @Column(name = "discount_amount", nullable = false, precision = 15, scale = 2)
    private BigDecimal discountAmount;

    @Column(name = "commission_collected", nullable = false)
    private boolean commissionCollected;

    @Column(name = "commission_collection_updated_at")
    private Instant commissionCollectionUpdatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "commission_collection_updated_by")
    private UserAccount commissionCollectionUpdatedBy;

    @Column(length = 500)
    private String note;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ContractStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "cancelled_by")
    private UserAccount cancelledBy;

    @Column(name = "cancelled_at")
    private Instant cancelledAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "owner_role_at_close", length = 20)
    private UserRole ownerRoleAtClose;

    @Column(name = "role_snapshot_source", length = 30)
    private String roleSnapshotSource;

    @Column(name = "role_snapshotted_at")
    private Instant roleSnapshottedAt;

    public Contract(
            UserAccount owner,
            Team team,
            UserAccount createdBy,
            String address,
            LocalDate closedDate,
            LocalDate cleanDate,
            BigDecimal roomPrice,
            DepositType depositType,
            BigDecimal deposit,
            Integer contractDuration,
            String source,
            String customerSupport,
            BigDecimal commission,
            BigDecimal discountAmount
    ) {
        this.owner = owner;
        this.team = team;
        this.createdBy = createdBy;
        this.address = address;
        this.closedDate = closedDate;
        this.cleanDate = cleanDate;
        this.roomPrice = roomPrice;
        this.depositType = depositType;
        this.deposit = deposit;
        this.contractDuration = contractDuration;
        this.source = source;
        this.customerSupport = customerSupport;
        this.commission = commission;
        this.discountAmount = discountAmount;
        this.status = ContractStatus.ACTIVE;
        captureRoleAtClose(closedDate, owner.getRole());
    }

    public void cancel(UserAccount user, Instant cancelledAt) {
        this.status = ContractStatus.CANCELLED;
        this.cancelledBy = user;
        this.cancelledAt = cancelledAt;
    }

    public void updateCommissionCollection(boolean collected, UserAccount updater, Instant updatedAt) {
        this.commissionCollected = collected;
        this.commissionCollectionUpdatedBy = updater;
        this.commissionCollectionUpdatedAt = updatedAt;
        this.updatedBy = updater;
    }

    public void updateNote(String note) {
        this.note = note == null || note.isBlank() ? null : note.trim();
    }

    public void updateNote(String note, UserAccount updater) {
        updateNote(note);
        this.updatedBy = updater;
    }

    public void updateDetails(
            UserAccount owner,
            Team team,
            UserAccount updater,
            String address,
            LocalDate closedDate,
            LocalDate cleanDate,
            BigDecimal roomPrice,
            DepositType depositType,
            BigDecimal deposit,
            Integer contractDuration,
            String source,
            String customerSupport,
            BigDecimal commission,
            BigDecimal discountAmount
    ) {
        this.owner = owner;
        this.team = team;
        this.updatedBy = updater;
        this.address = address;
        this.closedDate = closedDate;
        this.cleanDate = cleanDate;
        this.roomPrice = roomPrice;
        this.depositType = depositType;
        this.deposit = deposit;
        this.contractDuration = contractDuration;
        this.source = source;
        this.customerSupport = customerSupport;
        this.commission = commission;
        this.discountAmount = discountAmount;
        if (this.ownerRoleAtClose == null && closedDate != null) {
            captureRoleAtClose(closedDate, owner.getRole());
        }
    }

    private void captureRoleAtClose(LocalDate date, UserRole role) {
        if (date != null && (role == UserRole.USER || role == UserRole.LEADER || role == UserRole.ADMIN)) {
            this.ownerRoleAtClose = role;
            this.roleSnapshotSource = "CAPTURED";
            this.roleSnapshottedAt = Instant.now();
        }
    }
}
