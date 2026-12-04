# CapCero Android

Aplicación Android nativa para convertir un guion aprobado en un vídeo vertical MP4.

## Funciones implementadas en esta versión

- Campo para escribir o pegar un guion creado con ChatGPT o Claude.
- Aprobación explícita antes de iniciar la producción.
- División del texto en escenas visuales verticales.
- Creación local de tarjetas gráficas 1080 × 1920.
- Narración en español mediante el motor de voz instalado en Android, cuando está disponible.
- Montaje y exportación MP4 en el propio dispositivo mediante AndroidX Media3 Transformer.
- Compartir el vídeo exportado desde el móvil.

## Uso

1. Introducir un título y pegar el guion.
2. Revisar el texto y pulsar **Aprobar guion**.
3. Pulsar **Generar vídeo MP4**.
4. Esperar a que termine el montaje y compartir/guardar el resultado.

Los archivos se procesan localmente dentro del almacenamiento privado de la aplicación. No se publica nada automáticamente ni se necesita una API de pago para esta generación básica.

## Alcance actual

Esta es la primera implementación funcional del motor de vídeo Android: genera escenas tipográficas con narración del sistema cuando hay una voz española instalada. Todavía no equivale al motor completo de escritorio CapCero: no incluye animaciones avanzadas, ilustraciones generadas, música/efectos, subtítulos temporizados ni el motor Explainroo completo. Esas capacidades requieren una adaptación adicional y pruebas específicas.

## Compilación

El workflow de GitHub Actions compila el APK debug con Java 17, Gradle y Android SDK 36.
