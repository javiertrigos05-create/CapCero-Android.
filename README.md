# CapCero Android

Aplicación Android nativa para convertir un guion aprobado en un vídeo vertical MP4 con escenas ilustradas mediante generación local de imágenes.

## Arquitectura actual en desarrollo

- Guion importado desde ChatGPT, Claude u otra fuente.
- Aprobación explícita del guion antes de producir.
- Selector de dirección visual: cinematográfico, anime, documental, 3D, acuarela y pixel art.
- Generación de imágenes por escena con Stable Diffusion 1.5 mediante stable-diffusion.cpp (ARM64).
- Modelo descargado bajo demanda; no se incluye en el APK.
- Narración española mediante Text-to-Speech del dispositivo cuando hay una voz española instalada.
- Montaje MP4 con AndroidX Media3 Transformer.
- Copia del vídeo a la galería del sistema, en Películas/CapCero, y acciones para abrir o compartir.

## Modelo local

La primera integración utiliza un modelo Stable Diffusion 1.5 GGUF alojado por un tercero. La descarga es opcional, de aproximadamente 1,7 GB, y se realiza desde la aplicación. Tras descargarlo, la generación de imágenes se ejecuta en el dispositivo y no necesita una API de inferencia ni una cuenta.

El motor nativo se compila para ARM64 con Android NDK y CMake. El backend actual usa CPU; no se anuncia aceleración NPU para dispositivos MediaTek. El tiempo de generación dependerá del móvil, de la memoria disponible y de los pasos de difusión. Se recomienda descargar el modelo mediante Wi-Fi.

Los pesos del modelo tienen licencia y condiciones propias, independientes de la licencia MIT del motor de inferencia. Consulta las condiciones del repositorio del modelo antes de redistribuir sus archivos.

## Alcance y limitaciones

Esta versión genera imágenes fijas distintas para las escenas y las monta como secuencia visual con narración. No es todavía un modelo de generación de vídeo fotograma a fotograma: no promete movimiento real de personajes, sincronización labial, música automática, subtítulos temporizados ni continuidad perfecta entre imágenes. Esas capacidades requieren motores y pruebas adicionales.

El selector de estilo configura los prompts visuales. La integración actual no depende de ChatGPT ni Claude por API y no cobra por generación; el modelo se descarga una vez. La calidad y velocidad de la imagen dependen del modelo elegido y del hardware.

## Compilación

GitHub Actions:
1. Instala Java 17, Android SDK 36, NDK 27 y CMake.
2. Descarga una revisión fijada de stable-diffusion.cpp y sus submódulos.
3. Compila el motor C++ para ARM64.
4. Ejecuta Gradle y genera el APK debug.

Consulta `THIRD_PARTY_NOTICES.md` para los avisos del motor nativo.
