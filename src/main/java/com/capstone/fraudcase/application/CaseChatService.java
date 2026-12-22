package com.capstone.fraudcase.application;

import com.capstone.fraudcase.agent.PromptLibrary;
import com.capstone.fraudcase.config.CapstoneProperties;
import com.capstone.fraudcase.domain.CaseSnapshot;
import com.capstone.fraudcase.domain.Enums.ActorType;
import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import com.capstone.fraudcase.domain.Hashing;
import com.capstone.fraudcase.persistence.PolicyCitationRepository;
import com.capstone.fraudcase.persistence.RecommendationEntity;
import com.capstone.fraudcase.persistence.RecommendationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.template.NoOpTemplateRenderer;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Case-scoped follow-up chat. The Spring AI {@link MessageChatMemoryAdvisor} is always invoked with
 * {@code conversationId = caseId}; there is no global conversation. Without a model, a deterministic answer built
 * from the stored recommendation is returned and recorded in the same case memory.
 */
@Service
public class CaseChatService {

    private static final Logger log = LoggerFactory.getLogger(CaseChatService.class);

    private final FraudCaseService caseService;
    private final RecommendationRepository recommendations;
    private final PolicyCitationRepository citations;
    private final ChatMemory chatMemory;
    private final ChatClient chatClient;
    private final PromptLibrary prompts;
    private final CaseFormatter formatter;
    private final PrivacyGuard privacyGuard;
    private final AuditService audit;
    private final CapstoneProperties properties;

    public CaseChatService(FraudCaseService caseService, RecommendationRepository recommendations,
                           PolicyCitationRepository citations, ChatMemory chatMemory, ChatModel chatModel,
                           PromptLibrary prompts, CaseFormatter formatter, PrivacyGuard privacyGuard,
                           AuditService audit, CapstoneProperties properties) {
        this.caseService = caseService;
        this.recommendations = recommendations;
        this.citations = citations;
        this.chatMemory = chatMemory;
        this.chatClient = ChatClient.builder(chatModel).defaultTemplateRenderer(new NoOpTemplateRenderer()).build();
        this.prompts = prompts;
        this.formatter = formatter;
        this.privacyGuard = privacyGuard;
        this.audit = audit;
        this.properties = properties;
    }

    public record ChatAnswer(String caseId, String answer, String mode, boolean fallbackUsed, int memoryMessages,
                             List<String> injectionIndicators, boolean humanReviewRequired) {
    }

    public ChatAnswer chat(String caseId, String rawQuestion, ProcessorMode requestedMode) {
        CaseSnapshot c = caseService.snapshot(caseId);
        String question = privacyGuard.redact(rawQuestion.trim());
        List<String> injection = privacyGuard.injectionIndicators(question);
        ProcessorMode mode = requestedMode != null ? requestedMode : properties.getProcessorMode();
        String context = caseContext(c);
        String answer = null;
        boolean fallback = false;
        if (mode == ProcessorMode.LLM) {
            try {
                answer = chatClient.prompt()
                        .system(prompts.render("chat-system.st", Map.of("caseId", caseId, "caseContext", context)))
                        .user(question)
                        .advisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                        .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, caseId))
                        .call().content();
                answer = privacyGuard.redact(answer == null ? "" : answer.trim());
            } catch (RuntimeException e) {
                log.warn("Chat model unavailable for {}: {}", caseId, e.toString());
                fallback = true;
            }
        }
        if (answer == null) {
            answer = deterministicAnswer(c, fallback);
            chatMemory.add(caseId, List.of(new UserMessage(question), new AssistantMessage(answer)));
        }
        audit.append(caseId, "CHAT_EXCHANGE", ActorType.HUMAN, "investigator", "Case-scoped follow-up question ("
                + question.length() + " chars, sha " + Hashing.sha256(question).substring(0, 12) + ") answered in "
                + (fallback ? "RULES fallback" : mode) + " mode" + (injection.isEmpty() ? "" : "; injection text "
                + "ignored"), question);
        return new ChatAnswer(caseId, answer, fallback ? ProcessorMode.RULES.name() : mode.name(), fallback,
                chatMemory.get(caseId).size(), injection, true);
    }

    private String caseContext(CaseSnapshot c) {
        StringBuilder sb = new StringBuilder(formatter.caseSummary(c));
        recommendations.findFirstByCaseIdOrderByCreatedAtDesc(c.caseId()).ifPresent(r -> sb.append("\n\n")
                .append(recommendationText(r)));
        return sb.toString();
    }

    private String recommendationText(RecommendationEntity r) {
        String cites = citations.findByRecommendationId(r.getRecommendationId()).stream()
                .map(p -> p.getChunkId() + " (" + p.getSource() + " section " + p.getSection() + ")")
                .collect(Collectors.joining(", "));
        return "LATEST RECOMMENDATION (" + r.getMode() + ", advisory): classification " + r.getClassification()
                + ", route " + r.getRoute() + ", risk " + r.getRisk() + ", confidence " + r.getConfidence()
                + "\nevidence: " + String.join("; ", r.getEvidenceSummary())
                + "\nmissing information: " + (r.getMissingInformation().isEmpty() ? "none"
                : String.join("; ", r.getMissingInformation()))
                + "\ncontradictions: " + (r.getContradictions().isEmpty() ? "none"
                : String.join("; ", r.getContradictions()))
                + "\npolicy citations: " + (cites.isEmpty() ? "none" : cites)
                + "\nrules fired: " + (r.getRulesFired().isEmpty() ? "none" : String.join(", ", r.getRulesFired()))
                + "\nSLA: " + r.getSlaQueue() + " by " + r.getSlaTargetAt()
                + "\nrationale: " + r.getRationale();
    }

    private String deterministicAnswer(CaseSnapshot c, boolean fallback) {
        String prefix = fallback ? "Model-assisted chat is unavailable, so this is a deterministic summary. "
                : "Rules mode: deterministic summary. ";
        return recommendations.findFirstByCaseIdOrderByCreatedAtDesc(c.caseId())
                .map(r -> prefix + "Case " + c.caseId() + " is recommended as " + r.getClassification() + " for the "
                        + r.getRoute() + " queue (risk " + r.getRisk() + "). Missing information: "
                        + (r.getMissingInformation().isEmpty() ? "none" : String.join("; ",
                        r.getMissingInformation())) + ". A human reviewer owns the final disposition.")
                .orElse(prefix + "Case " + c.caseId() + " has not been analysed yet; run an analysis first.");
    }
}
