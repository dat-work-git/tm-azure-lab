package com.service.teammanagementv2.payroll.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.context.event.EventListener;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.service.teammanagementv2.common.exception.BusinessException;

@Component
@ConditionalOnProperty(prefix = "app.payroll.auto-save", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PayrollAutomaticSaveJob {
    private static final Logger log = LoggerFactory.getLogger(PayrollAutomaticSaveJob.class);
    private final PayrollService payrollService;

    public PayrollAutomaticSaveJob(PayrollService payrollService) { this.payrollService = payrollService; }

    // First tick after startup also catches up periods missed while the backend was offline.
    @Scheduled(cron = "0 * * * * *", zone = "Asia/Ho_Chi_Minh")
    @EventListener(ApplicationReadyEvent.class)
    public void saveExpiredPeriods() {
        for (Long periodId : payrollService.periodsDueForAutomaticSave()) {
            try {
                if (payrollService.saveAutomatically(periodId)) log.info("Automatically saved payroll periodId={}", periodId);
            } catch (BusinessException exception) {
                log.warn("Payroll periodId={} was not saved: {}. Configure this period and retry.", periodId, exception.getErrorCode());
            } catch (RuntimeException exception) {
                log.error("Could not automatically save payroll periodId={}; no partial result was saved", periodId, exception);
            }
        }
        payrollService.ensureAutomaticCurrentPeriod();
    }
}
