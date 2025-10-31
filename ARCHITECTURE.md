# Architecture Documentation

## System Overview

This Spring Boot application processes Vietnamese PDF documents to extract personal information using AWS cloud services and AI.

```
┌─────────────────┐    ┌──────────────────┐    ┌─────────────────┐
│   PDF Upload    │───▶│   Spring Boot    │───▶│   AWS Textract  │
│   (REST API)    │    │   Application    │    │   (OCR + Tables)│
└─────────────────┘    └──────────────────┘    └─────────────────┘
                                │                        │
                                ▼                        ▼
                       ┌──────────────────┐    ┌─────────────────┐
                       │ Amazon Bedrock   │◀───│  Extracted Text │
                       │ (Claude 3 Haiku) │    │   + Tables      │
                       └──────────────────┘    └─────────────────┘
                                │
                                ▼
                       ┌──────────────────┐
                       │ Personal Info    │
                       │ JSON Response    │
                       └──────────────────┘
```

## Component Architecture

### 1. Web Layer
- **PdfController**: REST endpoints for PDF processing
- **Multipart file handling**: Up to 10MB PDF files
- **Error handling**: Structured error responses

### 2. Service Layer

#### TextractService
- **PDF to Image conversion**: PDFBox for multi-page processing
- **OCR processing**: AWS Textract DetectDocumentText and AnalyzeDocument
- **Table extraction**: Relationship parsing for structured data
- **Response logging**: JSON files for debugging

#### BedrockService  
- **AI processing**: Claude 3 Haiku model for Vietnamese text
- **Prompt engineering**: Structured prompts for personal info extraction
- **JSON parsing**: Clean response formatting

### 3. AWS Integration

#### Textract Configuration
- **Region**: US-East-1 (cost optimization)
- **Features**: TABLES + FORMS for comprehensive extraction
- **Image format**: 300 DPI PNG conversion

#### Bedrock Configuration
- **Region**: AP-Southeast-1 (Claude 3 Haiku availability)
- **Model**: anthropic.claude-3-haiku-20240307-v1:0
- **Parameters**: Low temperature (0.1) for consistent extraction

## Data Flow

### Text Extraction Flow
1. **PDF Upload** → Multipart file validation
2. **PDF Processing** → PDFBox converts to PNG images (300 DPI)
3. **OCR Processing** → Textract DetectDocumentText per page
4. **Text Assembly** → Combine all pages with page markers
5. **Response** → Plain text with page separators

### Personal Information Extraction Flow
1. **PDF Upload** → Multipart file validation
2. **PDF Processing** → PDFBox converts to PNG images
3. **Advanced OCR** → Textract AnalyzeDocument (TABLES + FORMS)
4. **Table Processing** → Parse cell relationships and structure
5. **AI Processing** → Bedrock Claude 3 Haiku with Vietnamese prompt
6. **JSON Parsing** → Clean and validate AI response
7. **Response** → Structured personal information + full text

## File Structure

```
src/main/java/com/example/
├── PdfOcrApplication.java          # Spring Boot main class
├── controller/
│   └── PdfController.java          # REST API endpoints
└── service/
    ├── TextractService.java        # AWS Textract integration
    └── BedrockService.java         # Amazon Bedrock AI processing

src/main/resources/
└── application.properties          # Server and file upload config

scripts/                            # Alternative OCR scripts
├── paddle_ocr.py                   # PaddleOCR Vietnamese processing
└── pdfplumber_extract.py           # PDF text extraction utility
```

## Configuration Management

### Application Properties
```properties
server.port=8080
spring.servlet.multipart.max-file-size=10MB
spring.servlet.multipart.max-request-size=10MB
```

### AWS SDK Configuration
- **Credentials**: AWS CLI or environment variables
- **Regions**: Multi-region setup for cost and feature optimization
- **BOM Management**: Centralized AWS SDK version control

## Error Handling Strategy

### Validation Layer
- File size limits (10MB)
- File type validation
- Empty file detection

### Service Layer
- AWS service exceptions
- PDF processing errors
- Image conversion failures
- JSON parsing errors

### Response Layer
- Structured error responses
- HTTP status codes
- Detailed error messages
- Success/failure flags

## Performance Considerations

### Processing Time
- **Single page**: 2-3 seconds (text only)
- **Single page with AI**: 8-12 seconds
- **Multi-page**: +3-5 seconds per additional page

### Memory Usage
- **PDF loading**: Temporary memory for document
- **Image conversion**: 300 DPI PNG storage
- **Concurrent processing**: Per-page Textract calls

### Optimization Strategies
- **Single page mode**: Process first page only
- **DetectDocumentText**: Skip table processing for speed
- **Image quality**: Balance between accuracy and file size

## Security Considerations

### File Upload Security
- Size limits to prevent DoS
- File type validation
- Temporary file cleanup

### AWS Security
- IAM roles and policies
- Service-specific permissions
- Region-based access control

### Data Privacy
- No persistent file storage
- Temporary processing only
- AWS service data handling compliance

## Monitoring and Debugging

### Logging Strategy
- **Request logging**: File names and sizes
- **Processing stages**: Step-by-step progress
- **Response logging**: Character counts and timing
- **Error logging**: Full stack traces

### Debug Artifacts
- **Textract responses**: JSON files with timestamps
- **Processing metrics**: Page counts and timing
- **AI responses**: Raw and cleaned JSON

## Scalability Considerations

### Current Limitations
- **Synchronous processing**: Single request handling
- **Memory constraints**: Large PDF processing
- **AWS rate limits**: Service-specific throttling

### Future Enhancements
- **Async processing**: Queue-based handling
- **Batch processing**: Multiple file support
- **Caching**: Result storage for duplicates
- **Load balancing**: Multi-instance deployment