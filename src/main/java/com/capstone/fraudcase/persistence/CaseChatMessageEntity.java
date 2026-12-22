package com.capstone.fraudcase.persistence;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;

import java.time.Instant;

@Entity
@Table(name = "case_chat_message")
public class CaseChatMessageEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String conversationId;
    private int messageIndex;
    private String messageType;
    @Lob
    private String content;
    private Instant createdAt;

    protected CaseChatMessageEntity() {
    }

    public CaseChatMessageEntity(String conversationId, int messageIndex, String messageType, String content,
                                 Instant createdAt) {
        this.conversationId = conversationId;
        this.messageIndex = messageIndex;
        this.messageType = messageType;
        this.content = content;
        this.createdAt = createdAt;
    }

    public Long getId() { return id; }
    public String getConversationId() { return conversationId; }
    public int getMessageIndex() { return messageIndex; }
    public String getMessageType() { return messageType; }
    public String getContent() { return content; }
    public Instant getCreatedAt() { return createdAt; }
}
