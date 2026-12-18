package com.example.cjoagent.layer.infrastructure.adapter.outbound.mysql.jpa.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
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
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 32)
    private String version;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;

    public PromptVersionEntity(String version, String content) {
        this.version = version;
        this.content = content;
    }

    public void updateContent(String content) {
        this.content = content;
    }
}
