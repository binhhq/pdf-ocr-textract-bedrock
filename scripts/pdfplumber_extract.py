#!/usr/bin/env python3
import sys
import json
import pdfplumber
from paddleocr import PaddleOCR

def main():
    if len(sys.argv) != 2:
        print("Usage: python pdfplumber_extract.py <pdf_path>")
        sys.exit(1)
    
    pdf_path = sys.argv[1]
    
    try:
        result = {"pages": [], "tables": [], "text": ""}
        
        # Try text extraction first (for text-based PDFs)
        with pdfplumber.open(pdf_path) as pdf:
            all_text = []
            
            for page_num, page in enumerate(pdf.pages):
                page_text = page.extract_text()
                
                if page_text and page_text.strip():
                    # Text-based PDF
                    all_text.append(f"=== PAGE {page_num + 1} ===\n{page_text}")
                    
                    # Extract tables from this page
                    tables = page.extract_tables()
                    if tables:
                        for table_num, table in enumerate(tables):
                            table_text = f"Page {page_num + 1} - Table {table_num + 1}:\n"
                            for row in table:
                                if row:
                                    clean_row = [cell.strip() if cell else "" for cell in row]
                                    table_text += " | ".join(clean_row) + "\n"
                            result["tables"].append(table_text)
                else:
                    # Scanned PDF - use OCR
                    print(f"Page {page_num + 1} appears to be scanned, using OCR...", file=sys.stderr)
                    # Convert page to image and use PaddleOCR
                    # This would require additional image conversion
                    all_text.append(f"=== PAGE {page_num + 1} (SCANNED) ===\nRequires OCR processing")
        
        result["text"] = "\n\n".join(all_text)
        
        # Combine all extracted content
        final_output = result["text"]
        if result["tables"]:
            final_output += "\n\n=== EXTRACTED TABLES ===\n" + "\n".join(result["tables"])
        
        print(final_output)
        
    except Exception as e:
        print(f"Error: {str(e)}", file=sys.stderr)
        sys.exit(1)

if __name__ == "__main__":
    main()
