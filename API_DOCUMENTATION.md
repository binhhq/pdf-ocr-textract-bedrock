# API Documentation

## Base URL
```
http://localhost:8080/api/pdf
```

## Endpoints

### 1. Extract Text Only
**POST** `/extract`

Extracts plain text from PDF using AWS Textract DetectDocumentText API.

#### Request
- **Content-Type**: `multipart/form-data`
- **Parameter**: `file` (PDF file, max 10MB)

#### Response
```json
{
  "extractedText": "Extracted text content...",
  "success": true
}
```

#### Error Response
```json
{
  "error": "Error message",
  "success": false
}
```

### 2. Extract Personal Information
**POST** `/extract-personal-info`

Extracts personal information from Vietnamese PDF documents using AWS Textract (with table detection) + Amazon Bedrock Claude 3 Haiku.

#### Request
- **Content-Type**: `multipart/form-data`
- **Parameter**: `file` (PDF file, max 10MB)

#### Response
```json
{
  "personalInfo": {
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
  },
  "fullText": "Complete extracted text...",
  "success": true
}
```

### 3. Extract Appointment/Dismissal Information
**POST** `/extract-appointment-info`

Analyzes Vietnamese documents to identify people being appointed (bổ nhiệm) or dismissed (miễn nhiệm) with their personal information.

#### Request
- **Content-Type**: `multipart/form-data`
- **Parameter**: `file` (PDF file, max 10MB)

#### Response
```json
{
  "data": {
    "appointments": [
      {
        "type": "bo_nhiem",
        "ho_ten": "Nguyễn Văn C",
        "chuc_vu": "Giám đốc",
        "so_cmnd": "987654321",
        "ngay_sinh": "15/05/1985"
      },
      {
        "type": "mien_nhiem",
        "ho_ten": "Trần Thị D",
        "chuc_vu": "Phó Giám đốc",
        "so_cccd": "123456789012"
      }
    ],
    "total_appointments": 1,
    "total_dismissals": 1
  },
  "fullText": "Complete extracted text...",
  "success": true
}
```

#### Supported Personal Information Fields
- `ho_ten`: Full name (Họ và tên)
- `so_cmnd`: CMND number (Số CMND)
- `so_cccd`: CCCD number (Số CCCD)
- `ngay_sinh`: Date of birth (Ngày sinh)
- `so_dien_thoai`: Phone number (Số điện thoại)
- `email`: Email address
- `dia_chi`: Address (Địa chỉ)
- `ngay_cap`: Date of issue (Ngày cấp)
- `noi_cap`: Place of issue (Nơi cấp)
- `type`: Appointment type ("bo_nhiem" or "mien_nhiem") - for appointment endpoint only
- `chuc_vu`: Position/title - for appointment endpoint only

## Example Usage

### Using cURL
```bash
# Extract text only
curl -X POST -F "file=@document.pdf" \
  http://localhost:8080/api/pdf/extract

# Extract personal information
curl -X POST -F "file=@vietnamese-document.pdf" \
  http://localhost:8080/api/pdf/extract-personal-info

# Extract appointment/dismissal information
curl -X POST -F "file=@appointment-document.pdf" \
  http://localhost:8080/api/pdf/extract-appointment-info
```

### Using JavaScript/Fetch
```javascript
const formData = new FormData();
formData.append('file', fileInput.files[0]);

fetch('http://localhost:8080/api/pdf/extract-personal-info', {
  method: 'POST',
  body: formData
})
.then(response => response.json())
.then(data => console.log(data));
```

## Error Handling

Common error scenarios:
- **Empty file**: HTTP 400 with error message
- **File too large**: HTTP 413 (handled by Spring Boot)
- **Invalid PDF**: HTTP 500 with processing error
- **AWS service errors**: HTTP 500 with service-specific error
- **JSON parsing errors**: HTTP 500 with parsing error

## Rate Limits & Costs

### AWS Textract Limits
- **DetectDocumentText**: 15 requests/second
- **AnalyzeDocument**: 2 requests/second
- **File size**: Max 10MB per request

### Cost per Request
- **Text extraction**: ~$0.0015 per page
- **Personal info extraction**: ~$0.065 per page (Textract) + ~$0.004 per page (Bedrock)

## Response Times

Typical processing times:
- **Single page text**: 2-3 seconds
- **Single page personal info**: 8-12 seconds
- **Multi-page documents**: +3-5 seconds per additional page