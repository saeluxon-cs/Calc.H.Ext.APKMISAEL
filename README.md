# Calc.H.Ext.APKMISAEL
Calculadora de horas extras para cuarto turno en Chile con distinción automática de horas con recargo de 125% o 150% según corresponda. Según los estatutos administrativos para trabajadores del sector público en salud.

## Versión 1.0

Proyecto Android nativo, original, escrito en Kotlin y con vistas nativas, sin WebView ni frameworks gráficos externos. El proyecto está pensado para el cuarto turno de salud en Chile, con un modo alternativo de horarios personalizados. No se distribuye un APK en este archivo: contiene código fuente y un flujo de compilación.

## Uso

- Selecciona un día y pulsa Largo, Noche o Diurno para registrar el horario predeterminado. Pulsa Parcial para elegir fecha y hora de inicio y término; en cuarto turno se muestra el desglose reconocido antes de guardar.
- Los días con varios tipos se dividen por colores. F indica festivo; el indicador debajo del calendario muestra saldo de H125%. El símbolo de comentario identifica registros anotados.
- Pulsa Editar para cambiar el intervalo, anotar un comentario o borrar un turno. Si el intervalo tiene varios segmentos, puedes comentar o eliminar el segmento individual y conservar los demás.
- En Ajustes puedes cambiar modalidad, horario de D, sede, tema, tarifas y límite mensual. Los meses con registros mantienen su configuración histórica; al editar tarifas se cambia el mes seleccionado y, opcionalmente, los valores para futuros meses.
- El modo personalizado conserva únicamente turnos P y sigue calculando H125% / H150%.
- En Liquidación se guardan horas reconocidas y el estado. Se muestra el mes de pago esperado (mes trabajado + uno); se señalan diferencias con la estimación pagable.
- CSV exporta el mes seleccionado, por segmentos y con opción de agregar comentarios. JSON respalda toda la base de datos y permite restaurarla; restaurar reemplaza los datos locales tras confirmación. La copia puede contener nombres y otros datos personales: guárdala de forma segura.

## Lógica

- Solo horas nominales enteras. No minutos, fracciones, cambios de hora estacionales ni conversión a UTC en el cálculo.
- DH: días lunes a viernes sin festivo aplicable. H125% es la intersección de cada intervalo con 07:00–21:00 de cada DH; H150% es lo restante.
- L: 08–20 DH / 09–20 no DH; N: 20–08/09 según el día siguiente; D: inicialmente 08–17 únicamente DH; P: libre, con ambas fechas. Horas de inicio y término se eligen de 00 a 23.
- Los turnos pueden ser contiguos, no superpuestos. Se reconocen primero L/N completos, después D completo si no solapa y los huecos son P.
- El cálculo mensual recorta los intervalos a los límites del mes independientemente de las etiquetas del calendario. El límite H125% no elimina horas registradas (solo afecta la estimación pagable); ninguna tarifa monetaria se precarga.
- Cada fecha de inicio de un segmento recibe la marca de ese segmento. Las fechas de continuación también permiten consultar los registros que las atraviesan.
- Se almacenan intervalos, segmentos, comentarios y configuración histórica de D/modalidad en SQLite; las horas nominales se derivan de los intervalos. Un cambio del calendario laboral puede actualizar las clasificaciones históricas; un cambio de sede aplica al calendario global, por lo que debe revisarse si se tienen meses de diferentes lugares de trabajo. Los importes son una estimación basada exclusivamente en las reglas del usuario y no una liquidación oficial.

## Festivos

La app incorpora datos base 2025–2027. El proveedor de sincronización es **Nager.Date**, un servicio de terceros, y se consulta solo el país CL y tres años (anterior, actual y siguiente). No se envían turnos, comentarios ni tarifas. Se comprobó directamente la respuesta de los tres años, y se compara contra la base inicial cuando existe. Si algún año falla, no se reemplazan los tres años. Los datos históricos se conservan; los festivos añadidos manualmente se guardan separados.

Los intentos automáticos están separados por al menos dos meses, se realizan al abrir la app y no programan procesos en segundo plano. El usuario puede actualizar manualmente en cualquier momento. La única advertencia automática sobre necesidad de sincronizar aparece tras detectar un nuevo año calendario; un año fuera del repositorio se indica informativamente, sin notificación emergente. Si falla un intento automático, se conserva la base y el siguiente intento automático será como mínimo dos meses después; se puede reintentar manualmente.

