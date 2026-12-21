package com.service.teammanagementv2.auth.dto;

import lombok.Getter;

@Getter
public class CsrfReadyResponse {

    private final String status;

    public CsrfReadyResponse() {
        this.status = "READY";
    }
}
