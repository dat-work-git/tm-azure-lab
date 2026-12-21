package com.service.teammanagementv2.dailyreport.domain;

import com.service.teammanagementv2.common.persistence.BaseEntity;
import com.service.teammanagementv2.user.domain.Team;
import com.service.teammanagementv2.user.domain.UserAccount;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Getter
@NoArgsConstructor
@Entity
@Table(name = "daily_reports", schema = "app",
        uniqueConstraints = @UniqueConstraint(name = "uq_daily_reports_user_date", columnNames = {"user_id", "report_date"}))
public class DailyReport extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private UserAccount user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false, updatable = false)
    private Team team;

    @Column(name = "report_date", nullable = false, updatable = false)
    private LocalDate reportDate;

    @Column(name = "spam_count", nullable = false)
    private int spamCount;

    @Column(name = "spam_comment_count", nullable = false)
    private int spamCommentCount;

    @Column(name = "post_count", nullable = false)
    private int postCount;

    @Column(name = "interaction_count", nullable = false)
    private int interactionCount;

    @Column(name = "appointment_count", nullable = false)
    private int appointmentCount;

    @Column(name = "closed_count", nullable = false)
    private int closedCount;

    public DailyReport(UserAccount user, Team team, LocalDate reportDate) {
        this.user = user;
        this.team = team;
        this.reportDate = reportDate;
    }

    public void updateCounts(int spamCount, int spamCommentCount, int postCount,
                             int interactionCount, int appointmentCount, int closedCount) {
        this.spamCount = spamCount;
        this.spamCommentCount = spamCommentCount;
        this.postCount = postCount;
        this.interactionCount = interactionCount;
        this.appointmentCount = appointmentCount;
        this.closedCount = closedCount;
    }
}
