package com.fixforward.matching.event;

import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

/** RabbitMQ adapter for the versioned Repair Request readiness event. */
@Component
public class RepairRequestReadyForMatchingEventListener {

    private final RepairRequestReadyForMatchingEventHandler handler;

    public RepairRequestReadyForMatchingEventListener(
            RepairRequestReadyForMatchingEventHandler handler) {
        this.handler = handler;
    }

    @RabbitListener(queues = "${matching.events.queue}")
    public void onMessage(RepairRequestReadyForMatchingEvent event) {
        handler.handle(event);
    }
}
