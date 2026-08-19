package com.example.ss06hw04.config;

import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class BankingAgentConfig {

    /**
     * Spring AI 2.x replacement for the former InMemoryChatMemory. The default
     * repository used by MessageWindowChatMemory is in-memory.
     */
    @Bean
    ChatMemory chatMemory() {
        return MessageWindowChatMemory.builder()
                .maxMessages(20)
                .build();
    }
}