El calendario incluye los festivos territoriales conocidos de Arica y Parinacota y Chillán/Chillán Viejo; no se extiende el festivo comunal a toda Ñuble. Otras excepciones pueden agregarse manualmente (seleccionar territorio en ajustes). No se garantiza cobertura completa de futuros cambios legales o festivos territoriales que el proveedor no informe. Verifica cualquier caso dudoso con la normativa y tu institución.

Fuentes contrastadas:
- DGAC, Circular AIC 06/2025, calendario 2025: https://aipchile.dgac.gob.cl/dasa/aip_chile_con_contenido/ais/AIC%20PDF%20VOL%20II/AIC%202025/AIC%20-%2006%202025%20Dias%20Festivos%20y%20Modifica%20Horarios%20Verano-Invierno%202025.pdf
- DGAC, Circular AIC 01/2026, calendario 2026: https://aipchile.dgac.gob.cl/dasa/aip_chile_con_contenido/ais/AIC%20PDF%20VOL%20I/AIC%202026/AIC%20-%2001%202026%20Dias%20Festivos%20y%20Horarios%20Verano-Invierno%202026.pdf
- DGAC, AIP Chile, calendario 2026–2027: https://aipchile.dgac.gob.cl/dasa/aip_chile_con_contenido/ais/AIP%20CHILE%20VOL%20I/AIP%20CHILE%20VOL%20I%20-%20Edicion%20Completa%20Incluye%20AMDT%2068%20con%20SUP%20S02-26%20S18-26.pdf
- Ley 20.983 (incluido 17/09/2027): https://www.bcn.cl/leychile/navegar?idNorma=1098384
- Nager.Date, respuestas país CL: https://date.nager.at/api/v3/PublicHolidays/2025/CL ; https://date.nager.at/api/v3/PublicHolidays/2026/CL ; https://date.nager.at/api/v3/PublicHolidays/2027/CL
- Los tres JSON de prueba son respuestas públicas capturadas del proveedor, y las fechas electorales 2025 se contrastaron con sus datos.

## Compilar en la nube (GitHub Actions)

1. Descomprime y conserva el directorio completo (incluidos archivos ocultos como .github).
2. Crea un repositorio de GitHub y sube su contenido a la raíz.
3. En Actions, selecciona **Android CI** y pulsa Run workflow (también se ejecuta al hacer push a main/master).
4. Si compila correctamente, descarga el artefacto Calc.H.Ext.APKMISAEL_v1.0-debug: contiene el APK de prueba instalable. El APK release sin firma no se instala directamente; usa una clave propia para distribución y actualizaciones estables. No se incluye ninguna clave.

Alternativa local: Android SDK plataforma 35, build-tools 35.0.0, JDK 17, Gradle 8.9. Desde la raíz:

    gradle --no-daemon testDebugUnitTest assembleDebug

Salida esperada: app/build/outputs/apk/debug/app-debug.apk

El proyecto no incluye binarios de Gradle ni SDK; el flujo CI instala las herramientas y dependencias. Requiere Android 8.0/API 26 o posterior.

## Estructura

- Engine.kt: motor puro, intervalos, reconocimiento, cálculo y tarifas.
- Holidays.kt: base de feriados, validación y descarga bimestral.
- Store.kt: persistencia SQLite, registros, tarifas, liquidación y respaldos.
- MainActivity.kt: UI Android nativa, tema, calendario interactivo, registro y exportación.
- EngineTest.kt: casos básicos, límites y prueba diferencial aleatoria.
- HolidayTest.kt: validación de respuestas y frecuencia.
- .github/workflows/android.yml: compilación en la nube y pruebas.

## Validación y alcance

Todos los archivos Kotlin del proyecto se compilaron contra las clases de Android 15 usando Kotlin 2.0.21. Las 33 pruebas JUnit del motor y el parser aprobaron, incluyendo 3.000 intervalos aleatorios comparados contra una referencia que clasifica hora a hora. No se ejecutó todavía el ensamblado Gradle completo, ni se instaló un APK en el teléfono ni se realizaron pruebas UI instrumentadas. El flujo CI adjunto permite verificar el ensamblado real. Objetivos de tamaño <5 MB y arranque <1 s pendientes de medir. No se incluyó el logo original de APKMISAEL: el icono del proyecto es una propuesta de calendario.
