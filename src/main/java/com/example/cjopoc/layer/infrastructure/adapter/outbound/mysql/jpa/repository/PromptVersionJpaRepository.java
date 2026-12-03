package com.example.cjopoc.layer.infrastructure.adapter.outbound.mysql.jpa.repository;

import java.util.List;
import com.example.cjopoc.layer.infrastructure.adapter.outbound.mysql.jpa.entity.PromptVersionEntity;
import org.springframework.data.repository.Repository;

public interface PromptVersionJpaRepository extends Repository<PromptVersionEntity, Long> {
    List<PromptVersionEntity> findAllByOrderByIdDesc();
}
