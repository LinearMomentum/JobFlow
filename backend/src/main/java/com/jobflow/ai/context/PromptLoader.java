package com.jobflow.ai.context;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class PromptLoader {

    public String load(String resourceName) {
        ClassPathResource resource = new ClassPathResource("prompts/" + resourceName);
        try (InputStream input = resource.getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
        catch (IOException ex) {
            throw new IllegalStateException("Cannot load prompt: " + resourceName, ex);
        }
    }
}
