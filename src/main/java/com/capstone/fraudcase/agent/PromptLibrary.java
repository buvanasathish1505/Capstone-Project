package com.capstone.fraudcase.agent;

import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

/** Loads versioned prompt templates from {@code classpath:prompts/} and renders them with Spring AI PromptTemplate. */
@Component
public class PromptLibrary {

    public String raw(String name) {
        try {
            return new ClassPathResource("prompts/" + name).getContentAsString(StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public String render(String name, Map<String, Object> variables) {
        return new PromptTemplate(raw(name)).render(variables);
    }
}
