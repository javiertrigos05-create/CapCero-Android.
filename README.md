# AICreativeJ

Aplicación Android nativa en desarrollo para convertir una referencia y un guion aprobado en un vídeo MP4 con escenas ilustradas y montaje local.

## Arquitectura actual en desarrollo

- Referencia creativa: el texto de descripción se incorpora a las instrucciones visuales de cada escena. El guion se introduce y aprueba manualmente; la app no genera el guion por sí sola ni comparte automáticamente con otra IA.
- Aprobación explícita del guion antes de producir.
- Selector de dirección visual: cinematográfico, anime, documental, 3D, acuarela y pixel art.
- Generación de imágenes por escena con Stable Diffusion 1.5 mediante stable-diffusion.cpp (ARM64). Se adapta la composición del prompt a 9:16, 16:9 o 1:1.
- Modelo descargado bajo demanda; no se incluye en el APK.
- Narración española mediante Text-to-Speech del dispositivo únicamente cuando hay una voz española instalada que no requiera conexión; si no existe, el vídeo se exporta sin narración para evitar una voz online.
- Montaje MP4 con AndroidX Media3 Transformer.
- Copia del vídeo a la galería del sistema, en Películas/AICreativeJ, y acciones para abrir o compartir.
- Catálogo de tres enfoques: Stable Diffusion 1.5 Q4_0 (compacto), Stable Diffusion 1.5 Q8_0 (más precisión de pesos), DreamShaper 7 LCM Q4_0 (estilo realista/LCM) y SD-Turbo Q4_0 (destilado para velocidad). Q4/Q8 son niveles de precisión, no arquitecturas distintas. Solo puede permanecer un archivo de motor instalado a la vez.
- Descargas con DownloadManager restringidas a Wi-Fi no medido, sin itinerancia ni redes móviles. La generación local no necesita conexión después de instalar el modelo.
- Perfil de ejecución en la pantalla Crear: menos hilos, equilibrado o todos los hilos. El ajuste modifica el número de hilos de CPU del backend; el modo de menos hilos no reduce la memoria base que requiere el modelo ni garantiza un ahorro concreto de RAM.
- División del guion en escenas de hasta 520 caracteres; se conserva el texto y se informa si supera el límite actual de 12 escenas, en lugar de omitir escenas silenciosamente.

## Modelo local

El catálogo separa cuatro descargas útiles: Stable Diffusion 1.5 Q4_0 (~1,57 GB) como opción compacta, Stable Diffusion 1.5 Q8_0 (~1,76 GB) como opción de mayor precisión de pesos, DreamShaper 7 LCM Q4_0 (~1,63 GB) como variante estilística con sampler/scheduler LCM y SD-Turbo Q4_0 (~1,85 GB) como opción destilada de velocidad. Q4/Q8 no son arquitecturas distintas; la diferencia visual de Q8 debe medirse y no se garantiza. SD-Turbo usa 4 pasos, CFG 1.0 y Euler ancestral; DreamShaper LCM usa 6 pasos, CFG 1.5 y LCM sampler/scheduler. Solo se permite instalar un archivo de motor a la vez. Solo se permite instalar un archivo de motor a la vez. El archivo se guarda en el directorio privado de archivos externos de la app (`Android/data/<paquete>/files/Download`); desinstalarlo libera espacio sin borrar vídeos. Al desinstalar AICreativeJ, Android elimina también su almacenamiento privado. La inferencia local no necesita una API ni cuenta.

El motor nativo se compila para ARM64 con Android NDK y CMake. El backend actual usa CPU; no se anuncia aceleración NPU para dispositivos MediaTek. El tiempo de generación dependerá del móvil, de la memoria disponible y de los pasos de difusión. El catálogo solo inicia descargas cuando Android informa de una conexión Wi-Fi no medida y configura DownloadManager para aceptar exclusivamente Wi-Fi, sin itinerancia ni redes móviles. Un punto de acceso Wi-Fi podría depender de datos móviles del dispositivo que lo proporciona; Android debe marcar esa red como medida para que la app la rechace.

Los pesos de SD 1.5 y SD-Turbo tienen licencias propias, independientes de la licencia del motor de inferencia. SD-Turbo procede de una conversión comunitaria que publica hashes SHA-256 y declara la Stability AI Community License; la aplicación verifica esos hashes al terminar la descarga. Consulta y conserva los avisos/licencias correspondientes antes de redistribuir modelos.

## Interfaz y rendimiento

Los seis niveles de esfuerzo modifican principalmente pasos de difusión y resolución interna. El perfil del motor modifica realmente `n_threads` en el backend: menos hilos, aproximadamente la mitad o todos los procesadores lógicos disponibles. Menos hilos reducen paralelismo, pero no descargan el peso del modelo de RAM ni garantizan un descenso medible de memoria. El modo de todos los hilos puede aumentar el trabajo temporal, batería y temperatura. La RAM extendida no equivale a RAM física.

