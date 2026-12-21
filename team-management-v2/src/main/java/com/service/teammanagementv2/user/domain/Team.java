package com.service.teammanagementv2.user.domain;

import com.service.teammanagementv2.common.persistence.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
@Entity
@Table(name = "teams", schema = "app")
public class Team extends BaseEntity {

    @Column(nullable = false, length = 50)
    private String code;

    @Column(nullable = false, length = 150)
    private String name;

    private String description;

    @Column(nullable = false, length = 20)
    private String status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "leader_user_id")
    private UserAccount leader;

    public Team(String code, String name, String description) {
        this.code = code;
        this.name = name;
        this.description = description;
        this.status = "ACTIVE";
    }

    public void updateDetails(String code, String name, String description) {
        this.code = code;
        this.name = name;
        this.description = description;
    }

    public void changeStatus(String status) {
        this.status = status;
    }

    public void assignLeader(UserAccount leader) {
        this.leader = leader;
        touchUpdatedAt();
    }
}
