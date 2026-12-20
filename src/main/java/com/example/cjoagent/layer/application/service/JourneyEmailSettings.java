package com.example.cjoagent.layer.application.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JourneyEmailSettings {
    private final boolean live;
    private final String from;

    public JourneyEmailSettings(
            @Value("${resend.enabled:${CJO_RESEND_ENABLED:false}}") boolean live,
            @Value("${resend.from:${RESEND_FROM:}}") String from) {
        this.live = live;
        this.from = from.strip();
    }

    public boolean live() {
        return live;
    }

    public String from() {
        return from;
    }
}
