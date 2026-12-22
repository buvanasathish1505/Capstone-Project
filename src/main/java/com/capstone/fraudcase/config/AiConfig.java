package com.capstone.fraudcase.config;

import com.capstone.fraudcase.application.CaseChatMemoryRepository;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AiConfig {

    /** Bounded message window per conversation, persisted in the relational store; conversationId = caseId. */
    @Bean
    ChatMemory caseChatMemory(CaseChatMemoryRepository repository, CapstoneProperties properties) {
        return MessageWindowChatMemory.builder().chatMemoryRepository(repository)
                .maxMessages(properties.getMemory().getMaxMessages()).build();
    }
}
