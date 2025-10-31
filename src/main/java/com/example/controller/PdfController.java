package com.example.controller;

import com.example.service.TextractService;
import com.example.service.BedrockService;
import com.example.service.TokenUsageService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;

@RestController
@RequestMapping("/api/pdf")
public class PdfController {
    
    private static final Logger logger = LoggerFactory.getLogger(PdfController.class);
    
    @Autowired
    private TextractService textractService;
    
    @Autowired
    private BedrockService bedrockService;
    
    @Autowired
    private TokenUsageService tokenUsageService;
    
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    @PostMapping("/extract")
    public ResponseEntity<Map<String, Object>> extractText(@RequestParam("file") MultipartFile file) {
        logger.info("Starting PDF text extraction with Textract for file: {}", file.getOriginalFilename());
        
        try {
            if (file.isEmpty()) {
                logger.warn("Empty file uploaded");
                return ResponseEntity.badRequest().body(Map.of("error", "File is empty"));
            }
            
            logger.info("Processing PDF with AWS Textract...");
            String extractedText = textractService.extractText(file.getBytes());
            logger.info("Textract completed. Extracted {} characters", extractedText.length());
            
            logger.info("PDF text extraction completed successfully");
            return ResponseEntity.ok(Map.of(
                "extractedText", extractedText,
                "success", true
            ));
            
        } catch (Exception e) {
            logger.error("Error processing PDF: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError()
                .body(Map.of("error", "Error processing PDF: " + e.getMessage(), "success", false));
        }
    }
    
    @PostMapping("/extract-personal-info")
    public ResponseEntity<Map<String, Object>> extractPersonalInfo(@RequestParam("file") MultipartFile file) {
        logger.info("Starting personal info extraction with Textract for file: {}", file.getOriginalFilename());
        
        try {
            if (file.isEmpty()) {
                logger.warn("Empty file uploaded");
                return ResponseEntity.badRequest().body(Map.of("error", "File is empty"));
            }
            
            logger.info("Processing PDF with AWS Textract (tables + text)...");
            String extractedText = textractService.extractTablesAndText(file.getBytes());
            logger.info("Textract processing completed. Extracted {} characters", extractedText.length());
            
            logger.info("Extracting personal info with Bedrock...");
            String personalInfoJson = bedrockService.extractPersonalInfo(extractedText);
            logger.info("Bedrock extraction completed. Raw response: {}", personalInfoJson);
            
            logger.info("Cleaning JSON response...");
            String cleanJson = personalInfoJson.trim();
            if (cleanJson.startsWith("```json")) {
                cleanJson = cleanJson.substring(7);
            }
            if (cleanJson.startsWith("```")) {
                cleanJson = cleanJson.substring(3);
            }
            if (cleanJson.endsWith("```")) {
                cleanJson = cleanJson.substring(0, cleanJson.length() - 3);
            }
            cleanJson = cleanJson.trim();
            
            logger.info("Parsing JSON response...");
            Map<String, Object> personalInfo = objectMapper.readValue(cleanJson, Map.class);
            logger.info("Successfully parsed {} fields: {}", personalInfo.size(), personalInfo.keySet());
            
            logger.info("Personal info extraction completed successfully");
            return ResponseEntity.ok(Map.of(
                "personalInfo", personalInfo,
                "fullText", extractedText,
                "success", true
            ));
            
        } catch (Exception e) {
            logger.error("Error processing PDF: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError()
                .body(Map.of("error", "Error processing PDF: " + e.getMessage(), "success", false));
        }
    }
    
    @PostMapping("/extract-appointment-info")
    public ResponseEntity<Map<String, Object>> extractAppointmentInfo(@RequestParam("file") MultipartFile file) {
        logger.info("Starting appointment/dismissal extraction for file: {}", file.getOriginalFilename());
        
        try {
            if (file.isEmpty()) {
                logger.warn("Empty file uploaded");
                return ResponseEntity.badRequest().body(Map.of("error", "File is empty"));
            }
            
            logger.info("Processing PDF with AWS Textract (tables + text)...");
            String extractedText = textractService.extractTablesAndText(file.getBytes());
            logger.info("Textract processing completed. Extracted {} characters", extractedText.length());
            
            logger.info("Analyzing appointment/dismissal info with Bedrock...");
            String appointmentInfoJson = bedrockService.extractAppointmentInfo(extractedText);
            logger.info("Bedrock analysis completed. Raw response: {}", appointmentInfoJson);
            
            logger.info("Cleaning JSON response...");
            String cleanJson = appointmentInfoJson.trim();
            if (cleanJson.startsWith("```json")) {
                cleanJson = cleanJson.substring(7);
            }
            if (cleanJson.startsWith("```")) {
                cleanJson = cleanJson.substring(3);
            }
            if (cleanJson.endsWith("```")) {
                cleanJson = cleanJson.substring(0, cleanJson.length() - 3);
            }
            cleanJson = cleanJson.trim();
            
            logger.info("Parsing JSON response...");
            Map<String, Object> appointmentInfo = objectMapper.readValue(cleanJson, Map.class);
            logger.info("Successfully parsed {} fields: {}", appointmentInfo.size(), appointmentInfo.keySet());
            
            logger.info("Appointment/dismissal extraction completed successfully");
            return ResponseEntity.ok(Map.of(
                "data", appointmentInfo,
                "fullText", extractedText,
                "success", true
            ));
            
        } catch (Exception e) {
            logger.error("Error processing PDF: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError()
                .body(Map.of("error", "Error processing PDF: " + e.getMessage(), "success", false));
        }
    }
    
    @GetMapping("/token-usage/{sessionId}")
    public ResponseEntity<Map<String, Object>> getTokenUsage(@PathVariable String sessionId) {
        TokenUsageService.TokenUsage usage = tokenUsageService.getSessionUsage(sessionId);
        return ResponseEntity.ok(Map.of(
            "sessionId", sessionId,
            "inputTokens", usage.getInputTokens(),
            "outputTokens", usage.getOutputTokens(),
            "totalTokens", usage.getTotalTokens(),
            "estimatedCost", usage.getEstimatedCost(),
            "success", true
        ));
    }
}
