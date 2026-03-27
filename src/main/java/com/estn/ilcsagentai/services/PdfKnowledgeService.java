package com.estn.ilcsagentai.services;

import jakarta.annotation.PostConstruct;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

@Service
public class PdfKnowledgeService {

    public static final String DEFAULT_SESSION_ID = "default";
    private static final Logger logger = LoggerFactory.getLogger(PdfKnowledgeService.class);
    private static final Pattern NEWLINES = Pattern.compile("\\n{3,}");

    @Value("${agent.pdf.path:}")
    private String pdfPath;
    @Value("${agent.mistral.base-url:https://api.mistral.ai/v1}")
    private String mistralBaseUrl;
    @Value("${agent.mistral.api-key:}")
    private String mistralApiKey;
    @Value("${agent.mistral.embedding-model:mistral-embed}")
    private String mistralEmbeddingModel;

    private final Map<String, List<ChunkVector>> vectorsBySession = new ConcurrentHashMap<>();

    @PostConstruct
    public void init() {
        if (pdfPath == null || pdfPath.isBlank()) {
            logger.warn("No default PDF path configured. Users can still upload PDFs with /uploadPdf.");
            return;
        }

        try (PDDocument document = Loader.loadPDF(new java.io.File(pdfPath))) {
            PDFTextStripper textStripper = new PDFTextStripper();
            String text = textStripper.getText(document);
            List<String> chunks = splitIntoChunks(text);
            List<ChunkVector> vectors = buildVectors(chunks);
            vectorsBySession.put(DEFAULT_SESSION_ID, vectors);
            logger.info("Default PDF loaded from {} with {} chunks (Mistral embeddings)", pdfPath, vectors.size());
        } catch (IOException e) {
            logger.error("Failed to load PDF from {}", pdfPath, e);
        }
    }

    public int indexPdf(String sessionId, MultipartFile file) throws IOException {
        String normalizedSessionId = normalizeSessionId(sessionId);
        try (PDDocument document = Loader.loadPDF(file.getBytes())) {
            PDFTextStripper textStripper = new PDFTextStripper();
            String text = textStripper.getText(document);
            List<String> chunks = splitIntoChunks(text);
            List<ChunkVector> vectors = buildVectors(chunks);
            vectorsBySession.put(normalizedSessionId, vectors);
            return vectors.size();
        }
    }

    public boolean hasPdf(String sessionId) {
        String normalizedSessionId = normalizeSessionId(sessionId);
        List<ChunkVector> vectors = vectorsBySession.get(normalizedSessionId);
        return vectors != null && !vectors.isEmpty();
    }

    public boolean clearSessionPdf(String sessionId) {
        String normalizedSessionId = normalizeSessionId(sessionId);
        if (DEFAULT_SESSION_ID.equals(normalizedSessionId)) {
            return false;
        }
        return vectorsBySession.remove(normalizedSessionId) != null;
    }

    public String getRelevantContext(String question, int topK, String sessionId) {
        String normalizedSessionId = normalizeSessionId(sessionId);
        List<ChunkVector> vectors = vectorsBySession.get(normalizedSessionId);
        if ((vectors == null || vectors.isEmpty()) && !DEFAULT_SESSION_ID.equals(normalizedSessionId)) {
            vectors = vectorsBySession.get(DEFAULT_SESSION_ID);
        }

        if (vectors == null || vectors.isEmpty()) {
            return "";
        }

        double[] questionVector = embedSingle(question);
        if (questionVector.length == 0) {
            return vectors.stream()
                    .limit(topK)
                    .map(ChunkVector::chunk)
                    .reduce((a, b) -> a + "\n\n" + b)
                    .orElse("");
        }

        return vectors.stream()
                .map(v -> new ScoredChunk(v.chunk(), cosineSimilarity(v.vector(), questionVector)))
                .sorted(Comparator.comparingDouble(ScoredChunk::score).reversed())
                .limit(topK)
                .map(ScoredChunk::chunk)
                .reduce((a, b) -> a + "\n\n" + b)
                .orElse("");
    }

    private List<String> splitIntoChunks(String text) {
        List<String> chunks = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return chunks;
        }

        String normalized = NEWLINES.matcher(text.replace("\r", "")).replaceAll("\n\n").trim();
        int chunkSize = 1400;
        int overlap = 250;

        int start = 0;
        while (start < normalized.length()) {
            int end = Math.min(start + chunkSize, normalized.length());
            String chunk = normalized.substring(start, end).trim();
            if (!chunk.isBlank()) {
                chunks.add(chunk);
            }
            if (end == normalized.length()) {
                break;
            }
            start = Math.max(0, end - overlap);
        }
        return chunks;
    }

    private List<ChunkVector> buildVectors(List<String> chunks) {
        List<ChunkVector> vectors = new ArrayList<>();
        if (chunks.isEmpty()) {
            return vectors;
        }

        int batchSize = 16;
        for (int i = 0; i < chunks.size(); i += batchSize) {
            int end = Math.min(i + batchSize, chunks.size());
            List<String> batch = chunks.subList(i, end);
            List<double[]> embeddings = embedBatch(batch);
            for (int j = 0; j < batch.size() && j < embeddings.size(); j++) {
                if (embeddings.get(j).length > 0) {
                    vectors.add(new ChunkVector(batch.get(j), embeddings.get(j)));
                }
            }
        }

        return vectors;
    }

    private List<double[]> embedBatch(List<String> inputs) {
        if (mistralApiKey == null || mistralApiKey.isBlank()) {
            logger.warn("Mistral API key missing. Set agent.mistral.api-key.");
            return List.of();
        }

        RestClient client = RestClient.builder()
                .baseUrl(mistralBaseUrl)
                .defaultHeader("Authorization", "Bearer " + mistralApiKey)
                .build();

        EmbeddingRequest request = new EmbeddingRequest(mistralEmbeddingModel, inputs);
        EmbeddingResponse response = client.post()
                .uri("/embeddings")
                .body(request)
                .retrieve()
                .body(EmbeddingResponse.class);

        if (response == null || response.data() == null) {
            return List.of();
        }

        List<double[]> vectors = new ArrayList<>();
        for (EmbeddingData item : response.data()) {
            if (item.embedding() == null) {
                vectors.add(new double[0]);
                continue;
            }
            double[] vector = new double[item.embedding().size()];
            for (int i = 0; i < item.embedding().size(); i++) {
                vector[i] = item.embedding().get(i);
            }
            vectors.add(vector);
        }
        return vectors;
    }

    private double[] embedSingle(String input) {
        List<double[]> vectors = embedBatch(List.of(input));
        if (vectors.isEmpty()) {
            return new double[0];
        }
        return vectors.get(0);
    }

    private double cosineSimilarity(double[] a, double[] b) {
        if (a.length == 0 || b.length == 0 || a.length != b.length) {
            return -1.0;
        }

        double dot = 0.0;
        double normA = 0.0;
        double normB = 0.0;
        for (int i = 0; i < a.length; i++) {
            dot += a[i] * b[i];
            normA += a[i] * a[i];
            normB += b[i] * b[i];
        }
        if (normA == 0 || normB == 0) {
            return -1.0;
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    private String normalizeSessionId(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return DEFAULT_SESSION_ID;
        }
        return sessionId.trim();
    }

    private record ChunkVector(String chunk, double[] vector) {
    }

    private record ScoredChunk(String chunk, double score) {
    }

    private record EmbeddingRequest(String model, List<String> input) {
    }

    private record EmbeddingResponse(List<EmbeddingData> data) {
    }

    private record EmbeddingData(List<Double> embedding) {
    }
}
