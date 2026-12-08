# MangaLingo
Android manga reader and English-learning companion.

## Features
- Add direct manga image URLs and save pages locally.
- Swipe left/right between saved pages.
- Run English OCR with Tesseract.js and create tappable word boxes over the image.
- Tap an OCR word to view Indonesian translation, English definition, and part of speech.
- Translate full dialogue and use text-to-speech for words or dialogue.

## Build
The workflow is at `.github/workflows/mangalingo-build.yml`. It builds a debug APK and uploads the artifact named `MangaLingo-debug-APK`.

## Notes
This first version accepts direct image URLs, not every manga website URL. Some image hosts block cross-origin OCR access. Translation and dictionary lookup require internet access. OCR results may need correction, especially for stylized lettering. Text-to-speech depends on Android's installed speech voices.
