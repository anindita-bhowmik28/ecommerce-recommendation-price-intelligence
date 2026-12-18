package com.priceintel.controller;

import com.priceintel.api.AssistantDtos.*;
import com.priceintel.service.ShoppingAssistantService;
import com.priceintel.service.ShoppingPreferenceService;
import com.priceintel.service.AssistantRateLimiter;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/assistant")
public class AssistantController {
    private final ShoppingAssistantService assistant;
    private final ShoppingPreferenceService preferences;
    private final AssistantRateLimiter rateLimiter;
    public AssistantController(ShoppingAssistantService assistant, ShoppingPreferenceService preferences,
                               AssistantRateLimiter rateLimiter) {
        this.assistant = assistant; this.preferences = preferences; this.rateLimiter = rateLimiter;
    }

    @GetMapping("/capabilities")
    public CapabilityResponse capabilities() { return assistant.capabilities(); }

    @PostMapping("/chat")
    public ChatResponse chat(@Valid @RequestBody ChatRequest request, Authentication authentication,
                             HttpServletRequest httpRequest) {
        rateLimiter.check(httpRequest.getRemoteAddr() + ':' + request.sessionId());
        return assistant.chat(request, authentication == null ? null : authentication.getName());
    }

    @GetMapping("/preferences")
    public PreferenceView preferences(Authentication authentication) { return preferences.get(authentication.getName()); }

    @PutMapping("/preferences")
    public PreferenceView updatePreferences(@Valid @RequestBody PreferenceRequest request, Authentication authentication) {
        return preferences.save(authentication.getName(), request);
    }
}
