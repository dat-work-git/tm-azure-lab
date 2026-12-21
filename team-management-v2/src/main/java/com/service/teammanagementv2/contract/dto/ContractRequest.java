package com.service.teammanagementv2.contract.dto;

import com.service.teammanagementv2.contract.domain.DepositType;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@NoArgsConstructor
public class ContractRequest {

    private Long expectedVersion;

    private Long ownerUserId;

    @NotBlank
    @Size(max = 2000)
    private String address;

    private LocalDate closedDate;
    private LocalDate cleanDate;

    @NotNull
    @DecimalMin("0.00")
    @Digits(integer = 13, fraction = 2)
    private BigDecimal roomPrice;

    @NotNull
    private DepositType depositType = DepositType.MONTH;

    @NotNull
    @DecimalMin("0.00")
    @Digits(integer = 13, fraction = 2)
    private BigDecimal deposit;

    @NotNull
    @Min(1)
    private Integer contractDuration;

    @Size(max = 255)
    private String source;
    @Size(max = 2000)
    private String customerSupport;

    @Size(max = 500)
    private String note;

    @NotNull
    @DecimalMin("0.00")
    @DecimalMax("100.00")
    @Digits(integer = 3, fraction = 2)
    private BigDecimal commission;

    @NotNull
    @DecimalMin("0.00")
    @Digits(integer = 13, fraction = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;
}
