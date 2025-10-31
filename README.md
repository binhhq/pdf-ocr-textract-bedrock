# PDF OCR and Personal Information Extraction

Spring Boot application for extracting personal information from Vietnamese PDF documents using AWS Textract and Amazon Bedrock.

## Features

- **Multi-page PDF processing** with AWS Textract
- **Table and form extraction** from Vietnamese documents
- **Personal information extraction** using Amazon Bedrock Claude 3 Haiku
- **Structured JSON output** with personal details
- **Cost-optimized processing** with configurable page limits

## Architecture

- **AWS Textract**: PDF to image conversion and OCR with table detection
- **Amazon Bedrock**: AI-powered personal information extraction from Vietnamese text
- **Spring Boot**: REST API for document processing

## Setup

### 1. AWS Configuration
```bash
# Configure AWS credentials
aws configure

# Enable Bedrock model access in AWS Console:
# - Go to Bedrock → Model access
# - Enable "Anthropic Claude 3 Haiku"
# - Ensure region is AP-Southeast-1
```

### 2. Dependencies
All AWS dependencies are managed via Maven BOM:
- AWS Textract SDK
- AWS Bedrock Runtime SDK
- PDFBox for PDF processing

### 3. Run Application
```bash
mvn clean compile
mvn spring-boot:run
```

## Usage

### Extract Personal Information
```bash
curl -X POST -F "file=@vietnamese-document.pdf" \
  http://localhost:8080/api/pdf/extract-personal-info
```

### Response Format
```json
{
  "success": true,
  "data": {
    "main_person": {
      "ho_ten": "Nguyễn Văn A",
      "so_cmnd": "123456789",
      "ngay_sinh": "01/01/1990",
      "dia_chi": "123 Đường ABC, Quận 1, TP.HCM"
    },
    "related_persons": [
      {
        "ho_ten": "Trần Thị B",
        "so_dien_thoai": "0901234567"
      }
    ],
    "total_people_found": 2
  }
}
```

## Cost Estimation

For 100 files × 3 pages each (300 pages total):

| Service | Cost per Page | Total Cost |
|---------|---------------|------------|
| AWS Textract (AnalyzeDocument) | $0.065 | $19.50 |
| Amazon Bedrock (Claude 3 Haiku) | ~$0.004 | $0.39 |
| **Total** | | **$19.89** |

### Cost Optimization Options
- **Single page processing**: 65% cost reduction
- **DetectDocumentText only**: 77% cost reduction (no tables)
- **Amazon Titan model**: 98% AI cost reduction

## Configuration

### Region Settings
- **Textract**: US-East-1 (lowest cost)
- **Bedrock**: AP-Southeast-1 (Claude 3 Haiku availability)

### Processing Options
- **Multi-page**: Process all PDF pages (current default)
- **Single page**: Process first page only (cost optimization)
- **Table extraction**: TABLES + FORMS features enabled

## Project Structure

```
src/main/java/com/example/
├── controller/
│   └── PdfController.java          # REST endpoints
├── service/
│   ├── TextractService.java        # AWS Textract integration
│   └── BedrockService.java         # Amazon Bedrock AI processing
└── PdfOcrTestApplication.java      # Spring Boot main class
```

## Key Components

### TextractService
- PDF to PNG conversion using PDFBox
- Multi-page processing with individual Textract calls
- Table and form extraction with cell relationship parsing
- JSON response logging for debugging

### BedrockService
- Claude 3 Haiku model integration
- Vietnamese text processing optimization
- Structured JSON output for personal information
- Error handling and retry logic

## Supported Document Types

- Vietnamese identity documents (CMND/CCCD)
- Personal information forms
- Multi-page documents with tables
- Documents with related persons information

## Development Notes

- **Dependency conflicts resolved**: PDFBox version compatibility issues fixed
- **Model access**: Bedrock models require explicit enablement in AWS Console
- **Region optimization**: Different regions for cost vs. feature availability
- **Error handling**: Comprehensive logging and structured error responses

## Documentation

- **[API Documentation](API_DOCUMENTATION.md)**: Complete API reference and usage examples
- **[Architecture Guide](ARCHITECTURE.md)**: System design and component interactions
- **[Deployment Guide](DEPLOYMENT.md)**: Production deployment and configuration
- **[Development Guide](DEVELOPMENT.md)**: Local setup and development workflow

## Next Steps

- Add document format validation
- Implement batch processing endpoints
- Add confidence score filtering
- Support additional document languages
- Implement result caching for duplicate documents
