package com.priceintel.repository;

import com.priceintel.domain.AssistantConversation;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface AssistantConversationRepository extends JpaRepository<AssistantConversation, Long> {
    Optional<AssistantConversation> findBySessionKey(String sessionKey);
}
