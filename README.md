# Android JPG Scanner

This project develops an Android mobile app that transforms a JPG picture of a document into an enhanced and flattened image.

## Features

- Open any JPG image from your phone
- Select the document by tapping its four corners
- Correct the perspective to flatten the page
- Optional black and white enhancement
- Save the result as a JPG to a location you choose
- No storage permission required

## Built With

- Kotlin
- Android Views
- [OpenCV for Android](https://opencv.org/)

## Requirements

- Android Studio
- Android 9 (API 28) or higher
- OpenCV 4.12.0 (downloaded by Gradle)

## How to Use

1. Tap **Open** and choose a JPG image.
2. Tap the corners in this order: top-left, top-right, bottom-right, bottom-left.
3. Check or uncheck **Black and white**.
4. Tap **Scan** to preview the result.
5. Tap **Save** to export the image.

Tap **Reset** to select the corners again.

## How It Works

| Step | OpenCV function |
|---|---|
| Calculate the transformation from the four corners | `Imgproc.getPerspectiveTransform` |
| Flatten the page | `Imgproc.warpPerspective` |
| Convert to grayscale (black and white mode) | `Imgproc.cvtColor` |
| Enhance text (black and white mode) | `Imgproc.adaptiveThreshold` |

## Limitations

- Corners must be selected manually.
- Large images are resized so the longest side is at most 2500 pixels.
- Black and white mode may weaken faint or colored ink.
