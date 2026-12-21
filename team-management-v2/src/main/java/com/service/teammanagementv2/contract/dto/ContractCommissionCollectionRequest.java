package com.service.teammanagementv2.contract.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ContractCommissionCollectionRequest {

    @NotNull
    private Boolean collected;

    @NotNull
    private Long expectedVersion;
}
