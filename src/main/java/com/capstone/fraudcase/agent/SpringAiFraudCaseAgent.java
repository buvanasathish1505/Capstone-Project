package com.capstone.fraudcase.agent;

import com.capstone.fraudcase.application.AuditService;
import com.capstone.fraudcase.application.CaseFormatter;
import com.capstone.fraudcase.application.EvidenceCollector;
import com.capstone.fraudcase.application.FraudCaseProcessor;
import com.capstone.fraudcase.application.PrivacyGuard;
import com.capstone.fraudcase.config.CapstoneProperties;
import com.capstone.fraudcase.config.CapstoneProperties.FailureFallback;
import com.capstone.fraudcase.domain.CaseSnapshot.TransactionSnapshot;
import com.capstone.fraudcase.domain.Enums.ActorType;
import com.capstone.fraudcase.domain.Enums.Classification;
import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import com.capstone.fraudcase.domain.Enums.RiskLevel;
import com.capstone.fraudcase.domain.Enums.Route;
import com.capstone.fraudcase.domain.FraudCaseContext;
import com.capstone.fraudcase.domain.FraudCaseRecommendation;
import com.capstone.fraudcase.domain.PolicyChunk;
import com.capstone.fraudcase.domain.PolicyCitationView;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.converter.BeanOutputConverter;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.ollama.OllamaChatModel;
import org.springframework.ai.ollama.api.OllamaChatOptions;
import org.springframework.ai.template.NoOpTemplateRenderer;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Spring AI implementation of the processor contract.
 * <ol>
 * <li>Act/observe: ChatClient with case-scoped {@link AgentToolset}; the model selects optional evidence tools.</li>
 * <li>Decide: ChatClient with prompt templates and a JSON schema from {@link BeanOutputConverter}.</li>
 * <li>Validate: {@link RecommendationValidator}; bounded repair retries; then safe manual-review (or rules) fallback.</li>
 * </ol>
 * Raw model output and validation details are never returned to clients; only sanitised error categories are kept.
 */
@Component
public class SpringAiFraudCaseAgent implements FraudCaseProcessor {

    private static final Logger log = LoggerFactory.getLogger(SpringAiFraudCaseAgent.class);
    private static final int TOOL_PHASE_MAX_TOKENS = 300;
    private static final int DECISION_MAX_TOKENS = 900;
    private static final int MAX_TOOL_ROUNDS = 2;

    private final ChatClient chatClient;
    private final ChatModel chatModel;
    private final EvidenceCollector collector;
    private final AuditService audit;
    private final PrivacyGuard privacyGuard;
    private final CaseFormatter formatter;
    private final PromptLibrary prompts;
    private final RecommendationValidator validator;
    private final RulesFraudCaseAgent rules;
    private final CapstoneProperties properties;
    private final BeanOutputConverter<LlmRecommendationDto> converter;
    private final String modelName;
    private final ToolCallingManager toolCallingManager = ToolCallingManager.builder().build();

