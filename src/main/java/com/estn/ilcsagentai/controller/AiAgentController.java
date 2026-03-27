package com.estn.ilcsagentai.controller;

import com.estn.ilcsagentai.agents.AiAgent;
import com.estn.ilcsagentai.services.PdfKnowledgeService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import reactor.core.publisher.Flux;

import java.io.IOException;
import java.util.Map;

@RestController
@CrossOrigin("*")
public class AiAgentController {
    @Autowired
    private AiAgent aiAgent;
    @Autowired
    private PdfKnowledgeService pdfKnowledgeService;

    @GetMapping(value = "/askAgent", produces = MediaType.TEXT_PLAIN_VALUE)
    public Flux<String> askAgent(@RequestParam(defaultValue = "Bonjour") String question,
                                 @RequestParam(defaultValue = PdfKnowledgeService.DEFAULT_SESSION_ID) String sessionId) {
        return aiAgent.onQuestion(question, sessionId);
    }

    @PostMapping(value = "/uploadPdf", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Map<String, Object> uploadPdf(@RequestParam("file") MultipartFile file,
                                         @RequestParam(defaultValue = PdfKnowledgeService.DEFAULT_SESSION_ID) String sessionId) throws IOException {
        if (file.isEmpty()) {
            return Map.of(
                    "ok", false,
                    "message", "Fichier PDF vide."
            );
        }
        int chunkCount = pdfKnowledgeService.indexPdf(sessionId, file);
        return Map.of(
                "ok", true,
                "sessionId", sessionId,
                "chunks", chunkCount,
                "filename", file.getOriginalFilename()
        );
    }

    @DeleteMapping(value = "/pdf")
    public Map<String, Object> deletePdf(@RequestParam(defaultValue = PdfKnowledgeService.DEFAULT_SESSION_ID) String sessionId) {
        boolean removed = pdfKnowledgeService.clearSessionPdf(sessionId);
        return Map.of(
                "ok", removed,
                "sessionId", sessionId,
                "message", removed ? "PDF supprime pour cette session." : "Aucun PDF de session a supprimer."
        );
    }
}
