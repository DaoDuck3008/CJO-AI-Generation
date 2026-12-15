package com.example.cjoagent.layer.domain.enum_constant;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ActivationNodeType {
    SCHEDULED(ActivationNodeCategory.STARTER),
    RECURRING(ActivationNodeCategory.STARTER),
    WAIT_DURATION(ActivationNodeCategory.WAIT),
    WAIT_UNTIL_TIME(ActivationNodeCategory.WAIT),
    CHECK_CONDITION(ActivationNodeCategory.CHECK),
    CHECK_INTERACTION(ActivationNodeCategory.CHECK),
    EMAIL(ActivationNodeCategory.CHANNEL),
    ZNS(ActivationNodeCategory.CHANNEL);

    private final ActivationNodeCategory category;
}