    public SpringAiFraudCaseAgent(ChatModel chatModel, EvidenceCollector collector, AuditService audit,
                                  PrivacyGuard privacyGuard, CaseFormatter formatter, PromptLibrary prompts,
                                  RecommendationValidator validator, RulesFraudCaseAgent rules,
                                  CapstoneProperties properties, ObjectMapper objectMapper) {
        this.chatModel = chatModel;
        this.chatClient = ChatClient.builder(chatModel).defaultTemplateRenderer(new NoOpTemplateRenderer()).build();
        this.collector = collector;
        this.audit = audit;
        this.privacyGuard = privacyGuard;
        this.formatter = formatter;
        this.prompts = prompts;
        this.validator = validator;
        this.rules = rules;
        this.properties = properties;
        this.converter = new BeanOutputConverter<>(LlmRecommendationDto.class, objectMapper.copy()
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false));
        this.modelName = describeModel(chatModel);
    }

    @Override
    public ProcessorMode mode() {
        return ProcessorMode.LLM;
    }

    public String modelName() {
        return modelName;
    }

    @Override
    public FraudCaseRecommendation analyze(FraudCaseContext ctx) {
        String system = prompts.raw("system.st");
        try {
            actAndObserve(ctx, system);
        } catch (RuntimeException e) {
            log.warn("Model tool phase failed for {}: {}", ctx.caseId(), e.toString());
            return fallback(ctx, List.of("model unavailable during tool selection (" + e.getClass().getSimpleName()
                    + ")"));
        }

        List<PolicyChunk> chunks = ctx.evidence().retrievedChunks();
        Set<String> chunkIds = chunks.stream().map(PolicyChunk::chunkId).collect(Collectors.toSet());
        String decidePrompt = prompts.render("decide.st", decideVariables(ctx, chunks));
        List<String> attemptErrors = new ArrayList<>();
        String previous = null;
        List<String> lastErrors = List.of();
        int maxAttempts = properties.getLlm().getMaxAttempts();
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            String content;
            try {
                var request = chatClient.prompt().options(decisionOptions()).system(system).user(decidePrompt);
                if (previous != null) {
                    request = chatClient.prompt().options(decisionOptions()).system(system)
                            .messages(new UserMessage(decidePrompt),
                                    new org.springframework.ai.chat.messages.AssistantMessage(previous))
                            .user(prompts.render("repair.st", Map.of("errors", String.join("\n- ", lastErrors),
                                    "outputSchema", converter.getFormat())));
                }
                content = request.call().content();
            } catch (RuntimeException e) {
                attemptErrors.add("attempt " + attempt + ": model call failed (" + e.getClass().getSimpleName() + ")");
                log.warn("Model decision call failed for {}: {}", ctx.caseId(), e.toString());
                continue;
            }
            LlmRecommendationDto dto;
            try {
                dto = converter.convert(stripFences(content));
            } catch (RuntimeException e) {
                lastErrors = List.of("response is not valid JSON matching the schema");
                attemptErrors.add("attempt " + attempt + ": malformed JSON");
                previous = CaseFormatter.truncate(content, 2000);
                continue;
            }
            List<String> errors = validator.validate(dto, chunkIds);
            if (errors.isEmpty()) {
                audit.append(ctx.caseId(), "MODEL_OUTPUT_VALIDATED", ActorType.MODEL, modelName,
                        "Structured output valid on attempt " + attempt, content);
                return toRecommendation(ctx, dto, chunks, attemptErrors);
            }
            lastErrors = errors;
            attemptErrors.add("attempt " + attempt + ": " + errors.size() + " validation error(s): "
                    + summarise(errors));
            previous = CaseFormatter.truncate(content, 2000);
        }
        audit.append(ctx.caseId(), "MODEL_OUTPUT_REJECTED", ActorType.SYSTEM, "recommendation-validator",
                "Model output invalid after " + maxAttempts + " attempt(s); fallback "
                        + properties.getLlm().getOnFailure(), String.join("\n", attemptErrors));
        return fallback(ctx, attemptErrors);
    }

    private void actAndObserve(FraudCaseContext ctx, String system) {
        var c = ctx.caseSnapshot();
        Map<String, Object> vars = new HashMap<>();
        vars.put("investigationGoal", goal(ctx));
        vars.put("caseSummary", formatter.caseSummary(c));
        vars.put("plan", String.join("\n", ctx.plan().steps().stream().map(s -> "- " + s).toList()));
        vars.put("toolEvidence", formatter.evidence(ctx.evidence()));
        vars.put("optionalTools", String.join(", ", ctx.plan().optionalTools()) + ", retrievePolicyEvidence, "
                + "saveAuditEvent");
        vars.put("transactionIds", c.transactions().stream().map(TransactionSnapshot::transactionId)
                .collect(Collectors.joining(", ")));
        vars.put("merchantRefs", c.transactions().stream().map(TransactionSnapshot::merchant).distinct()
                .collect(Collectors.joining(", ")));
        var toolset = new AgentToolset(ctx, collector, audit, privacyGuard,
                properties.getTools().getMaxModelToolCalls());
        String observations = boundedToolLoop(system, prompts.render("investigate.st", vars), toolset);
        audit.append(ctx.caseId(), "MODEL_TOOL_SELECTION", ActorType.MODEL, modelName,
                "Model selected tools " + ctx.evidence().modelSelectedTools() + " (" + toolset.callCount()
                        + " call(s))", observations == null ? "" : observations);
    }

    /**
     * User-controlled tool execution: the model proposes tool calls through ChatClient, the application executes
     * them with {@link ToolCallingManager}, and the loop stops after {@link #MAX_TOOL_ROUNDS} rounds so a small
     * model cannot loop on tools. The observations are evidence already captured by the toolset.
     */
    private String boundedToolLoop(String system, String user, AgentToolset toolset) {
        ChatOptions options = toolOptions(ToolCallbacks.from(toolset));
        Prompt prompt = new Prompt(List.of(new SystemMessage(system), new UserMessage(user)), options);
        ChatResponse response = chatClient.prompt(prompt).call().chatResponse();
        for (int round = 1; response != null && response.hasToolCalls(); round++) {
            ToolExecutionResult result = toolCallingManager.executeToolCalls(prompt, response);
            if (round >= MAX_TOOL_ROUNDS) {
                return "Tool rounds limit reached after " + toolset.callCount() + " call(s).";
            }
            prompt = new Prompt(result.conversationHistory(), options);
            response = chatClient.prompt(prompt).call().chatResponse();
        }
        return response == null || response.getResult() == null ? ""
                : response.getResult().getOutput().getText();
    }

    private Map<String, Object> decideVariables(FraudCaseContext ctx, List<PolicyChunk> chunks) {
        Map<String, Object> vars = new HashMap<>();
        vars.put("investigationGoal", goal(ctx));
        vars.put("caseSummary", formatter.caseSummary(ctx.caseSnapshot()));
        vars.put("toolEvidence", formatter.evidence(ctx.evidence()));
        vars.put("missingInformation", ctx.evidence().missingInformation().isEmpty() ? "none"
                : String.join("; ", ctx.evidence().missingInformation()));
        vars.put("contradictions", ctx.evidence().contradictions().isEmpty() ? "none"
                : String.join("; ", ctx.evidence().contradictions()));
        vars.put("policyContext", formatter.policyContext(chunks));
        vars.put("conversationContext", "(none - initial analysis)");
        vars.put("guardrails", "humanReviewRequired=true; advisory only; no financial or customer actions; cite only "
                + "listed chunkIds; abstain to MANUAL_REVIEW when policy context is absent");
        vars.put("outputSchema", converter.getFormat());
        return vars;
    }

    private String goal(FraudCaseContext ctx) {
        return "Triage dispute case " + ctx.caseId() + " (initial intent " + ctx.plan().initialIntent()
                + "): recommend classification, risk and investigation route for a human reviewer.";
    }

    private FraudCaseRecommendation toRecommendation(FraudCaseContext ctx, LlmRecommendationDto dto,
                                                     List<PolicyChunk> chunks, List<String> attemptErrors) {
        Map<String, PolicyChunk> byId = chunks.stream().collect(Collectors.toMap(PolicyChunk::chunkId, c -> c,
                (a, b) -> a));
        List<PolicyCitationView> citations = (dto.policyCitations() == null ? List.<String>of()
                : dto.policyCitations()).stream().distinct().map(byId::get)
                .map(c -> new PolicyCitationView(c.source(), c.section(), c.chunkId(), c.documentId(), c.version(),
                        c.score())).toList();
        return FraudCaseRecommendation.builder(ctx.caseId(), ProcessorMode.LLM)
                .classification(Classification.valueOf(dto.classification().trim()))
                .riskLevel(RiskLevel.valueOf(dto.riskLevel().trim()))
                .route(Route.valueOf(dto.recommendedRoute().trim()))
                .confidence(dto.confidence())
                .evidenceSummary(clean(dto.evidenceSummary(), 10))
                .citations(citations)
                .missing(clean(dto.missingInformation(), 10))
                .contradictions(clean(dto.contradictions(), 10))
                .rationale(privacyGuard.redact(dto.rationale().trim()))
                .validationErrors(attemptErrors)
                .modelName(modelName)
                .promptVersion(properties.getLlm().getPromptVersion())
                .build();
    }

    private FraudCaseRecommendation fallback(FraudCaseContext ctx, List<String> errors) {
        if (properties.getLlm().getOnFailure() == FailureFallback.RULES) {
            return rules.analyze(ctx).toBuilder().schemaValid(false).validationErrors(errors).fallbackUsed(true)
                    .guardrail("G-LLM-FALLBACK: model output unavailable or invalid; deterministic rules used")
                    .build();
        }
        return FraudCaseRecommendation.builder(ctx.caseId(), ProcessorMode.LLM)
                .classification(Classification.INSUFFICIENT_EVIDENCE).riskLevel(RiskLevel.MEDIUM)
                .route(Route.MANUAL_REVIEW).confidence(0.0)
                .evidenceSummary(RulesFraudCaseAgent.evidenceSummary(ctx.evidence()))
                .addMissing("valid model recommendation (model output unavailable or failed validation)")
                .rationale("The model did not return a valid structured recommendation, so the case is routed to "
                        + "manual review with the collected evidence.")
                .schemaValid(false).validationErrors(errors).fallbackUsed(true)
                .guardrail("G-LLM-FALLBACK: manual review after " + properties.getLlm().getMaxAttempts()
                        + " bounded attempt(s)")
                .modelName(modelName).promptVersion(properties.getLlm().getPromptVersion())
                .build();
    }

    private ChatOptions toolOptions(ToolCallback[] tools) {
        if (chatModel instanceof OllamaChatModel) {
            return OllamaChatOptions.builder().temperature(0.0).numPredict(TOOL_PHASE_MAX_TOKENS)
                    .toolCallbacks(tools).internalToolExecutionEnabled(false).build();
        }
        return ToolCallingChatOptions.builder().temperature(0.0).toolCallbacks(tools)
                .internalToolExecutionEnabled(false).build();
    }

    private ChatOptions decisionOptions() {
        if (chatModel instanceof OllamaChatModel) {
            return OllamaChatOptions.builder().temperature(0.0).numPredict(DECISION_MAX_TOKENS)
                    .format(converter.getJsonSchemaMap()).build();
        }
        return ChatOptions.builder().temperature(0.0).build();
    }

    private static String describeModel(ChatModel model) {
        if (model instanceof OllamaChatModel) {
            var opts = model.getDefaultOptions();
            return "ollama:" + (opts != null && opts.getModel() != null ? opts.getModel() : "default");
        }
        return model.getClass().getSimpleName();
    }

    static String stripFences(String content) {
        if (content == null) {
            return "";
        }
        String s = content.trim();
        if (s.startsWith("```")) {
            s = s.replaceFirst("^```(json)?", "").replaceFirst("```\\s*$", "").trim();
        }
        int start = s.indexOf('{');
        int end = s.lastIndexOf('}');
        return start >= 0 && end > start ? s.substring(start, end + 1) : s;
    }

    private List<String> clean(List<String> items, int max) {
        if (items == null) {
            return List.of();
        }
        return items.stream().filter(i -> i != null && !i.isBlank()).map(i -> privacyGuard.redact(
                CaseFormatter.truncate(i.trim(), 300))).distinct().limit(max).toList();
    }

    private static String summarise(List<String> errors) {
        return errors.stream().map(e -> e.length() > 80 ? e.substring(0, 80) + "..." : e)
                .collect(Collectors.joining("; "));
    }
}
