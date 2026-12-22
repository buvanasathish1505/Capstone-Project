package com.capstone.fraudcase;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.function.Function;

/** Deterministic test double for the chat model: scripted replies and captured prompts. No network access. */
public class ScriptedChatModel implements ChatModel {

    private final Deque<String> replies = new ArrayDeque<>();
    private final List<Prompt> prompts = new ArrayList<>();
    private Function<Prompt, String> fallback = p -> "No additional observations.";

    @Override
    public synchronized ChatResponse call(Prompt prompt) {
        prompts.add(prompt);
        String text = replies.isEmpty() ? fallback.apply(prompt) : replies.poll();
        if ("__THROW__".equals(text)) {
            throw new IllegalStateException("model endpoint unavailable");
        }
        return new ChatResponse(List.of(new Generation(new AssistantMessage(text))));
    }

    public synchronized void reset() {
        replies.clear();
        prompts.clear();
        fallback = p -> "No additional observations.";
    }

    /** Replies are consumed in order: first the tool-selection turn, then decision/repair turns. */
    public synchronized void script(String... texts) {
        replies.addAll(List.of(texts));
    }

    public synchronized void fallback(Function<Prompt, String> f) {
        this.fallback = f;
    }

    public synchronized List<Prompt> prompts() {
        return List.copyOf(prompts);
    }

    public synchronized String allPromptText() {
        StringBuilder sb = new StringBuilder();
        prompts.forEach(p -> p.getInstructions().forEach(m -> sb.append(m.getText()).append('\n')));
        return sb.toString();
    }
}
