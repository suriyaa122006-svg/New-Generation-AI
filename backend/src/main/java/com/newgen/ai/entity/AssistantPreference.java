package com.newgen.ai.entity;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "assistant_preferences")
public class AssistantPreference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "user_id")
    private UserEntity user;

    @Column(name = "default_provider", nullable = false, length = 40)
    private String defaultProvider = "gemini";

    @Column(name = "default_model", nullable = false, length = 100)
    private String defaultModel = "gemini-3.5-flash-lite";

    @Column(name = "response_language", nullable = false, length = 40)
    private String responseLanguage = "English";

    @Column(name = "system_style", nullable = false, length = 40)
    private String systemStyle = "balanced";

    @Column(name = "voice_enabled", nullable = false)
    private boolean voiceEnabled = true;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public UserEntity getUser() { return user; }
    public void setUser(UserEntity user) { this.user = user; }
    public String getDefaultProvider() { return defaultProvider; }
    public void setDefaultProvider(String defaultProvider) { this.defaultProvider = defaultProvider; }
    public String getDefaultModel() { return defaultModel; }
    public void setDefaultModel(String defaultModel) { this.defaultModel = defaultModel; }
    public String getResponseLanguage() { return responseLanguage; }
    public void setResponseLanguage(String responseLanguage) { this.responseLanguage = responseLanguage; }
    public String getSystemStyle() { return systemStyle; }
    public void setSystemStyle(String systemStyle) { this.systemStyle = systemStyle; }
    public boolean isVoiceEnabled() { return voiceEnabled; }
    public void setVoiceEnabled(boolean voiceEnabled) { this.voiceEnabled = voiceEnabled; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