El motor nativo mantiene un único contexto Stable Diffusion cargado durante todas las escenas del mismo vídeo y lo libera al terminar. Así evita volver a cargar el modelo para cada escena. El callback nativo `sd_set_progress_callback` informa de los pasos de difusión; la app traduce el avance de cada escena al progreso global de la fase de imágenes. La fase de imágenes ocupa 0–80 %, narración 82–85 % y exportación MP4 85–99 %, con 100 % al terminar. El tiempo restante es una estimación que puede cambiar según la velocidad real del dispositivo.

La pantalla principal adopta una navegación móvil con Inicio, Crear, Mis vídeos y Ajustes. La selección de motor y los perfiles de recursos están en Crear; los ajustes conservan los niveles de esfuerzo y resolución manual. Más pasos pueden aumentar el tiempo de cálculo, pero no garantizan una mejora visual. El backend actual usa CPU ARM64 y no ofrece controles de NPU/GPU.

El icono de AICreativeJ está empaquetado como recurso adaptativo y se reutiliza en la cabecera de la aplicación.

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
- Generación local de ilustraciones por escena mediante Stable Diffusion 1.5 Q4/Q8, DreamShaper 7 LCM GGUF o SD-Turbo GGUF en CPU ARM64. SD-Turbo usa cuatro pasos y CFG 1.0; DreamShaper LCM usa seis pasos y CFG 1.5 con sampler/scheduler LCM.
- Montaje MP4 con imágenes fijas, movimiento de cámara tipo Ken Burns y narración TTS offline si hay una voz española sin conexión instalada.
- Exportación 540p, 720p o 1080p y formatos 9:16, 16:9 y 1:1. La resolución final amplía las imágenes generadas; no crea detalle nativo adicional.
- Biblioteca local de MP4, acceso Abrir/Compartir y lista de proyectos recientes en Inicio.
- Comprobación de espacio disponible, avisos de poca memoria/temperatura y validación del MP4 tras exportar.

### No está implementado todavía
- ChatGPT/Claude conectados: no hay cliente API ni OAuth en esta versión. Para activarlos se necesita elegir proveedor, autenticación autorizada y un sistema seguro de gestión de credenciales. No se deben incluir claves privadas dentro del APK.
- Vídeo generativo real: el motor actual produce imágenes fijas; Ken Burns solo mueve la cámara sobre ellas. Se necesita integrar y probar un modelo de vídeo compatible con Android o un proveedor externo.
- Cancelación cooperativa parcial: el servicio propaga una señal y el generador la comprueba antes de empezar, entre escenas y antes de iniciar narración/exportación. No interrumpe una inferencia JNI que ya esté ejecutándose ni cancela todavía de forma completa una síntesis TTS o una exportación Media3 en curso. Tampoco hay reanudación fiable ni recuperación tras cierre forzado, reinicio o terminación del servicio por Android. El servicio en primer plano mantiene la generación al cambiar a otra app mientras Android lo permita; no garantiza ejecución si el sistema termina el proceso.
- Aceleración GPU/NPU y descarga de capas a disco. El perfil de hilos controla la concurrencia de CPU, pero todavía no implementa offload ni un límite fijo de RAM.
- Aprendizaje automático de estilo y memoria de proyectos; la biblioteca guarda vídeos, no entrena ni aprende de ellos.

No se debe interpretar el texto de interfaz, el roadmap o la presencia de una preferencia como prueba de que una integración pendiente ya funciona.
### Gestión de almacenamiento y ejecución en segundo plano
- La limpieza elimina solamente la caché propia de AICreativeJ y archivos intermedios huérfanos con nombres de escenas/narración. Conserva los motores instalados y los MP4 terminados. No puede cerrar otras apps ni vaciar la RAM global de Android.
- SDXL no se ofrece aún como descarga: los paquetes GGUF públicos examinados separan UNet, CLIP y VAE, y no basta descargar el archivo UNet de 1,49 GB. Integrarlo requiere empaquetar y validar todos los componentes y medir si cabe en la RAM física del móvil.
- En Ajustes se muestran la RAM física total y la disponible, consejos para reducir carga y un acceso a los ajustes de almacenamiento del sistema.
- La generación se ejecuta mediante un servicio en primer plano con notificación de progreso. Cambiar a otra aplicación no debería detener la tarea mientras Android mantenga el servicio activo. Un cierre forzado, reinicio, presión de memoria o límites del sistema pueden interrumpirla; no hay reanudación automática.
- Las descargas de motores se restringen a Wi-Fi no medido. La app no descarga por conexión móvil ni itinerancia; los puntos de acceso que Android identifique como Wi-Fi no medido pueden ser una excepción según cómo el sistema clasifique esa red.
