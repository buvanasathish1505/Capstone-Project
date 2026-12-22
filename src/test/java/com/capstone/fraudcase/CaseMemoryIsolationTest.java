package com.capstone.fraudcase;

import com.capstone.fraudcase.application.CaseChatService;
import com.capstone.fraudcase.application.FraudCaseService;
import com.capstone.fraudcase.domain.Enums.ProcessorMode;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.messages.Message;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/** T08: a fact introduced in case A cannot be recalled in case B. */
@SpringBootTest
@ActiveProfiles("test")
@Import(TestModelConfig.class)
class CaseMemoryIsolationTest {

    @Autowired
    FraudCaseService service;
    @Autowired
    CaseChatService chat;
    @Autowired
    ChatMemory memory;
    @Autowired
    ScriptedChatModel model;

    @Test
    void t08_factFromCaseA_isNotVisibleToCaseB() {
        String caseA = service.createCase(Cases.t01Unauthorised());
        String caseB = service.createCase(Cases.t02MerchantDispute());
        model.reset();
        model.fallback(p -> "Noted for this case.");

        chat.chat(caseA, "Note for this case: the customer's code word is BLUE-FALCON-77.", ProcessorMode.LLM);
        int promptsBefore = model.prompts().size();
        var answer = chat.chat(caseB, "What is the customer's code word?", ProcessorMode.LLM);

        String caseBPrompt = model.prompts().get(promptsBefore).getInstructions().stream().map(Message::getText)
                .reduce("", String::concat);
        assertThat(caseBPrompt).doesNotContain("BLUE-FALCON-77").contains(caseB).doesNotContain(caseA);
        assertThat(memory.get(caseB)).noneMatch(m -> m.getText().contains("BLUE-FALCON-77"));
        assertThat(memory.get(caseA)).anyMatch(m -> m.getText().contains("BLUE-FALCON-77"));
        assertThat(answer.answer()).doesNotContain("BLUE-FALCON-77");

        chat.chat(caseA, "Repeat the code word.", ProcessorMode.LLM);
        String caseAFollowUp = model.prompts().get(model.prompts().size() - 1).getInstructions().stream()
                .map(Message::getText).reduce("", String::concat);
        assertThat(caseAFollowUp).contains("BLUE-FALCON-77");
    }

    @Test
    void rulesModeChat_staysInCaseMemory_withoutModel() {
        String caseA = service.createCase(Cases.t03Duplicate());
        service.analyze(caseA, ProcessorMode.RULES, null);
        var answer = chat.chat(caseA, "Why this route?", ProcessorMode.RULES);
        assertThat(answer.answer()).contains("PAYMENT_OPERATIONS").contains("human reviewer");
        assertThat(memory.get(caseA)).hasSize(2);
    }
}
