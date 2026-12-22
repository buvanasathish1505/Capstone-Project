package com.capstone.fraudcase.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

public interface CaseChatMessageRepository extends JpaRepository<CaseChatMessageEntity, Long> {
    List<CaseChatMessageEntity> findByConversationIdOrderByMessageIndexAsc(String conversationId);

    @Query("select distinct m.conversationId from CaseChatMessageEntity m")
    List<String> findConversationIds();

    @Modifying
    @Transactional
    void deleteByConversationId(String conversationId);

    @Modifying
    @Transactional
    @Query("delete from CaseChatMessageEntity m where m.createdAt < :cutoff")
    int deleteOlderThan(Instant cutoff);
}
