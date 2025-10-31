# Development Guide

## Development Environment Setup

### Prerequisites
- **Java 17+**: OpenJDK or Oracle JDK
- **Maven 3.6+**: Dependency management
- **IDE**: IntelliJ IDEA, Eclipse, or VS Code
- **AWS CLI**: For local AWS service testing
- **Git**: Version control

### IDE Configuration

#### IntelliJ IDEA
1. **Import Project**: Open `pom.xml` as Maven project
2. **SDK Setup**: Configure Project SDK to Java 17
3. **Maven Integration**: Enable auto-import
4. **AWS Toolkit**: Install AWS Toolkit plugin for easier AWS integration

#### VS Code
```json
// .vscode/settings.json
{
  "java.configuration.updateBuildConfiguration": "automatic",
  "java.compile.nullAnalysis.mode": "automatic",
  "java.format.settings.url": "https://raw.githubusercontent.com/google/styleguide/gh-pages/eclipse-java-google-style.xml"
}
```

### Local Development Setup

#### 1. Clone and Build
```bash
git clone <repository-url>
cd pdf-ocr-test

# Verify Java version
java -version

# Build project
mvn clean compile

# Run tests
mvn test
```

#### 2. AWS Local Configuration
```bash
# Configure AWS CLI
aws configure
# Enter your AWS Access Key ID, Secret Access Key, and region

# Test AWS connectivity
aws sts get-caller-identity
aws textract help
aws bedrock list-foundation-models --region ap-southeast-1
```

#### 3. Run Application
```bash
# Development mode with auto-reload
mvn spring-boot:run

# With specific profile
mvn spring-boot:run -Dspring-boot.run.profiles=dev

# With JVM debugging
mvn spring-boot:run -Dspring-boot.run.jvmArguments="-Xdebug -Xrunjdwp:transport=dt_socket,server=y,suspend=n,address=5005"
```

## Code Structure and Conventions

### Package Organization
```
com.example/
├── PdfOcrApplication.java          # Main Spring Boot class
├── controller/                     # REST API layer
│   └── PdfController.java
├── service/                        # Business logic layer
│   ├── TextractService.java
│   └── BedrockService.java
├── model/                          # Data models (future)
├── config/                         # Configuration classes (future)
└── exception/                      # Custom exceptions (future)
```

### Coding Standards

#### Java Conventions
- **Naming**: CamelCase for classes, camelCase for methods/variables
- **Constants**: UPPER_SNAKE_CASE for static final variables
- **Logging**: Use SLF4J with appropriate log levels
- **Error Handling**: Specific exceptions with meaningful messages

#### Spring Boot Best Practices
```java
@RestController
@RequestMapping("/api/pdf")
@Slf4j  // Lombok for logging
public class PdfController {
    
    private final TextractService textractService;
    private final BedrockService bedrockService;
    
    // Constructor injection (preferred over @Autowired)
    public PdfController(TextractService textractService, BedrockService bedrockService) {
        this.textractService = textractService;
        this.bedrockService = bedrockService;
    }
}
```

#### AWS SDK Best Practices
```java
@Service
public class TextractService {
    
    private final TextractClient textractClient;
    
    public TextractService() {
        // Configure client with specific region and retry policy
        this.textractClient = TextractClient.builder()
                .region(Region.US_EAST_1)
                .overrideConfiguration(ClientOverrideConfiguration.builder()
                    .retryPolicy(RetryPolicy.builder()
                        .numRetries(3)
                        .build())
                    .build())
                .build();
    }
    
    @PreDestroy
    public void cleanup() {
        textractClient.close();
    }
}
```

## Testing Strategy

### Unit Testing Setup
```xml
<!-- Add to pom.xml -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-test</artifactId>
    <scope>test</scope>
</dependency>
<dependency>
    <groupId>org.mockito</groupId>
    <artifactId>mockito-core</artifactId>
    <scope>test</scope>
</dependency>
```

### Test Examples

#### Controller Testing
```java
@WebMvcTest(PdfController.class)
class PdfControllerTest {
    
    @Autowired
    private MockMvc mockMvc;
    
    @MockBean
    private TextractService textractService;
    
    @MockBean
    private BedrockService bedrockService;
    
    @Test
    void extractText_ValidPdf_ReturnsSuccess() throws Exception {
        // Given
        MockMultipartFile file = new MockMultipartFile(
            "file", "test.pdf", "application/pdf", "test content".getBytes());
        when(textractService.extractText(any())).thenReturn("Extracted text");
        
        // When & Then
        mockMvc.perform(multipart("/api/pdf/extract").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.extractedText").value("Extracted text"));
    }
}
```

#### Service Testing
```java
@ExtendWith(MockitoExtension.class)
class TextractServiceTest {
    
    @Mock
    private TextractClient textractClient;
    
    @InjectMocks
    private TextractService textractService;
    
    @Test
    void extractText_ValidDocument_ReturnsText() throws IOException {
        // Given
        byte[] pdfBytes = loadTestPdf();
        DetectDocumentTextResponse mockResponse = createMockResponse();
        when(textractClient.detectDocumentText(any(DetectDocumentTextRequest.class)))
            .thenReturn(mockResponse);
        
        // When
        String result = textractService.extractText(pdfBytes);
        
        // Then
        assertThat(result).isNotEmpty();
        verify(textractClient).detectDocumentText(any());
    }
}
```

### Integration Testing
```java
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {
    "aws.textract.region=us-east-1",
    "aws.bedrock.region=ap-southeast-1"
})
class PdfOcrIntegrationTest {
    
    @Autowired
    private TestRestTemplate restTemplate;
    
    @Test
    void extractPersonalInfo_RealPdf_ReturnsStructuredData() {
        // Integration test with real AWS services (requires valid credentials)
        // Use @Disabled for CI/CD environments without AWS access
    }
}
```

