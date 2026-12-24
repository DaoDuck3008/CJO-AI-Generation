package com.example.cjoagent.layer.infrastructure.adapter.inbound.schedule;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.example.cjoagent.layer.application.port.outbound.AgentTurnRepositoryPort;
import com.example.cjoagent.layer.application.service.AgentConversationService.TurnSubmitted;
import com.example.cjoagent.layer.application.service.AgentTurnService;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class AgentTurnDispatcher {
    private final AgentTurnService service;
    private final AgentTurnRepositoryPort turns;
    private final ExecutorService agentTurnExecutor;

    /** Bắt đầu xử lý sau khi giao dịch lưu lượt đã commit. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void dispatch(TurnSubmitted event) {
        try {
            agentTurnExecutor.submit(
                    () -> service.processTurn(event.conversationId(), event.requestId()));
        } catch (RejectedExecutionException ex) {
            turns.claim(event.conversationId(), event.requestId())
                    .ifPresent(claim -> turns.fail(claim, "AGENT_DISPATCH_FAILED", null));
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class ExecutorConfiguration {
        @Bean(destroyMethod = "shutdown")
        ExecutorService agentTurnExecutor() {
            return Executors.newVirtualThreadPerTaskExecutor();
        }
    }
}
