package com.estn.ilcsagentai.controller;

import ch.qos.logback.classic.spi.ConfiguratorRank;
import com.estn.ilcsagentai.agents.AiAgent;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import reactor.core.publisher.Flux;

@RestController
@CrossOrigin("*")
public class AiAgentController {
    @Autowired
    private AiAgent aiAgent;

    @GetMapping(value = "/askAgent", produces = MediaType.TEXT_PLAIN_VALUE)
    public Flux<String> askAgent(@RequestParam(defaultValue = "Bonjour") String question) {
        return aiAgent.onQuestion(question);

    }
}
