package com.example.cjopoc.layer.infrastructure.adapter.outbound.mysql.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "prompt_versions")
@Getter
@NoArgsConstructor(access = lombok.AccessLevel.PROTECTED)
public class PromptVersionEntity {
    @Id
    private Long id;

    @Column(nullable = false, length = 32)
    private String version;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;
}
