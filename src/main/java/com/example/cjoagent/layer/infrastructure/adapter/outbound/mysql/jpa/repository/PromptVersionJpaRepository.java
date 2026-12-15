package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql.jpa.repository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql.jpa.entity.PromptVersionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PromptVersionJpaRepository extends JpaRepository<PromptVersionEntity, Long> {
    List<PromptVersionEntity> findAllByOrderByIdDesc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select prompt from PromptVersionEntity prompt where prompt.id = :id")
    Optional<PromptVersionEntity> findByIdForUpdate(@Param("id") long id);
}
