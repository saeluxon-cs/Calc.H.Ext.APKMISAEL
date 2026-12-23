# Validación del código fuente

- Compilador: Kotlin 2.0.21, objetivo JVM 17; compilación directa de todos los archivos Kotlin contra clases Android 15.
- Suite JUnit 4.13.2: 33 pruebas, incluye 3.000 intervalos aleatorios, comprobación de continuidad y duración exacta de los segmentos.
- Tres respuestas JSON del endpoint Nager.Date obtenidas directamente para 2025, 2026, 2027 y usadas como fixtures de pruebas.
- No se verificó todavía el ensamblado con Gradle/SDK completo, la ejecución UI en un Android real, ni el tiempo de arranque, consumo de energía o tamaño de APK final.
- Las advertencias del compilador sobre APIs deprecadas no impidieron compilar.