## Debugging and Development Tools

### Logging Configuration
```properties
# application-dev.properties
logging.level.com.example=DEBUG
logging.level.software.amazon.awssdk=DEBUG
logging.level.org.apache.pdfbox=INFO

# Console logging pattern
logging.pattern.console=%d{HH:mm:ss.SSS} [%thread] %-5level %logger{36} - %msg%n

# File logging
logging.file.name=logs/pdf-ocr-dev.log
logging.logback.rollingpolicy.max-file-size=10MB
```

### Development Profiles
```properties
# application-dev.properties
spring.profiles.active=dev

# Enable debug endpoints
management.endpoints.web.exposure.include=health,info,metrics,env

# Relaxed file size for testing
spring.servlet.multipart.max-file-size=50MB
spring.servlet.multipart.max-request-size=50MB
```

### AWS Service Mocking
```java
// For local development without AWS costs
@Profile("mock")
@Service
public class MockTextractService implements TextractService {
    
    @Override
    public String extractText(byte[] documentBytes) {
        return "Mock extracted text for development";
    }
}
```

## Performance Optimization

### Memory Management
```java
// Efficient PDF processing
public String extractText(byte[] documentBytes) throws IOException {
    try (ByteArrayInputStream bis = new ByteArrayInputStream(documentBytes);
         PDDocument document = PDDocument.load(bis)) {
        
        // Process document
        // Auto-close resources
    }
}
```

### Async Processing (Future Enhancement)
```java
@Service
public class AsyncTextractService {
    
    @Async
    public CompletableFuture<String> extractTextAsync(byte[] documentBytes) {
        return CompletableFuture.supplyAsync(() -> {
            try {
                return extractText(documentBytes);
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        });
    }
}
```

### Caching Strategy
```java
@Service
public class CachedBedrockService {
    
    @Cacheable(value = "personalInfo", key = "#textHash")
    public String extractPersonalInfo(String extractedText) {
        // Cache results based on text hash to avoid duplicate AI calls
        return bedrockService.extractPersonalInfo(extractedText);
    }
}
```

## Error Handling and Monitoring

### Custom Exception Handling
```java
@ControllerAdvice
public class GlobalExceptionHandler {
    
    private static final Logger logger = LoggerFactory.getLogger(GlobalExceptionHandler.class);
    
    @ExceptionHandler(TextractException.class)
    public ResponseEntity<Map<String, Object>> handleTextractException(TextractException e) {
        logger.error("Textract service error", e);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(Map.of("error", "OCR service temporarily unavailable", "success", false));
    }
    
    @ExceptionHandler(BedrockException.class)
    public ResponseEntity<Map<String, Object>> handleBedrockException(BedrockException e) {
        logger.error("Bedrock service error", e);
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
            .body(Map.of("error", "AI service temporarily unavailable", "success", false));
    }
}
```

### Health Checks
```java
@Component
public class AwsHealthIndicator implements HealthIndicator {
    
    private final TextractClient textractClient;
    private final BedrockRuntimeClient bedrockClient;
    
    @Override
    public Health health() {
        try {
            // Test AWS connectivity
            textractClient.listAdapters(ListAdaptersRequest.builder().build());
            bedrockClient.listFoundationModels(ListFoundationModelsRequest.builder().build());
            
            return Health.up()
                .withDetail("textract", "Available")
                .withDetail("bedrock", "Available")
                .build();
        } catch (Exception e) {
            return Health.down()
                .withDetail("error", e.getMessage())
                .build();
        }
    }
}
```

## Development Workflow

### Git Workflow
```bash
# Feature development
git checkout -b feature/improve-table-extraction
git add .
git commit -m "feat: improve table cell relationship parsing"
git push origin feature/improve-table-extraction

# Create pull request for code review
```

### Code Review Checklist
- [ ] **Functionality**: Code works as expected
- [ ] **Performance**: No memory leaks or performance issues
- [ ] **Security**: No hardcoded credentials or sensitive data
- [ ] **Testing**: Unit tests cover new functionality
- [ ] **Documentation**: Code is well-documented
- [ ] **AWS Costs**: Consider cost implications of changes

### Release Process
```bash
# Version bump
mvn versions:set -DnewVersion=1.1.0

# Build and test
mvn clean package

# Tag release
git tag -a v1.1.0 -m "Release version 1.1.0"
git push origin v1.1.0
```

## Useful Development Commands

### Maven Commands
```bash
# Clean build
mvn clean compile

# Run with specific profile
mvn spring-boot:run -Dspring-boot.run.profiles=dev

# Package without tests
mvn clean package -DskipTests

# Generate dependency tree
mvn dependency:tree

# Check for updates
mvn versions:display-dependency-updates
```

### AWS CLI Testing
```bash
# Test Textract
aws textract detect-document-text \
  --document '{"Bytes":"'$(base64 -i test.pdf)'"}'

# Test Bedrock
aws bedrock list-foundation-models --region ap-southeast-1

# Check costs
aws ce get-cost-and-usage \
  --time-period Start=2024-01-01,End=2024-01-31 \
  --granularity MONTHLY \
  --metrics BlendedCost
```

### Docker Development
```bash
# Build development image
docker build -t pdf-ocr-dev .

# Run with volume mounting for live reload
docker run -p 8080:8080 \
  -v $(pwd)/src:/app/src \
  -e AWS_ACCESS_KEY_ID=$AWS_ACCESS_KEY_ID \
  -e AWS_SECRET_ACCESS_KEY=$AWS_SECRET_ACCESS_KEY \
  pdf-ocr-dev
```