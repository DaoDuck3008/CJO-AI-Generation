package com.example.cjoagent.layer.application.port.outbound;

import java.util.Optional;
import java.util.UUID;

import com.example.cjoagent.layer.domain.model.CjoDraft;
import com.example.cjoagent.layer.domain.model.CjoDraft.Preview;
import com.example.cjoagent.layer.domain.model.CjoDraft.Status;
import com.example.cjoagent.layer.domain.model.PromptVersion;

public interface CjoDraftRepositoryPort {
    Optional<PromptVersion> create(CjoDraft draft);

    Optional<CjoDraft> find(UUID id);

    Optional<CjoDraft> lockForConfirmation(UUID id);

    boolean transition(UUID id, Status expected, Status next, Preview preview, String error);

    void insertNodes(Preview preview);
}
