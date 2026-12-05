# AICreativeJ

Aplicación Android nativa en desarrollo para convertir una referencia y un guion aprobado en un vídeo MP4 con escenas ilustradas y montaje local.

## Arquitectura actual en desarrollo

- Referencia creativa: el texto de descripción se incorpora a las instrucciones visuales de cada escena. El guion se introduce y aprueba manualmente; la app no genera el guion por sí sola ni comparte automáticamente con otra IA.
- Aprobación explícita del guion antes de producir.
- Selector de dirección visual: cinematográfico, anime, documental, 3D, acuarela y pixel art.
- Generación de imágenes por escena con Stable Diffusion 1.5 mediante stable-diffusion.cpp (ARM64). Se adapta la composición del prompt a 9:16, 16:9 o 1:1.
- Modelo descargado bajo demanda; no se incluye en el APK.
- Narración española mediante Text-to-Speech del dispositivo cuando hay una voz española instalada.
- Montaje MP4 con AndroidX Media3 Transformer.
- Copia del vídeo a la galería del sistema, en Películas/AICreativeJ, y acciones para abrir o compartir.
- Administración del modelo: estado instalado/no instalado, tamaño real del archivo, descarga bajo demanda y eliminación para liberar espacio.
- División del guion en escenas de hasta 520 caracteres; se conserva el texto y se informa si supera el límite actual de 12 escenas, en lugar de omitir escenas silenciosamente.

## Modelo local

La primera integración utiliza un modelo Stable Diffusion 1.5 GGUF alojado por un tercero. La descarga es opcional, de aproximadamente 1,7 GB, y se realiza desde la aplicación. Se almacena en el directorio privado de archivos externos de la app (`Android/data/<paquete>/files/Download`). La opción «Desinstalar modelo» elimina ese archivo sin desinstalar AICreativeJ ni borrar los vídeos exportados. Al desinstalar la aplicación, Android elimina también su almacenamiento privado. Tras descargarlo, la generación de imágenes se ejecuta en el dispositivo y no necesita una API de inferencia ni una cuenta.

El motor nativo se compila para ARM64 con Android NDK y CMake. El backend actual usa CPU; no se anuncia aceleración NPU para dispositivos MediaTek. El tiempo de generación dependerá del móvil, de la memoria disponible y de los pasos de difusión. Se recomienda descargar el modelo mediante Wi-Fi.

Los pesos del modelo tienen licencia y condiciones propias, independientes de la licencia MIT del motor de inferencia. Consulta las condiciones del repositorio del modelo antes de redistribuir sus archivos.

## Interfaz y rendimiento

Los seis niveles de esfuerzo actuales modifican principalmente los pasos de difusión y la resolución de las imágenes fuente. Todavía no controlan una cadena completa de dirección creativa, animación, música, efectos y montaje. No se mostrarán mínimos de RAM como si estuvieran medidos: la aplicación consulta memoria física y libre, y los umbrales se fijarán después de pruebas reales en dispositivos. La RAM extendida no equivale a RAM física.

El motor nativo mantiene un único contexto Stable Diffusion cargado durante todas las escenas del mismo vídeo y lo libera al terminar. Así evita volver a cargar el modelo para cada escena. El callback nativo `sd_set_progress_callback` informa de los pasos de difusión; la app traduce el avance de cada escena al progreso global de la fase de imágenes. La fase de imágenes ocupa 0–80 %, narración 82–85 % y exportación MP4 85–99 %, con 100 % al terminar. El tiempo restante es una estimación que puede cambiar según la velocidad real del dispositivo.

La pantalla principal adopta una navegación móvil con Inicio, Crear, Mis vídeos y Ajustes. Los ajustes permiten elegir seis niveles de esfuerzo y modificar manualmente pasos y resolución de las imágenes fuente. Más pasos pueden aumentar el tiempo de cálculo, pero no garantizan una mejora visual. El backend actual usa CPU ARM64 y no ofrece controles de NPU/GPU.

La referencia gráfica AICreativeJ se ha generado como concepto visual, pero aún no está empaquetada como recurso gráfico dentro del APK.

