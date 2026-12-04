# IA-J-Creative

Aplicación Android nativa para convertir un guion aprobado en un vídeo vertical MP4 con escenas ilustradas mediante generación local de imágenes.

## Arquitectura actual en desarrollo

- Asistente de guion: la app prepara un encargo y lo comparte con ChatGPT, Claude u otra IA instalada. La IA puede entrevistar al usuario pregunta a pregunta; el guion final se pega y aprueba en la app. No hay conexión API directa ni IA conversacional integrada dentro de la app.
- Aprobación explícita del guion antes de producir.
- Selector de dirección visual: cinematográfico, anime, documental, 3D, acuarela y pixel art.
- Generación de imágenes por escena con Stable Diffusion 1.5 mediante stable-diffusion.cpp (ARM64).
- Modelo descargado bajo demanda; no se incluye en el APK.
- Narración española mediante Text-to-Speech del dispositivo cuando hay una voz española instalada.
- Montaje MP4 con AndroidX Media3 Transformer.
- Copia del vídeo a la galería del sistema, en Películas/IA-J-Creative, y acciones para abrir o compartir.
- Administración del modelo: estado instalado/no instalado, descarga bajo demanda y eliminación del archivo para liberar espacio.

## Modelo local

La primera integración utiliza un modelo Stable Diffusion 1.5 GGUF alojado por un tercero. La descarga es opcional, de aproximadamente 1,7 GB, y se realiza desde la aplicación. Se almacena en el directorio privado de archivos externos de la app (`Android/data/<paquete>/files/Download`). La opción «Desinstalar modelo» elimina ese archivo sin desinstalar IA-J-Creative ni borrar los vídeos exportados. Al desinstalar la aplicación, Android elimina también su almacenamiento privado. Tras descargarlo, la generación de imágenes se ejecuta en el dispositivo y no necesita una API de inferencia ni una cuenta.

El motor nativo se compila para ARM64 con Android NDK y CMake. El backend actual usa CPU; no se anuncia aceleración NPU para dispositivos MediaTek. El tiempo de generación dependerá del móvil, de la memoria disponible y de los pasos de difusión. Se recomienda descargar el modelo mediante Wi-Fi.

Los pesos del modelo tienen licencia y condiciones propias, independientes de la licencia MIT del motor de inferencia. Consulta las condiciones del repositorio del modelo antes de redistribuir sus archivos.

## Interfaz y rendimiento

La pantalla principal adopta una navegación móvil con Inicio, Crear, Mis vídeos y Ajustes. Los ajustes permiten elegir perfiles Rápido (12 pasos), Equilibrado (20) y Máxima calidad (28), además de un control manual de 8 a 30 pasos. Estos valores se aplican al número de pasos de difusión de cada imagen. Más pasos aumentan el tiempo de cálculo y pueden elevar el uso de memoria, pero no garantizan una mejora visual. La resolución del motor sigue fija en 512 × 768. El backend actual usa CPU ARM64 y no ofrece controles de NPU/GPU o hilos.

La referencia gráfica AICreativeJ se ha generado como concepto visual, pero aún no está empaquetada como recurso gráfico dentro del APK.

## Progreso y rendimiento

La generación comunica el avance por etapas: imágenes (hasta el 80 %, contando escenas completadas), preparación de narración y exportación MP4. El porcentaje de exportación se consulta mediante Media3 Transformer. El tiempo restante es una estimación basada en la duración observada de las escenas ya generadas o en el progreso de exportación; puede variar. El backend de difusión no expone progreso interno por paso, por lo que durante una imagen individual el porcentaje no avanza hasta que esa escena termina. En la primera escena se muestra que se está calculando la estimación.

Los perfiles enlazan pasos y resolución: Rápido (12 pasos, 384×576), Equilibrado (20 pasos, 512×768) y Máxima calidad (28 pasos, 640×960). La calidad alta puede consumir bastante más RAM y tiempo; más pasos o píxeles no garantizan mejores resultados. La inferencia sigue ejecutándose en CPU ARM64.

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
