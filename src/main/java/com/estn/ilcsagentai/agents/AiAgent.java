package com.estn.ilcsagentai.agents;

import com.estn.ilcsagentai.services.PdfKnowledgeService;
import com.estn.ilcsagentai.tools.AgentTools;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

@Service
public class AiAgent {
    private final ChatClient chatClient;
    private final PdfKnowledgeService pdfKnowledgeService;

    public AiAgent(ChatClient.Builder chatClient,
                   ChatMemory memory,
                   AgentTools agentTools,
                   PdfKnowledgeService pdfKnowledgeService) {
        this.pdfKnowledgeService = pdfKnowledgeService;
        this.chatClient = chatClient
                .defaultAdvisors(
                        MessageChatMemoryAdvisor.builder(memory).build())
                .defaultAdvisors(new SimpleLoggerAdvisor())
                .defaultTools(agentTools)
                .build();
    }

    public Flux<String> onQuestion(String question, String sessionId) {
        String pdfContext = pdfKnowledgeService.getRelevantContext(question, 4, sessionId);
        String pdfStatusInstruction = pdfKnowledgeService.hasPdf(sessionId)
                ? "Un PDF est disponible pour cette session."
                : "Aucun PDF n'est encore disponible pour cette session. Demande a l'utilisateur de televerser un PDF.";

        return chatClient.prompt()
                .system("""
                        Tu es un assistant utile.
                        Utilise en priorite le contenu du PDF fourni dans le contexte ci-dessous pour repondre.
                        Si l'information n'est pas dans le contexte PDF, dis-le clairement puis propose une reponse generale breve.
                        """)
                .system(pdfStatusInstruction)
                .system("Contexte PDF:\n" + pdfContext)
                .user(question)
                .stream()
                .content();

    }
}
