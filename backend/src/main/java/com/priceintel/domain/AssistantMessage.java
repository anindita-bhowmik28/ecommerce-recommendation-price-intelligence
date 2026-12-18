package com.priceintel.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "assistant_messages", indexes = @Index(name = "idx_assistant_message_conversation", columnList = "conversation_id,created_at"))
public class AssistantMessage {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "conversation_id", nullable = false)
    private AssistantConversation conversation;
    @Column(nullable = false, length = 20)
    private String role;
    @Column(nullable = false, columnDefinition = "TEXT")
    private String content;
    @Column(name = "sources_json", columnDefinition = "TEXT")
    private String sourcesJson;
    @Column(name = "product_id")
    private Long productId;
    @Column(nullable = false)
    private Instant createdAt;

    public Long getId() { return id; }
    public AssistantConversation getConversation() { return conversation; }
    public void setConversation(AssistantConversation conversation) { this.conversation = conversation; }
    public String getRole() { return role; }
    public void setRole(String role) { this.role = role; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public String getSourcesJson() { return sourcesJson; }
    public void setSourcesJson(String sourcesJson) { this.sourcesJson = sourcesJson; }
    public Long getProductId() { return productId; }
    public void setProductId(Long productId) { this.productId = productId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
