# AICreativeJ — perfiles de esfuerzo y gestión de recursos

## Configuración visible

La aplicación separa tres decisiones que no deben confundirse:

1. **Nivel de esfuerzo creativo:** Básico, Medio, Alto, Súper alto, Máximo y Ultra.
2. **Preferencia de recursos:** Priorizar almacenamiento, Priorizar RAM o Equilibrado.
3. **Aceleración de imágenes:** preferencia independiente que solo podrá activarse de forma efectiva si el motor y el backend ofrecen una ruta de aceleración compatible.

La resolución de exportación (540p, 720p o 1080p) permanece en Formato de salida. No es el nivel de esfuerzo.

## Esfuerzo por motor

Los seis niveles son una intención de calidad, no una promesa de que todos los motores puedan ofrecerlos. Cada motor debe declarar capacidades, resoluciones, pasos/iteraciones admitidos, soporte de animación, memoria pico medida, almacenamiento requerido y backend disponible. La UI debe mostrar solo niveles compatibles con el motor instalado.

No se deben asignar mínimos de RAM inventados ni deducir RAM de la descarga del modelo. El requisito se obtiene midiendo el pico de memoria en dispositivos reales y dejando margen para Android y otras aplicaciones.

## Intercambio almacenamiento/RAM

La preferencia de almacenamiento puede seleccionar, cuando el backend lo soporte, modelos cuantizados o recursos auxiliares guardados en disco, caché persistente y carga bajo demanda. La preferencia de RAM puede seleccionar variantes que ocupen más almacenamiento pero reduzcan lecturas/reconstrucciones o permitan ejecución más fluida en memoria. Equilibrado elige la configuración validada con mejor compromiso.

**Límite técnico:** el almacenamiento no sustituye a la RAM de los tensores y buffers que deben estar activos durante inferencia. No se debe afirmar que Ultra requiere menos RAM por usar más GB de disco sin una medición que lo demuestre.

## Aceleración

La casilla de aceleración es una preferencia persistida. No debe mostrar porcentajes de ahorro ni GB adicionales hasta que exista una implementación concreta y benchmarks por motor/dispositivo. La aceleración no puede reducir escenas, pasos de calidad, revisiones ni etapas del pipeline. Si se habilita un backend GPU/NPU/NNAPI/Vulkan, se debe validar compatibilidad, consumo, temperatura y estabilidad antes de activarlo automáticamente.

## Gestión de memoria

- Medir memoria física disponible antes de cargar el motor y durante generación.
- Evitar cargar varios modelos pesados simultáneamente.
- Reutilizar un contexto del motor durante el lote de escenas.
- Liberar bitmaps, tensores, buffers y cachés temporales cuando ya no se necesiten.
- Aplicar límites de caché y limpieza determinista.
- No ejecutar generación paralela en el backend actual sin medir el pico de RAM.
- Vigilar temperatura y presión de memoria; reducir concurrencia o pausar si el dispositivo está en riesgo de cierre por falta de memoria.
- Mostrar el consumo medido y el margen disponible, diferenciando RAM física de RAM extendida.

## Estado de esta rama

Implementado en esta rama:
- Selector persistente de preferencia de recursos: almacenamiento, RAM o equilibrado.
- Casilla persistente de preferencia de aceleración.
- Mensaje explícito de que el consumo extra de aceleración está pendiente de medición; no se inventan cifras.
- Mensajes de RAM sin mínimos arbitrarios.

Todavía no implementado:
- Catálogo de varios motores descargables.
- Perfiles de esfuerzo declarados por motor y filtrado automático de capacidades.
- Backend real de aceleración GPU/NPU.
- Benchmark de pico RAM/almacenamiento/temperatura en POCO X8 Pro Max.
- Segundo plano persistente y conexión real con proveedores de IA.

No marcar estas capacidades como terminadas hasta tener implementación, compilación y prueba en dispositivo físico.
