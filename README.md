# LoFiCam — Pixel / Vintage Camera App

Нативное Android-приложение (Kotlin + CameraX) для создания лоу-фай / пиксельных фото с контролируемым JPEG-сжатием и чётким nearest-neighbour масштабированием.

## Возможности
- Живой превью с камеры через CameraX ImageAnalysis
- Выбор соотношения сторон: 1:1, 3:4, 4:5, 16:9
- Регулировка разрешения меньшей стороны: 120–720 px
- JPEG quality / артефакты: 10–100 %
- Сохранение в `Pictures/LoFiCam` с 4× nearest-neighbour апскейлом (защита от размытия в мессенджерах)

## Как открыть
1. Распакуйте архив
2. Откройте папку `LoFiCam` в Android Studio (File → Open)
3. Дождитесь синхронизации Gradle
4. Запустите на устройстве / эмуляторе с камерой (API 24+)

## Разрешения
- CAMERA
- WRITE_EXTERNAL_STORAGE (только до API 28)

## Зависимости
- CameraX 1.3.4
- AppCompat 1.7.0
- Material 1.12.0
