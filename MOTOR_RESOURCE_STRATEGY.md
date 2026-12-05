# AICreativeJ — perfiles de esfuerzo y gestión de recursos

## Configuración visible

La aplicación separa tres decisiones:

1. **Nivel de esfuerzo creativo:** Básico, Medio, Alto, Súper alto, Máximo y Ultra. Ajusta pasos de difusión y resolución interna; no promete una cadena completa de dirección, animación y audio generativo.
2. **Familia y cuantización del motor:** catálogo dentro de Crear con Stable Diffusion 1.5 Q4_0/Q8_0/F16 o SD-Turbo Q4_0/Q8_0.
3. **Perfil de ejecución:** Menos RAM, Equilibrado o Más velocidad.

La resolución de exportación (540p, 720p o 1080p) permanece en Formato de salida. No es el nivel de esfuerzo ni la resolución interna de difusión.

## Catálogo y exclusión mutua de modelos

El catálogo contiene tres motores con diferencias reales:

| Motor | Descarga aproximada | Perfil de generación |
|---|---:|---|
| Stable Diffusion 1.5 Q4_0 | 1,57 GB | Generalista; 8–30 pasos según esfuerzo |
| DreamShaper 7 LCM Q4_0 | 1,63 GB | Realista; sampler y scheduler LCM, 6 pasos |
| SD-Turbo Q4_0 | 1,85 GB | Destilado para velocidad; Euler ancestral, 4 pasos |

DreamShaper LCM incorpora una destilación LCM fusionada en el modelo; SD-Turbo es otra familia destilada. No son simplemente tres cuantizaciones del mismo checkpoint. Se ha eliminado la presentación de Q4/Q8/F16 como motores separados, porque la diferencia de precisión y tamaño no aporta una elección de estilo o arquitectura suficientemente distinta.

Solo se permite mantener un motor instalado. Los demás quedan bloqueados hasta desinstalar el actual. Las descargas se validan como GGUF y, para SD-Turbo, se comprueban tamaño exacto y SHA-256. DreamShaper LCM se descarga desde un repositorio que publica su licencia CreativeML OpenRAIL-M y atribución a DreamShaper 7 y LCM-LoRA; la app debe conservar esas atribuciones.

## Perfiles de ejecución reales


El backend nativo acepta el parámetro `n_threads`, por lo que los perfiles modifican el paralelismo de CPU:

- **Menos RAM:** limita el motor a un máximo de 2 hilos y usa resolución interna 384 × 576. Esto reduce la cantidad de trabajo concurrente y la memoria temporal asociada a una imagen de menor tamaño. No elimina de RAM los pesos del modelo y no garantiza un ahorro fijo.
- **Equilibrado:** usa aproximadamente la mitad de los procesadores lógicos disponibles y respeta la resolución interna seleccionada.
- **Más velocidad:** permite usar todos los procesadores lógicos y respeta la resolución interna seleccionada. Puede aumentar el trabajo temporal, batería y temperatura; la mejora de velocidad depende del dispositivo.

No se deben asignar mínimos de RAM inventados ni deducir RAM libre a partir del tamaño de descarga del modelo. El requisito real depende de cuantización, resolución, backend, sistema operativo y otras aplicaciones. El pico debe medirse en el dispositivo.

## Limpieza y memoria

La aplicación puede eliminar únicamente sus propios archivos:
- Caché de AICreativeJ.
- Imágenes intermedias de escenas y archivos WAV temporales que hayan quedado huérfanos.

La limpieza conserva el motor instalado y los MP4 terminados. No puede cerrar otras aplicaciones, eliminar cachés ajenas ni vaciar la RAM global de Android. La app muestra RAM física total/disponible, ofrece consejos y un enlace a Ajustes de almacenamiento del sistema.

El almacenamiento no sustituye a la RAM de los tensores y buffers activos durante inferencia. La RAM extendida tampoco equivale a RAM física.

## Generación en segundo plano

La generación se ejecuta en un servicio Android en primer plano con notificación y progreso. Cambiar a otra aplicación no debería detener la tarea mientras Android mantenga el proceso. Los límites de servicios en primer plano, presión de memoria, temperatura, cierre forzado o reinicio pueden interrumpirla. En esta versión no hay recuperación automática ni reanudación tras una interrupción.

## Aceleración

El backend actual usa CPU ARM64. No se anuncia aceleración GPU/NPU ni offload a disco. La selección de hilos no equivale a una aceleración de hardware. La compatibilidad con GPU/NPU y cualquier estimación de consumo extra requerirán una ruta implementada y benchmarks por dispositivo.

## Estado de esta rama

Implementado en código:
- Catálogo de dos familias: SD 1.5 Q4/Q8 y SD-Turbo Q4/Q8.
- Regla de un solo modelo instalado y desinstalación antes de cambiarlo.
- Validación de cabecera GGUF para evitar usar descargas incompletas; SD-Turbo además tiene tamaño y SHA-256 verificados.
- Configuración específica de SD-Turbo: cuatro pasos, CFG 1.0 y sampler Euler ancestral.
- Descargas exclusivamente por Wi-Fi no medido, sin itinerancia ni redes móviles.
- Perfiles de ejecución conectados a `n_threads`; Menos RAM usa además 384 × 576.
- Limpieza de caché y archivos temporales propios, sin borrar motores ni vídeos.
- Servicio en primer plano con notificación, estado persistido y progreso.
- Selección exclusiva de voz TTS española que no requiera conexión.

Pendiente de validar o implementar:
- Prueba física en POCO X8 Pro Max de estabilidad, tiempo, memoria, temperatura y consumo de batería.
- Cancelación y reanudación fiable de la generación.
- Recuperación tras cierre forzado, reinicio o detención por Android.
- Aceleración GPU/NPU y offload/caché real.
- Modelos de vídeo generativo con movimiento real.
- Conexión segura con ChatGPT/Claude y gestión autorizada de credenciales.

No marcar una característica como probada en dispositivo físico solo porque haya compilado correctamente.
