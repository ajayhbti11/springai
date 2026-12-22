package com.springai.openai.controller;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.openai.OpenAiChatOptions;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class PromptStuffingController {

    private final ChatClient chatClient;

    public PromptStuffingController(@Qualifier("hrAdvisorChatClient")
                                         ChatClient chatClient) {
        this.chatClient = chatClient;
    }

    @Value("classpath:/promptTemplates/systemPromptTemplate.st")
    Resource systemPromptTemplate;

    @GetMapping("/prompt-stuffing")
    public String promptStuffing(@RequestParam("message") String message) {
        return chatClient
                .prompt()
                // Spring AI 2.x: .options() takes a ChatOptions.Builder — do NOT call .build()
//                .options(OpenAiChatOptions.builder()
//                        .model("gpt-4o"))
                //I have commented it then it will go with direct LLM
                //.system(systemPromptTemplate)
                .user(message)
                //.call().chatClientResponse();
                //.call().entity();
                .call().content();
    }
}
