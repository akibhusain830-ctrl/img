# PixScan - Photo to PDF Android App

A fast, offline-first Android app that converts images to PDF documents. Built with Kotlin, Jetpack Compose, and CameraX.

## Features

- 📷 **Camera Capture** - Document scanning with live preview
- 🖼️ **Gallery Import** - Multi-select images from gallery
- ✂️ **Auto-Crop** - Automatic document edge detection
- 🎨 **Filters** - Original, Auto-enhance, Grayscale, B/W, Text+
- 📄 **PDF Export** - Multi-page PDF with compression options
- 🔒 **Offline-First** - No internet required for core features
- 💰 **Monetization** - AdMob + one-time purchase

## Tech Stack

- **Language**: Kotlin
- **UI**: Jetpack Compose + Material 3
- **Camera**: CameraX
- **Image Processing**: Custom edge detection (minimal native)
- **PDF**: Android PdfDocument
- **Billing**: Google Play Billing Library
- **Ads**: AdMob

## Project Structure

```
Image2PDF/
├── app/                    # Main application (UI + Navigation)
├── core/                   # Image processing, PDF generation
├── capture/                # CameraX integration
├── billing/                # Google Play Billing
├── ads/                    # AdMob integration
└── utils/                  # File IO, preferences, memory management
```

## Getting Started

### Prerequisites

- Android Studio Hedgehog (2023.1.1) or later
- JDK 17
- Android SDK 34

### Setup

1. Clone the repository
2. Open in Android Studio
3. Sync Gradle files
4. Configure AdMob:
   - Replace `ca-app-pub-XXXXXXXX` in `AndroidManifest.xml` with your App ID
   - Update ad unit IDs in `AdManager.kt`
5. Configure Play Billing:
   - Set up in-app products in Play Console
   - Update product ID in `BillingManager.kt`
6. Run on device or emulator

### Build

```bash
# Debug build
./gradlew assembleDebug

# Release build (requires signing config)
./gradlew assembleRelease
```

## Architecture

- **Single Activity** with Compose Navigation
- **MVVM** pattern (ViewModels per screen)
- **Repository Pattern** for data access
- **Dependency Injection** via manual constructor injection

## Key Modules

### Core
- `DocumentDetector` - Edge detection and perspective transform
- `ImageFilters` - Auto-enhance, grayscale, B/W filters
- `PdfGenerator` - Multi-page PDF creation with watermark support
- `CompressionEngine` - Quality presets and size estimation

### Capture
- `CameraManager` - CameraX lifecycle management
- `GalleryPicker` - Scoped storage image selection

### Billing
- `BillingManager` - Purchase flow and verification

### Ads
- `AdManager` - Banner and rewarded ad management

## Memory Optimization

Designed for low-end devices (1-2GB RAM):

- `RGB_565` bitmap config on low memory
- `inSampleSize` for efficient decoding
- Streaming PDF generation
- Thumbnail-based UI with on-demand loading

## License

Proprietary - All rights reserved

## Contact

support@image2pdf.app
