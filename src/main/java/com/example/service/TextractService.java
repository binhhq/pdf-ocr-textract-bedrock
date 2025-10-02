package com.example.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.SdkBytes;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.textract.TextractClient;
import software.amazon.awssdk.services.textract.model.*;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class TextractService {

    private static final Logger logger = LoggerFactory.getLogger(TextractService.class);
    private final TextractClient textractClient;

    public TextractService() {
        this.textractClient = TextractClient.builder()
                .region(Region.US_EAST_1)
                .build();
    }

    public String extractText(byte[] documentBytes) throws IOException {
        logger.info("Converting PDF to images for Textract processing...");
        List<byte[]> imageBytesList = convertPdfToImages(documentBytes);
        logger.info("PDF converted to {} images", imageBytesList.size());
        
        StringBuilder result = new StringBuilder();
        
        for (int i = 0; i < imageBytesList.size(); i++) {
            int pageNumber = i + 1;
            logger.info("Processing page {} of {}", pageNumber, imageBytesList.size());
            
            DetectDocumentTextRequest request = DetectDocumentTextRequest.builder()
                    .document(Document.builder()
                            .bytes(SdkBytes.fromByteArray(imageBytesList.get(i)))
                            .build())
                    .build();

            logger.info("Sending DetectDocumentText request to Textract for page {}...", pageNumber);
            DetectDocumentTextResponse response = textractClient.detectDocumentText(request);
            logger.info("Textract response received for page {}. Blocks count: {}", pageNumber, response.blocks().size());
            
            String pageText = response.blocks().stream()
                    .filter(block -> block.blockType() == BlockType.LINE)
                    .map(Block::text)
                    .collect(Collectors.joining("\n"));
            
            result.append("=== PAGE ").append(pageNumber).append(" ===\n");
            result.append(pageText).append("\n\n");
            
            logger.info("Extracted text from page {}: {} characters", pageNumber, pageText.length());
        }
        
        logger.info("Total extracted text length: {} characters from {} pages", result.length(), imageBytesList.size());
        return result.toString();
    }

    public String extractTablesAndText(byte[] documentBytes) throws IOException {
        logger.info("Converting PDF to images for Textract table analysis...");
        List<byte[]> imageBytesList = convertPdfToImages(documentBytes);
        logger.info("PDF converted to {} images", imageBytesList.size());
        
        StringBuilder result = new StringBuilder();
        
        for (int i = 0; i < imageBytesList.size(); i++) {
            int pageNumber = i + 1;
            logger.info("Processing page {} of {}", pageNumber, imageBytesList.size());
            
            AnalyzeDocumentRequest request = AnalyzeDocumentRequest.builder()
                    .document(Document.builder()
                            .bytes(SdkBytes.fromByteArray(imageBytesList.get(i)))
                            .build())
                    .featureTypes(FeatureType.TABLES, FeatureType.FORMS)
                    .build();

            logger.info("Sending AnalyzeDocument request to Textract for page {} with features: TABLES, FORMS", pageNumber);
            AnalyzeDocumentResponse response = textractClient.analyzeDocument(request);
            logger.info("Textract response received for page {}. Total blocks: {}", pageNumber, response.blocks().size());
            
            saveResponseToFile(response, pageNumber);
            
            result.append("=== PAGE ").append(pageNumber).append(" ===\n");
            result.append(processTextractResponse(response));
            result.append("\n");
        }
        
        return result.toString();
    }

    private List<byte[]> convertPdfToImages(byte[] pdfBytes) throws IOException {
        logger.info("Starting PDF to images conversion...");
        List<byte[]> imageBytesList = new ArrayList<>();
        
        try (ByteArrayInputStream bis = new ByteArrayInputStream(pdfBytes);
             PDDocument document = PDDocument.load(bis)) {
            
            int totalPages = document.getNumberOfPages();
            logger.info("PDF loaded successfully, total pages: {}", totalPages);
            PDFRenderer renderer = new PDFRenderer(document);
            
            for (int pageIndex = 0; pageIndex < totalPages; pageIndex++) {
                BufferedImage image = renderer.renderImageWithDPI(pageIndex, 300);
                logger.info("PDF page {} rendered to image: {}x{} pixels", pageIndex + 1, image.getWidth(), image.getHeight());
                
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                ImageIO.write(image, "PNG", baos);
                byte[] imageBytes = baos.toByteArray();
                imageBytesList.add(imageBytes);
                logger.info("Page {} converted, image size: {} bytes", pageIndex + 1, imageBytes.length);
            }
            
            logger.info("All {} pages converted to images", totalPages);
            return imageBytesList;
        }
    }

    private String processTextractResponse(AnalyzeDocumentResponse response) {
        StringBuilder result = new StringBuilder();
        
        // Extract text
        List<Block> textBlocks = response.blocks().stream()
                .filter(block -> block.blockType() == BlockType.LINE)
                .collect(Collectors.toList());
        
        logger.info("Found {} text line blocks", textBlocks.size());
        for (Block block : textBlocks) {
            result.append(block.text()).append("\n");
        }
        
        // Extract tables with cells
        List<Block> tableBlocks = response.blocks().stream()
                .filter(block -> block.blockType() == BlockType.TABLE)
                .collect(Collectors.toList());
        
        logger.info("Found {} table blocks", tableBlocks.size());
        
        for (Block table : tableBlocks) {
            result.append("\n=== RELATED PERSONS TABLE ===\n");
            logger.info("Table block ID: {}, confidence: {}", table.id(), table.confidence());
            
            // Get all cells for this table
            List<Block> tableCells = response.blocks().stream()
                    .filter(block -> block.blockType() == BlockType.CELL)
                    .filter(cell -> table.relationships() != null && 
                            table.relationships().stream()
                                    .anyMatch(rel -> rel.type() == RelationshipType.CHILD && 
                                            rel.ids().contains(cell.id())))
                    .sorted((a, b) -> {
                        int rowCompare = Integer.compare(a.rowIndex(), b.rowIndex());
                        return rowCompare != 0 ? rowCompare : Integer.compare(a.columnIndex(), b.columnIndex());
                    })
                    .collect(Collectors.toList());
            
            logger.info("Found {} cells for table {}", tableCells.size(), table.id());
            
            // Build table structure
            Map<Integer, Map<Integer, String>> tableData = new HashMap<>();
            for (Block cell : tableCells) {
                String cellText = "";
                
                // If cell has direct text, use it
                if (cell.text() != null && !cell.text().trim().isEmpty()) {
                    cellText = cell.text().trim();
                } else if (cell.relationships() != null) {
                    // Otherwise, get text from child WORD blocks
                    StringBuilder cellTextBuilder = new StringBuilder();
                    for (Relationship rel : cell.relationships()) {
                        if (rel.type() == RelationshipType.CHILD) {
                            for (String childId : rel.ids()) {
                                Block childBlock = response.blocks().stream()
                                        .filter(b -> b.id().equals(childId))
                                        .findFirst()
                                        .orElse(null);
                                if (childBlock != null && childBlock.text() != null) {
                                    cellTextBuilder.append(childBlock.text()).append(" ");
                                }
                            }
                        }
                    }
                    cellText = cellTextBuilder.toString().trim();
                }
                
                tableData.computeIfAbsent(cell.rowIndex(), k -> new HashMap<>())
                         .put(cell.columnIndex(), cellText);
                logger.info("Cell [{}:{}]: '{}'", cell.rowIndex(), cell.columnIndex(), cellText);
            }
            
            // Output table in readable format
            result.append("\n=== RELATED PERSONS TABLE ===\n");
            for (int row : tableData.keySet().stream().sorted().collect(Collectors.toList())) {
                Map<Integer, String> rowData = tableData.get(row);
                result.append("Row ").append(row).append(": ");
                for (int col : rowData.keySet().stream().sorted().collect(Collectors.toList())) {
                    result.append("Col").append(col).append(": ").append(rowData.get(col)).append(" | ");
                }
                result.append("\n");
            }
            result.append("=== END RELATED PERSONS TABLE ===\n");
        }
        
        return result.toString();
    }



    private void saveResponseToFile(AnalyzeDocumentResponse response, int pageNumber) {
        try {
            String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            String filename = "textract_response_page" + pageNumber + "_" + timestamp + ".json";
            File file = new File(filename);
            
            // Convert to simple map structure for JSON serialization
            Map<String, Object> responseMap = new HashMap<>();
            responseMap.put("documentMetadata", response.documentMetadata() != null ? 
                Map.of("pages", response.documentMetadata().pages()) : null);
            
            List<Map<String, Object>> blocksList = new ArrayList<>();
            for (Block block : response.blocks()) {
                Map<String, Object> blockMap = new HashMap<>();
                blockMap.put("id", block.id());
                blockMap.put("blockType", block.blockType().toString());
                blockMap.put("confidence", block.confidence());
                blockMap.put("text", block.text());
                blockMap.put("rowIndex", block.rowIndex());
                blockMap.put("columnIndex", block.columnIndex());
                blockMap.put("rowSpan", block.rowSpan());
                blockMap.put("columnSpan", block.columnSpan());
                
                if (block.geometry() != null && block.geometry().boundingBox() != null) {
                    Map<String, Object> geometry = new HashMap<>();
                    geometry.put("left", block.geometry().boundingBox().left());
                    geometry.put("top", block.geometry().boundingBox().top());
                    geometry.put("width", block.geometry().boundingBox().width());
                    geometry.put("height", block.geometry().boundingBox().height());
                    blockMap.put("geometry", geometry);
                }
                
                if (block.relationships() != null && !block.relationships().isEmpty()) {
                    List<Map<String, Object>> relationships = new ArrayList<>();
                    for (Relationship rel : block.relationships()) {
                        Map<String, Object> relMap = new HashMap<>();
                        relMap.put("type", rel.type().toString());
                        relMap.put("ids", rel.ids());
                        relationships.add(relMap);
                    }
                    blockMap.put("relationships", relationships);
                }
                
                blocksList.add(blockMap);
            }
            responseMap.put("blocks", blocksList);
            
            ObjectMapper objectMapper = new ObjectMapper();
            objectMapper.writerWithDefaultPrettyPrinter().writeValue(file, responseMap);
            logger.info("Textract response saved to file: {}", file.getAbsolutePath());
        } catch (IOException e) {
            logger.error("Failed to save Textract response to file", e);
        }
    }

}
