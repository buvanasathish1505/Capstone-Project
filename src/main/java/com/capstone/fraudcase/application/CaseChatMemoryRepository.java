package com.capstone.fraudcase.application;

import com.capstone.fraudcase.persistence.CaseChatMessageEntity;
import com.capstone.fraudcase.persistence.CaseChatMessageRepository;
import org.springframework.ai.chat.memory.ChatMemoryRepository;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.MessageType;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

/** JPA-backed Spring AI ChatMemoryRepository. Conversation ID is always the case ID, so memory never spans cases. */
@Component
public class CaseChatMemoryRepository implements ChatMemoryRepository {

    private final CaseChatMessageRepository repository;
    private final Clock clock;

    public CaseChatMemoryRepository(CaseChatMessageRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public List<String> findConversationIds() {
        return repository.findConversationIds();
    }

    @Override
    public List<Message> findByConversationId(String conversationId) {
        List<Message> messages = new ArrayList<>();
        for (CaseChatMessageEntity e : repository.findByConversationIdOrderByMessageIndexAsc(conversationId)) {
            messages.add(switch (MessageType.valueOf(e.getMessageType())) {
                case USER -> new UserMessage(e.getContent());
                case ASSISTANT -> new AssistantMessage(e.getContent());
                case SYSTEM -> new SystemMessage(e.getContent());
                default -> new AssistantMessage(e.getContent());
            });
        }
        return messages;
    }

    @Override
    @Transactional
    public void saveAll(String conversationId, List<Message> messages) {
        repository.deleteByConversationId(conversationId);
        int i = 0;
        for (Message m : messages) {
            if (m.getMessageType() == MessageType.TOOL) {
                continue;
            }
            repository.save(new CaseChatMessageEntity(conversationId, i++, m.getMessageType().name(),
                    CaseFormatter.truncate(m.getText(), 3900), clock.instant()));
        }
    }

    @Override
    @Transactional
    public void deleteByConversationId(String conversationId) {
        repository.deleteByConversationId(conversationId);
    }
}
