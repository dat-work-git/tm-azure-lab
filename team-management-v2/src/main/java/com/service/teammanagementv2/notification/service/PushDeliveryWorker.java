package com.service.teammanagementv2.notification.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "app.push", name = "enabled", havingValue = "true")
public class PushDeliveryWorker {

    private static final Logger log = LoggerFactory.getLogger(PushDeliveryWorker.class);
    private final PushDeliveryOperations operations;
    private final PushSender pushSender;

    public PushDeliveryWorker(PushDeliveryOperations operations, PushSender pushSender) {
        this.operations = operations;
        this.pushSender = pushSender;
    }

    @Scheduled(fixedDelayString = "${app.push.worker-delay:15000}")
    public void deliverPending() {
        for (Long deliveryId : operations.claimBatch()) {
            try {
                PushDeliveryOperations.PushPayload payload = operations.prepare(deliveryId);
                if (payload == null) continue;
                pushSender.send(payload.getToken(), payload.getTitle(), payload.getBody(), payload.getTargetPath());
                operations.sent(deliveryId);
            } catch (PushSendException exception) {
                operations.failed(deliveryId, exception);
            } catch (RuntimeException exception) {
                log.warn("Push delivery processing failed for deliveryId={}", deliveryId);
                operations.failed(deliveryId, new PushSendException("WORKER_ERROR", true, false, exception));
            }
        }
    }
}
