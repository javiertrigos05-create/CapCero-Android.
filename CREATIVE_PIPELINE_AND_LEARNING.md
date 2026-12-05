# AICreativeJ — especificación de producción y aprendizaje

Este documento define el objetivo del motor completo. No implica que todas las capacidades estén ya implementadas.

## 1. Objetivo de calidad

El nivel de esfuerzo debe afectar al resultado audiovisual completo, no limitarse a sumar pasos de Stable Diffusion. El flujo futuro debe separar:

1. Dirección creativa: analizar la referencia, detectar intención, público y plataforma.
2. Gancho: diseñar una apertura que despierte curiosidad en los primeros segundos.
3. Guion: estructura, ritmo, progresión, clímax y cierre.
4. Storyboard: convertir el guion en planos con encuadre, duración, movimiento y continuidad.
5. Imagen y animación: crear imágenes coherentes y movimiento entre fotogramas o clips.
6. Audio: voz, ambiente, música y efectos sonoros, con mezcla y sincronización.
7. Montaje: cortes, transiciones, efectos, subtítulos opcionales y exportación.
8. Revisión: detectar fallos técnicos y narrativos antes de entregar.

## 2. Niveles de esfuerzo previstos

Los nombres y la progresión son el objetivo de producto. Los recursos concretos se calibrarán con pruebas; no se asignarán mínimos de RAM inventados.

- Básico: borrador rápido, estructura sencilla, pocos planos y exportación ligera.
- Medio: vídeo completo con gancho, guion revisado, storyboard, voz y mezcla básica; objetivo de exportación 720p.
- Alto: mayor variedad de planos, continuidad visual más cuidada, movimiento de cámara y diseño sonoro más elaborado.
- Súper alto: animación más compleja, efectos visuales y sonoros por escena, ritmo y montaje más refinados.
- Máximo: más iteraciones de revisión, escenas más elaboradas, mezcla y composición avanzadas; objetivo de exportación 1080p.
- Ultra: máxima planificación, más variantes y revisión de escenas, movimiento y audio más detallados; 1080p como mínimo objetivo, sujeto a las capacidades reales del dispositivo.

La exportación 720p/1080p no significa que el modelo de imagen genere nativamente esos píxeles. El escalado de una imagen pequeña no recupera detalle perdido. Para mejorar detalle real se necesitará un modelo de imagen de mayor resolución o una etapa de superresolución.

## 3. Formatos de publicación

La persona elige la plataforma o la relación de aspecto:
- Vertical 9:16: TikTok, Reels y Shorts.
- Horizontal 16:9: YouTube tradicional y pantallas.
- Cuadrado 1:1: publicaciones cuadradas.

La aplicación debe adaptar el storyboard y la zona segura del texto al formato elegido. No basta con recortar al final: el encuadre debe planificarse desde el prompt y el storyboard.

## 4. Aprendizaje por estilo y proyecto

Guardar, con consentimiento del usuario:
- Estilo visual y formato elegido.
- Elementos creativos que el usuario marca como acierto.
- Errores que marca y correcciones aplicadas.
- Preferencias de ritmo, duración, planos, voz, música, efectos y subtítulos.
- Resultado de la revisión y cambios hechos antes de exportar.
- Métricas que el usuario decida importar o introducir: retención, tiempo medio de visualización, porcentaje de finalización, repeticiones y respuesta de la audiencia.

Separar memoria global, memoria por estilo y memoria por proyecto. Una preferencia de anime no debe contaminar el perfil documental. No aprender de una única publicación como si fuese una regla universal; usar tendencias de varios vídeos y permitir borrar o corregir recuerdos.

## 5. Qué significa optimizar para el algoritmo

No existe acceso público al algoritmo interno completo ni una fórmula que garantice viralidad. La app puede aprender patrones observables y recomendaciones públicas: claridad del tema, gancho inicial, retención, ritmo, finalización, repetición, adecuación al formato y respuesta de la audiencia. Debe mostrar por qué recomienda un cambio y evitar prometer visitas.

## 6. Estado técnico actual

Implementado en esta rama:
- Exportación seleccionable 540p, 720p o 1080p.
- Formatos de salida 9:16, 16:9 y 1:1.
- Adaptación de encuadre con Media3 Presentation.
- Lectura de memoria física y libre sin afirmar mínimos no medidos.

Todavía pendiente:
- Generación de vídeo/animación real entre fotogramas; el motor actual produce imágenes fijas.
- Movimiento de cámara avanzado por escena y continuidad entre clips.
- Música y efectos sonoros automáticos con biblioteca o motor adecuado.
- Gancho, storyboard y revisión automática generados por una IA conectada.
- Conexión directa y autorizada con ChatGPT o Claude. La API de cada proveedor puede tener facturación separada de las suscripciones de sus aplicaciones.
- Memoria persistente de aciertos y errores por estilo.
- Medición de consumo, velocidad y temperatura en dispositivos reales antes de recomendar RAM o perfiles.

No presentar una capacidad como terminada hasta que esté implementada, compilada y probada en un dispositivo.