## Progreso y rendimiento

La generación comunica el avance por etapas. El porcentaje de imágenes se actualiza con los pasos reales de difusión de cada escena; la exportación se consulta mediante Media3 Transformer. El tiempo restante es una estimación, no una cuenta atrás garantizada.

La exportación permite elegir 9:16 vertical, 16:9 horizontal o 1:1 cuadrado, y 540p, 720p o 1080p. Media3 Presentation adapta el encuadre y escala el material al tamaño de salida. Esto define la resolución del MP4, pero no añade detalle real a las imágenes de origen ni convierte imágenes fijas en animación generativa. El recorte 9:16 puede cortar parte de las imágenes 2:3 originales.

Más pasos o píxeles pueden consumir más RAM y tiempo; no garantizan mejores resultados. La inferencia sigue ejecutándose en CPU ARM64.

## Alcance y limitaciones

Esta versión genera imágenes fijas distintas para las escenas y las monta como secuencia visual con narración. No es todavía un modelo de generación de vídeo fotograma a fotograma: no promete movimiento generativo de personajes, sincronización labial, música automática, efectos sonoros ni continuidad perfecta entre imágenes. Las futuras mejoras deben separar dirección creativa (gancho, historia y storyboard), animación/movimiento, audio (voz, música y efectos), efectos visuales y exportación. La memoria de aciertos y errores por estilo aún no está implementada.

El selector de estilo y la referencia creativa configuran los prompts visuales. La división actual limita cada proyecto a 12 escenas para mantener acotado el coste de generación. La integración actual no depende de ChatGPT ni Claude por API y no cobra por generación; el modelo se descarga una vez. La calidad y velocidad de la imagen dependen del modelo elegido y del hardware.

## Compilación

GitHub Actions:
1. Instala Java 17, Android SDK 36, NDK 27 y CMake.
2. Descarga una revisión fijada de stable-diffusion.cpp y sus submódulos.
3. Compila el motor C++ para ARM64.
4. Ejecuta Gradle y genera el APK debug.

Consulta `THIRD_PARTY_NOTICES.md` para los avisos del motor nativo.


## Identidad visual AICreativeJ
- El icono oficial adjunto está integrado como icono adaptativo de Android (incluye variante redonda y recurso alternativo para versiones anteriores).
- La cabecera de la aplicación reutiliza la misma ilustración como marca visual.


## Estado de las funciones y límites del motor

### Funciona en esta rama
- Generación local de ilustraciones por escena mediante Stable Diffusion 1.5 GGUF en CPU ARM64.
- Montaje MP4 con imágenes fijas, movimiento de cámara tipo Ken Burns y narración TTS de Android cuando el servicio de voz está disponible.
- Exportación 540p, 720p o 1080p y formatos 9:16, 16:9 y 1:1. La resolución final amplía las imágenes generadas; no crea detalle nativo adicional.
- Biblioteca local de MP4, acceso Abrir/Compartir y lista de proyectos recientes en Inicio.
- Comprobación de espacio disponible, avisos de poca memoria/temperatura y validación del MP4 tras exportar.

### No está implementado todavía
- ChatGPT/Claude conectados: no hay cliente API ni OAuth en esta versión. Para activarlos se necesita elegir proveedor, autenticación autorizada y un sistema seguro de gestión de credenciales. No se deben incluir claves privadas dentro del APK.
- Vídeo generativo real: el motor actual produce imágenes fijas; Ken Burns solo mueve la cámara sobre ellas. Se necesita integrar y probar un modelo de vídeo compatible con Android o un proveedor externo.
- Generación persistente con servicio en primer plano, cancelación/reanudación fiable y notificaciones.
- Aceleración GPU/NPU, descarga de capas a disco y estrategia efectiva de RAM. Los selectores de preferencia se guardan, pero aún no controlan el backend.
- Aprendizaje automático de estilo y memoria de proyectos; la biblioteca guarda vídeos, no entrena ni aprende de ellos.

No se debe interpretar el texto de interfaz, el roadmap o la presencia de una preferencia como prueba de que una integración pendiente ya funciona.