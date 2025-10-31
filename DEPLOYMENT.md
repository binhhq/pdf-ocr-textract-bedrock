# Deployment Guide

## Prerequisites

### System Requirements
- **Java**: JDK 17 or higher
- **Maven**: 3.6+ for dependency management
- **AWS CLI**: For credential configuration
- **Memory**: Minimum 2GB RAM for PDF processing

### AWS Account Setup
1. **AWS Account**: Active account with billing enabled
2. **IAM User**: Programmatic access with required permissions
3. **Service Access**: Textract and Bedrock model access enabled

## AWS Configuration

### 1. IAM Permissions
Create IAM policy with required permissions:

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": [
        "textract:DetectDocumentText",
        "textract:AnalyzeDocument"
      ],
      "Resource": "*"
    },
    {
      "Effect": "Allow",
      "Action": [
        "bedrock:InvokeModel",
        "bedrock:ListFoundationModels"
      ],
      "Resource": "*"
    }
  ]
}
```

### 2. AWS CLI Configuration
```bash
# Configure AWS credentials
aws configure

# Verify configuration
aws sts get-caller-identity
```

### 3. Bedrock Model Access
1. Go to AWS Console → Amazon Bedrock → Model access
2. Enable "Anthropic Claude 3 Haiku" model
3. Ensure region is set to AP-Southeast-1

## Local Development

### 1. Clone and Build
```bash
git clone <repository-url>
cd pdf-ocr-test

# Build project
mvn clean compile

# Run tests (if available)
mvn test
```

### 2. Run Application
```bash
# Start Spring Boot application
mvn spring-boot:run

# Alternative: Run compiled JAR
mvn clean package
java -jar target/pdf-ocr-test-1.0.0.jar
```

### 3. Verify Deployment
```bash
# Health check
curl http://localhost:8080/actuator/health

# Test endpoint
curl -X POST -F "file=@test-document.pdf" \
  http://localhost:8080/api/pdf/extract
```

## Production Deployment

### Docker Deployment

#### 1. Create Dockerfile
```dockerfile
FROM openjdk:17-jdk-slim

WORKDIR /app

# Copy Maven files
COPY pom.xml .
COPY src ./src

# Install Maven and build
RUN apt-get update && apt-get install -y maven
RUN mvn clean package -DskipTests

# Run application
EXPOSE 8080
CMD ["java", "-jar", "target/pdf-ocr-test-1.0.0.jar"]
```

#### 2. Build and Run
```bash
# Build Docker image
docker build -t pdf-ocr-app .

# Run container with AWS credentials
docker run -p 8080:8080 \
  -e AWS_ACCESS_KEY_ID=your_access_key \
  -e AWS_SECRET_ACCESS_KEY=your_secret_key \
  -e AWS_DEFAULT_REGION=us-east-1 \
  pdf-ocr-app
```

### AWS ECS Deployment

#### 1. Task Definition
```json
{
  "family": "pdf-ocr-task",
  "networkMode": "awsvpc",
  "requiresCompatibilities": ["FARGATE"],
  "cpu": "1024",
  "memory": "2048",
  "executionRoleArn": "arn:aws:iam::account:role/ecsTaskExecutionRole",
  "taskRoleArn": "arn:aws:iam::account:role/pdf-ocr-task-role",
  "containerDefinitions": [
    {
      "name": "pdf-ocr-container",
      "image": "your-account.dkr.ecr.region.amazonaws.com/pdf-ocr:latest",
      "portMappings": [
        {
          "containerPort": 8080,
          "protocol": "tcp"
        }
      ],
      "logConfiguration": {
        "logDriver": "awslogs",
        "options": {
          "awslogs-group": "/ecs/pdf-ocr",
          "awslogs-region": "us-east-1",
          "awslogs-stream-prefix": "ecs"
        }
      }
    }
  ]
}
```

#### 2. Service Configuration
```bash
# Create ECS cluster
aws ecs create-cluster --cluster-name pdf-ocr-cluster

# Register task definition
aws ecs register-task-definition --cli-input-json file://task-definition.json

# Create service
aws ecs create-service \
  --cluster pdf-ocr-cluster \
  --service-name pdf-ocr-service \
  --task-definition pdf-ocr-task:1 \
  --desired-count 2 \
  --launch-type FARGATE \
  --network-configuration "awsvpcConfiguration={subnets=[subnet-12345],securityGroups=[sg-12345],assignPublicIp=ENABLED}"
```

### EC2 Deployment

#### 1. Instance Setup
```bash
# Update system
sudo yum update -y

# Install Java 17
sudo yum install -y java-17-amazon-corretto

# Install Maven
sudo yum install -y maven

# Configure AWS CLI
aws configure
```

#### 2. Application Deployment
```bash
# Clone repository
git clone <repository-url>
cd pdf-ocr-test

