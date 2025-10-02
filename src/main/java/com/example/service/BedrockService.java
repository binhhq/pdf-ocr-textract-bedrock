package com.example.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.bedrock.BedrockClient;
import software.amazon.awssdk.services.bedrock.model.ListFoundationModelsRequest;
import software.amazon.awssdk.services.bedrockruntime.BedrockRuntimeClient;
import software.amazon.awssdk.services.bedrockruntime.model.InvokeModelRequest;
import software.amazon.awssdk.services.bedrockruntime.model.InvokeModelResponse;
import java.util.List;
import java.util.Map;

@Service
public class BedrockService {
    
    private static final Logger logger = LoggerFactory.getLogger(BedrockService.class);
    private final BedrockRuntimeClient bedrockClient;
    private final BedrockClient bedrockManagementClient;
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    public BedrockService() {
        this.bedrockClient = BedrockRuntimeClient.builder()
                .region(Region.AP_SOUTHEAST_1)
                .build();
        this.bedrockManagementClient = BedrockClient.builder()
                .region(Region.AP_SOUTHEAST_1)
                .build();
        
        // Log available models
        listAvailableModels();
    }
    
    private void listAvailableModels() {
        try {
            bedrockManagementClient.listFoundationModels(ListFoundationModelsRequest.builder().build())
                .modelSummaries()
                .forEach(model -> logger.info("Available model: {}", model.modelId()));
        } catch (Exception e) {
            logger.warn("Could not list models: {}", e.getMessage());
        }
    }
    
    public String extractPersonalInfo(String extractedText) {
        logger.info("Starting personal info extraction with Bedrock. Input length: {} characters", extractedText.length());
        
        String prompt = """
            Extract personal information for ALL people mentioned in this Vietnamese document and return as JSON format.
            
            Look for:
            1. Main person (document owner) - usually at the top
            2. Related persons (người có liên quan) - usually in tables
            3. Any other individuals mentioned with personal details
            
            For each person found, extract these fields if available:
            - ho_ten: Full name (Họ và tên)
            - so_cmnd: CMND number (Số CMND)
            - so_cccd: CCCD number (Số CCCD)
            - ngay_sinh: Date of birth (Ngày sinh)
            - so_dien_thoai: Phone number (Số điện thoại)
            - email: Email address
            - dia_chi: Address (Địa chỉ)
            - ngay_cap: Date of issue (Ngày cấp)
            - noi_cap: Place of issue (Nơi cấp)
            
            Return JSON in this format:
            {
              "main_person": { ... main person's info ... },
              "related_persons": [
                { ... person 1 info ... },
                { ... person 2 info ... },
                ...
              ],
              "total_people_found": number
            }
            
            If a field is not found for a person, omit it from their JSON object.
            Return ONLY valid JSON, no explanations.
            
            Document text:
            %s
            """.formatted(extractedText);
        
        try {
            // Use Claude 3 Haiku model
            String requestBody = objectMapper.writeValueAsString(Map.of(
                "anthropic_version", "bedrock-2023-05-31",
                "max_tokens", 4000,
                "temperature", 0.1,
                "messages", List.of(Map.of(
                    "role", "user",
                    "content", prompt
                ))
            ));
            
            InvokeModelRequest request = InvokeModelRequest.builder()
                    .modelId("anthropic.claude-3-haiku-20240307-v1:0")
                    .body(SdkBytes.fromUtf8String(requestBody))
                    .build();
            
            logger.debug("Sending request to Bedrock Claude model");
            InvokeModelResponse response = bedrockClient.invokeModel(request);
            
            String responseBody = response.body().asUtf8String();
            JsonNode responseJson = objectMapper.readTree(responseBody);
            String result = responseJson.get("content").get(0).get("text").asText();
            
            logger.info("Personal info extraction completed. Response length: {} characters", result.length());
            logger.debug("Bedrock response: {}", result);
            
            return result;
            
        } catch (Exception e) {
            logger.error("Error calling Bedrock", e);
            throw new RuntimeException("Bedrock API call failed", e);
        }
    }
}
