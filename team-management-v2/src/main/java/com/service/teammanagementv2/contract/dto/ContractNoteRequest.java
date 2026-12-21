package com.service.teammanagementv2.contract.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ContractNoteRequest {

    @NotNull
    @Size(max = 500)
    private String note;

    @NotNull
    private Long expectedVersion;
}
