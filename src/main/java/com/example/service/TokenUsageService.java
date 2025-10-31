package com.example.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;

@Service
public class TokenUsageService {
    
    private static final Logger logger = LoggerFactory.getLogger(TokenUsageService.class);
    private final Map<String, TokenUsage> sessionUsage = new ConcurrentHashMap<>();
    
    public static class TokenUsage {
        private int inputTokens;
        private int outputTokens;
        private double estimatedCost;
        
        public TokenUsage(int inputTokens, int outputTokens, double estimatedCost) {
            this.inputTokens = inputTokens;
            this.outputTokens = outputTokens;
            this.estimatedCost = estimatedCost;
        }
        
        // Getters
        public int getInputTokens() { return inputTokens; }
        public int getOutputTokens() { return outputTokens; }
        public double getEstimatedCost() { return estimatedCost; }
        public int getTotalTokens() { return inputTokens + outputTokens; }
    }
    
    public TokenUsage calculateTokenUsage(String modelId, int inputTokens, int outputTokens) {
        double cost = calculateCost(modelId, inputTokens, outputTokens);
        TokenUsage usage = new TokenUsage(inputTokens, outputTokens, cost);
        
        logger.info("Token usage - Model: {}, Input: {}, Output: {}, Total: {}, Cost: ${}", 
                   modelId, inputTokens, outputTokens, usage.getTotalTokens(), String.format("%.6f", cost));
        
        return usage;
    }
    
    public void trackSessionUsage(String sessionId, TokenUsage usage) {
        sessionUsage.merge(sessionId, usage, (existing, newUsage) -> 
            new TokenUsage(
                existing.getInputTokens() + newUsage.getInputTokens(),
                existing.getOutputTokens() + newUsage.getOutputTokens(),
                existing.getEstimatedCost() + newUsage.getEstimatedCost()
            )
        );
    }
    
    public TokenUsage getSessionUsage(String sessionId) {
        return sessionUsage.getOrDefault(sessionId, new TokenUsage(0, 0, 0.0));
    }
    
    private double calculateCost(String modelId, int inputTokens, int outputTokens) {
        // Claude 3.5 Sonnet pricing (per 1000 tokens)
        if (modelId.contains("claude-3-5-sonnet")) {
            return (inputTokens * 0.003 + outputTokens * 0.015) / 1000.0;
        }
        // Claude 3 Haiku pricing (per 1000 tokens)
        if (modelId.contains("claude-3-haiku")) {
            return (inputTokens * 0.00025 + outputTokens * 0.00125) / 1000.0;
        }
        // Default pricing
        return (inputTokens * 0.001 + outputTokens * 0.005) / 1000.0;
    }
}