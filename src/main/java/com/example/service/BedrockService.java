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
    private final TokenUsageService tokenUsageService;
    private final ObjectMapper objectMapper = new ObjectMapper();
    
    public BedrockService(TokenUsageService tokenUsageService) {
        this.tokenUsageService = tokenUsageService;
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
            
            // Extract token usage
            JsonNode usage = responseJson.get("usage");
            if (usage != null) {
                int inputTokens = usage.get("input_tokens").asInt();
                int outputTokens = usage.get("output_tokens").asInt();
                TokenUsageService.TokenUsage tokenUsage = tokenUsageService.calculateTokenUsage(
                    "anthropic.claude-3-haiku-20240307-v1:0", inputTokens, outputTokens);
                tokenUsageService.trackSessionUsage("personal-info", tokenUsage);
            }
            
            logger.info("Personal info extraction completed. Response length: {} characters", result.length());
            logger.debug("Bedrock response: {}", result);
            
            return result;
            
        } catch (Exception e) {
            logger.error("Error calling Bedrock", e);
            throw new RuntimeException("Bedrock API call failed", e);
        }
    }
    
    public String extractAppointmentInfo(String extractedText) {
        logger.info("Starting appointment/dismissal extraction with Bedrock. Input length: {} characters", extractedText.length());
        
        String prompt = """
            Analyze this Vietnamese document to identify people who are being APPOINTED (bổ nhiệm) or DISMISSED/RESIGNED (miễn nhiệm/từ nhiệm).
            
            Look for these specific patterns:
            
            APPOINTMENT indicators (type: "bo_nhiem"):
            - "bổ nhiệm", "được bổ nhiệm", "được cử", "được chỉ định", "được giao nhiệm vụ"
            - "được bầu làm", "được bầu là", "được tin tưởng bổ nhiệm"
            
            DISMISSAL/RESIGNATION indicators (type: "mien_nhiem"):
            - "miễn nhiệm", "được miễn nhiệm", "thôi chức", "từ chức", "kết thúc nhiệm kỳ"
            - "từ nhiệm", "xin từ nhiệm", "đơn xin từ nhiệm", "thôi chức vụ"
            - "có nguyện vọng được thôi chức", "xin thôi chức"
            - Any document titled "ĐON XIN TỪ NHIỆM" indicates resignation
            
            IMPORTANT: Pay special attention to:
            1. Documents with title "ĐON XIN TỪ NHIỆM" - these are resignation letters
            2. People who say "Tôi có nguyện vọng được thôi chức" - this is resignation
            3. People requesting "miễn nhiệm và bầu nhân sự thay thế" - this is dismissal/resignation
            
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
            - type: "bo_nhiem" or "mien_nhiem" (REQUIRED field)
            - chuc_vu: Position/title being appointed to or dismissed from
            
            Return JSON in this format:
            {
              "appointments": [
                { "type": "bo_nhiem", "ho_ten": "...", "chuc_vu": "...", ... },
                { "type": "mien_nhiem", "ho_ten": "...", "chuc_vu": "...", ... }
              ],
              "total_appointments": number,
              "total_dismissals": number
            }
            
            If a field is not found for a person, omit it from their JSON object.
            Return ONLY valid JSON, no explanations.
            
            Document text:
            %s
            """.formatted(extractedText);
        
        try {
            String requestBody = objectMapper.writeValueAsString(Map.of(
                "anthropic_version", "bedrock-2023-05-31",
                "max_tokens", 8000,
                "temperature", 0.1,
                "messages", List.of(Map.of(
                    "role", "user",
                    "content", prompt
                ))
            ));
            
            InvokeModelRequest request = InvokeModelRequest.builder()
                    .modelId("anthropic.claude-3-5-sonnet-20240620-v1:0")
                    .body(SdkBytes.fromUtf8String(requestBody))
                    .build();
            
            logger.debug("Sending request to Bedrock Claude 3.5 Sonnet model for appointment analysis");
            InvokeModelResponse response = bedrockClient.invokeModel(request);
            
            String responseBody = response.body().asUtf8String();
            JsonNode responseJson = objectMapper.readTree(responseBody);
            String result = responseJson.get("content").get(0).get("text").asText();
            
            // Extract token usage
            JsonNode usage = responseJson.get("usage");
            if (usage != null) {
                int inputTokens = usage.get("input_tokens").asInt();
                int outputTokens = usage.get("output_tokens").asInt();
                TokenUsageService.TokenUsage tokenUsage = tokenUsageService.calculateTokenUsage(
                    "anthropic.claude-3-5-sonnet-20240620-v1:0", inputTokens, outputTokens);
                tokenUsageService.trackSessionUsage("appointment-info", tokenUsage);
            }
            
            logger.info("Appointment/dismissal extraction completed. Response length: {} characters", result.length());
            logger.debug("Bedrock response: {}", result);
            
            return result;
            
        } catch (Exception e) {
            logger.error("Error calling Bedrock for appointment analysis", e);
            throw new RuntimeException("Bedrock API call failed", e);
        }
    }
}