# Build application
mvn clean package

# Create systemd service
sudo tee /etc/systemd/system/pdf-ocr.service > /dev/null <<EOF
[Unit]
Description=PDF OCR Service
After=network.target

[Service]
Type=simple
User=ec2-user
WorkingDirectory=/home/ec2-user/pdf-ocr-test
ExecStart=/usr/bin/java -jar target/pdf-ocr-test-1.0.0.jar
Restart=always
RestartSec=10

[Install]
WantedBy=multi-user.target
EOF

# Start service
sudo systemctl daemon-reload
sudo systemctl enable pdf-ocr
sudo systemctl start pdf-ocr
```

## Environment Configuration

### Production Properties
```properties
# Server configuration
server.port=8080
server.servlet.context-path=/

# File upload limits
spring.servlet.multipart.max-file-size=10MB
spring.servlet.multipart.max-request-size=10MB

# Logging
logging.level.com.example=INFO
logging.level.software.amazon.awssdk=WARN

# AWS regions (optional override)
aws.textract.region=us-east-1
aws.bedrock.region=ap-southeast-1
```

### Environment Variables
```bash
# AWS Configuration
export AWS_ACCESS_KEY_ID=your_access_key
export AWS_SECRET_ACCESS_KEY=your_secret_key
export AWS_DEFAULT_REGION=us-east-1

# Application Configuration
export SERVER_PORT=8080
export SPRING_PROFILES_ACTIVE=production
```

## Load Balancer Configuration

### Application Load Balancer (ALB)
```bash
# Create target group
aws elbv2 create-target-group \
  --name pdf-ocr-targets \
  --protocol HTTP \
  --port 8080 \
  --vpc-id vpc-12345 \
  --health-check-path /actuator/health

# Create load balancer
aws elbv2 create-load-balancer \
  --name pdf-ocr-alb \
  --subnets subnet-12345 subnet-67890 \
  --security-groups sg-12345
```

### Health Check Configuration
- **Path**: `/actuator/health`
- **Port**: 8080
- **Protocol**: HTTP
- **Interval**: 30 seconds
- **Timeout**: 5 seconds
- **Healthy threshold**: 2
- **Unhealthy threshold**: 3

## Monitoring and Logging

### CloudWatch Configuration
```bash
# Create log group
aws logs create-log-group --log-group-name /aws/ecs/pdf-ocr

# Create custom metrics
aws cloudwatch put-metric-data \
  --namespace "PDF-OCR/Processing" \
  --metric-data MetricName=ProcessingTime,Value=5.2,Unit=Seconds
```

### Application Metrics
- **Request count**: Total API requests
- **Processing time**: Average response time
- **Error rate**: Failed requests percentage
- **AWS costs**: Textract and Bedrock usage

## Security Configuration

### Security Groups
```bash
# Create security group
aws ec2 create-security-group \
  --group-name pdf-ocr-sg \
  --description "PDF OCR Application Security Group"

# Allow HTTP traffic
aws ec2 authorize-security-group-ingress \
  --group-id sg-12345 \
  --protocol tcp \
  --port 8080 \
  --cidr 0.0.0.0/0
```

### SSL/TLS Configuration
```properties
# HTTPS configuration (application.properties)
server.ssl.enabled=true
server.ssl.key-store=classpath:keystore.p12
server.ssl.key-store-password=password
server.ssl.key-store-type=PKCS12
```

## Troubleshooting

### Common Issues

#### 1. AWS Credentials
```bash
# Verify credentials
aws sts get-caller-identity

# Check permissions
aws textract detect-document-text --help
aws bedrock list-foundation-models --region ap-southeast-1
```

#### 2. Memory Issues
```bash
# Increase JVM memory
java -Xmx4g -jar target/pdf-ocr-test-1.0.0.jar

# Monitor memory usage
jstat -gc <pid>
```

#### 3. Network Issues
```bash
# Test connectivity
curl -v http://localhost:8080/actuator/health

# Check logs
tail -f logs/application.log
```

### Performance Tuning

#### JVM Options
```bash
java -Xmx4g -Xms2g \
  -XX:+UseG1GC \
  -XX:MaxGCPauseMillis=200 \
  -jar target/pdf-ocr-test-1.0.0.jar
```

#### Connection Pooling
```properties
# AWS SDK configuration
aws.sdk.max-connections=50
aws.sdk.connection-timeout=10000
aws.sdk.socket-timeout=30000
```

## Backup and Recovery

### Configuration Backup
- **Application properties**: Version controlled
- **AWS IAM policies**: CloudFormation templates
- **Environment variables**: Secure parameter store

### Disaster Recovery
- **Multi-AZ deployment**: Cross-availability zone setup
- **Auto Scaling**: Automatic capacity adjustment
- **Health checks**: Automatic instance replacement