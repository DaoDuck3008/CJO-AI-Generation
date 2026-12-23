package com.example.cjoagent.layer.application.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class JourneyEmailSettings {
    private final boolean live;
    private final String from;

    public JourneyEmailSettings(
            @Value("${resend.enabled:false}") boolean live, @Value("${resend.from:}") String from) {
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
