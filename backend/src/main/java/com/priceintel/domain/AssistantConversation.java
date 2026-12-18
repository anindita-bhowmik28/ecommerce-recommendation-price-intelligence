package com.priceintel.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "assistant_conversations", indexes = @Index(name = "idx_assistant_conversation_owner", columnList = "owner_username,updated_at"))
public class AssistantConversation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "session_key", nullable = false, unique = true, length = 80)
    private String sessionKey;
    @Column(name = "owner_username", length = 320)
    private String ownerUsername;
    @Column(nullable = false, length = 160)
    private String title;
    @Column(nullable = false)
    private Instant createdAt;
    @Column(nullable = false)
    private Instant updatedAt;

    public Long getId() { return id; }
    public String getSessionKey() { return sessionKey; }
    public void setSessionKey(String sessionKey) { this.sessionKey = sessionKey; }
    public String getOwnerUsername() { return ownerUsername; }
    public void setOwnerUsername(String ownerUsername) { this.ownerUsername = ownerUsername; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
