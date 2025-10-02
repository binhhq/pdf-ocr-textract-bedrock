#!/usr/bin/env python3
import sys
import json
from paddleocr import PaddleOCR

def main():
    if len(sys.argv) != 2:
        print("Usage: python paddle_ocr.py <image_path>")
        sys.exit(1)
    
    image_path = sys.argv[1]
    
    try:
        # Initialize PaddleOCR with Vietnamese support
        ocr = PaddleOCR(use_textline_orientation=True, lang='vi')
        
        # Process the image
        result = ocr.ocr(image_path)
        
        # Extract text from results
        extracted_text = []
        if result and result[0]:
            for line in result[0]:
                text = line[1][0]
                confidence = line[1][1]
                if confidence > 0.5:  # Filter low confidence results
                    extracted_text.append(text)
        
        # Print extracted text
        if extracted_text:
            print('\n'.join(extracted_text))
        else:
            print("No text detected in image")
        
    except Exception as e:
        print(f"Error: {str(e)}", file=sys.stderr)
        sys.exit(1)

if __name__ == "__main__":
    main()
