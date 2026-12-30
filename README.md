# Notificación App Simple — Captura y Alertas de Notificaciones en Tiempo Real (Android)

[![Platform](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white)](#tecnologías-usadas)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)](#tecnologías-usadas)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4)](#tecnologías-usadas)
[![APK Size](https://img.shields.io/badge/APK%20Release%20(R8)-~1.5%20MB%20Universal-742284)](#compilación-y-pruebas)
[![License](https://img.shields.io/badge/License-PolyForm%20Noncommercial%201.0.0-orange)](LICENSE)

Aplicación Android nativa, liviana (~1.5 MB universal con R8) y de **bajo consumo de batería** que escucha notificaciones de cualquier aplicación configurada, filtra los mensajes mediante **múltiples expresiones regulares (Regex)** para extraer con exactitud el **remitente (`nombre`)** y el **valor (`monto`)**, y emite una alerta en tiempo real por **voz (TTS en español)** y/o **sonido personalizado (MP3/WAV)**.

---

## Características principales

- **Escucha en segundo plano de bajo consumo:** basada en `NotificationListenerService` disparado únicamente por eventos del sistema (sin ciclos de sondeo ni wake-locks continuos), con reconexión tras reinicio (`BootReceiver`), filtro anti-duplicados configurable y modo persistente opcional para dispositivos con ahorro agresivo de batería.
- **Motor multi-Regex flexible y seguro:**
  - Permite definir múltiples reglas ordenadas por prioridad, activar/desactivar cada regla y filtrar por paquete de aplicación.
  - Soporta grupos nombrados `(?<nombre>...)` y `(?<monto>...)` (o grupos posicionales), validación de sintaxis en tiempo real, descarte automático de mensajes que no coinciden y un probador en vivo con registro diagnóstico de notificaciones recientes.
- **Actualización rápida por JSON / GitHub Gist + tarea a medianoche (00:00):**
  - Permite definir aplicaciones y sus reglas Regex en un archivo JSON remoto (por ejemplo, GitHub Gist).
  - Normaliza automáticamente enlaces `raw` de GitHub Gist quitando el hash del commit para leer siempre la última edición.
  - Incluye sincronización manual en 1 toque, copiar/pegar JSON y programación automática diaria a las **00:00** con Android `JobScheduler` (`PERSISTED`, solo con red disponible).
- **Alertas de audio y voz en tiempo real:**
  - Modos configurables: **Sonido + Voz (TTS)**, **Solo Voz (TTS)** o **Solo Alarma (MP3/WAV)**.
  - Incluye timbre WAV integrado y selector de archivos **MP3/WAV** desde el almacenamiento del equipo con duración máxima configurable.
  - Voz TTS en español con plantilla editable (`{nombre}`, `{monto}`, `{monto_numero}`, `{app}`), velocidad/tono configurables, cola FIFO para eventos consecutivos y liberación automática del motor TTS tras 2 minutos de inactividad.
  - Elección de **Canal de Alarma** (suena incluso en silencio o vibración) o **Canal Multimedia**, más opción de forzar volumen temporal con restauración automática.
- **Historial local y simulador integrado:**
  - Persistencia local en SQLite con resumen total del día, reproducción rápida, exportación CSV y simulador de notificaciones reales del sistema para pruebas sin depender de notificaciones externas.

---

## Arquitectura

La aplicación sigue una arquitectura modular orientada a eventos y estado reactivo unidireccional (`StateFlow`), sin dependencias pesadas ni procesos de sondeo continuo:

```mermaid
flowchart TD
    OS["Android NotificationManagerService"] -->|"onNotificationPosted() (IPC por eventos)"| NLS["NotificationListenerService"]
    SIM["NotificationSimulator (Pruebas)"] --> OS

    NLS -->|"Filtra paquete, duplicados y flags"| RE["RegexEngine"]
    RE -->|"Extrae nombre y monto"| REPO["Repository (SQLite + SharedPreferences + StateFlow)"]
    NLS -->|"Registra diagnóstico raw"| REPO
    NLS -->|"Encola alerta"| PLAYER["AlertPlayer (Cola FIFO + MediaPlayer + TTS)"]

    GIST["GitHub Gist / URL JSON"] -->|"HTTP GET + validación atómica"| SYNC["RemoteConfigSyncManager"]
    JOB["MidnightSyncJobService (JobScheduler 00:00)"] --> SYNC
    SYNC -->|"Parsea y valida cada Regex"| JSON["RemoteConfigJson"]
    JSON --> REPO

    REPO -->|"StateFlow reactivo"| UI["Jetpack Compose UI (Inicio · Regex · Apps · Alertas)"]
    UI -->|"Configuración, pruebas y sync manual"| REPO
    UI --> SYNC
    UI --> PLAYER
```

### Capas y responsabilidades

| Capa | Paquete | Responsabilidad |
| :--- | :--- | :--- |
| **Captura (Eventos OS)** | `service/` | Recibe notificaciones en tiempo real vía Binder, ignora resúmenes/propias/duplicados, mantiene reconexión tras reinicio y permite publicar notificaciones reales simuladas. |
| **Motor de Dominio** | `engine/`, `model/` | Compila y evalúa reglas ordenadas por prioridad, normaliza nombres y valores numéricos, genera texto natural en español para TTS y valida/serializa configuraciones JSON por aplicación. |
| **Persistencia** | `data/` | Almacena historial de eventos capturados, reglas Regex, apps monitoreadas y buffer circular de últimas 30 notificaciones crudas en SQLite nativo; expone cambios en tiempo real vía `StateFlow`. |
| **Audio y Voz** | `audio/` | Gestiona cola secuencial (Coroutines `Channel`), foco de audio, canal Alarma/Multimedia, ajuste/restauración temporal de volumen, reproducción MP3/WAV y motor `TextToSpeech` con apagado por inactividad. |
| **Sincronización Remota** | `sync/` | Descarga JSON vía `HttpURLConnection`, normaliza URLs de GitHub Gist a última revisión, aplica cambios de forma atómica en transacción SQLite y programa la tarea diaria de las 00:00. |
| **Interfaz (UI)** | `ui/` | Interfaz Material 3 de 4 pestañas, gestión de permisos Android 8–16+, selector de apps instaladas, selector SAF de audio MP3/WAV y probador Regex en vivo. |

---

## Estructura del proyecto

```text
notificacion-app-simple/
├── LICENSE                        # Licencia de uso no comercial (PolyForm Noncommercial 1.0.0)
├── README.md                      # Documentación del proyecto
├── regex-config-example.json      # Plantilla JSON de ejemplo para sincronización remota
├── keystore.properties.example    # Plantilla para firma release local
├── build.gradle.kts               # Configuración raíz de plugins Gradle/AGP/Compose
├── settings.gradle.kts            # Definición de repositorios y módulos
├── gradle.properties              # Opciones de compilación Gradle
├── gradlew / gradlew.bat          # Gradle Wrapper 9.6.0
└── app/
    ├── build.gradle.kts           # Dependencias, SDKs, firma release externa y R8
    ├── proguard-rules.pro         # Reglas de conservación para R8/ProGuard
    └── src/
        ├── main/
        │   ├── AndroidManifest.xml
        │   ├── java/              # Código fuente Kotlin organizado por capas
        │   │   ├── model/         # Modelos de datos y enums de configuración
        │   │   ├── engine/        # Motor Regex, parser JSON y configuración inicial
        │   │   ├── data/          # Base de datos SQLite y repositorio StateFlow
        │   │   ├── audio/         # Cola de alertas, MediaPlayer (MP3/WAV) y TTS
        │   │   ├── service/       # NotificationListenerService, BootReceiver, FGS opcional y simulador
        │   │   ├── sync/          # Sincronización HTTP/Gist y JobService de medianoche
        │   │   └── ui/            # Pantallas Compose Material 3 (Inicio, Regex, Apps, Alertas)
        │   └── res/               # Recursos vectoriales, ícono adaptativo y timbre WAV integrado
        └── test/                  # Pruebas unitarias (motor Regex y parser JSON)
```

---

## Tecnologías usadas

| Tecnología | Versión / API | Uso en el proyecto |
| :--- | :--- | :--- |
| **Kotlin** | `2.2.10` | Lenguaje principal de toda la aplicación. |
| **Jetpack Compose + Material 3** | Compose BOM `2026.02.01` | Interfaz declarativa reactiva con soporte de tema claro/oscuro. |
| **Android Gradle Plugin (AGP)** | `9.4.1` | Compilación, optimización de recursos y empaquetado. |
| **Gradle Wrapper** | `9.6.0` | Sistema de build reproducible. |
| **R8 (`minify` + `shrinkResources`)** | Integrado en AGP | Reducción y optimización del APK release (~12 MB → **~1.5 MB** universal). |
| **Android SDK** | `minSdk 26` / `targetSdk 36` / `compileSdk 37` | Compatible desde Android 8.0 hasta versiones modernas. |
| **NotificationListenerService** | Android Framework | Captura de notificaciones de terceros por eventos sin sondeo. |
| **SQLite nativo (`SQLiteOpenHelper`)** | Android Framework | Persistencia liviana sin sobrecarga de ORM ni procesadores de anotaciones. |
| **Kotlin Coroutines + `StateFlow` / `Channel`** | Kotlinx Coroutines | Operaciones asíncronas, cola de alertas FIFO y reactividad de UI. |
| **Android `TextToSpeech` & `MediaPlayer`** | Android Framework | Síntesis de voz en español y reproducción de audio MP3/WAV con AudioFocus. |
| **Android `JobScheduler`** | Android Framework | Sincronización programada diaria a medianoche (`00:00`) de bajo consumo. |
| **Storage Access Framework (SAF)** | `ActivityResultContracts.OpenDocument` | Selección persistente de archivos MP3/WAV sin requerir permisos amplios de almacenamiento. |
| **JUnit 4 + `org.json`** | `4.13.2` / `20240303` | Pruebas unitarias de expresiones regulares y parseo JSON. |

---

## Formato JSON para actualización remota (GitHub Gist)

Puedes alojar tus aplicaciones y reglas en un archivo JSON remoto (por ejemplo, un GitHub Gist):

```json
{
  "version": 1,
  "updated_at": "2026-12-30",
  "apps": [
    {
      "package_name": "com.ejemplo.app",
      "label": "App de Ejemplo",
      "enabled": true,
      "rules": [
        {
          "id": "regla_ejemplo_1",
          "name": "Ejemplo: [Nombre] te envió S/ [Monto]",
          "pattern": "(?i)(?<nombre>[^\\n:]{2,80}?)\\s+te\\s+envi[oó]\\s+s/\\.?\\s*(?<monto>\\d{1,3}(?:,\\d{3})*(?:\\.\\d{1,2})?|\\d+(?:[.,]\\d{1,2})?)",
          "target": "BODY_THEN_COMBINED",
          "enabled": true
        }
      ]
    }
  ],
  "global_rules": []
}
```

- **Reglas por app (`apps[].rules`):** se aplican exclusivamente al `package_name` de esa aplicación.
- **Reglas globales (`global_rules`):** se aplican a todas las aplicaciones activas.
- **Grupos requeridos:** `(?<nombre>...)` y `(?<monto>...)` (o 2 grupos posicionales).
- **Enlace recomendado:** pega tu URL `raw` de GitHub Gist en la pestaña **Regex**; la app elimina automáticamente el hash de commit si está presente para descargar siempre la versión más reciente.

---

## Compilación y pruebas

### Requisitos
- JDK 17+ (o JBR incluido con Android Studio)
- Android SDK con `platforms/android-37.0` y `build-tools/36.0.0`
- Archivo `local.properties` apuntando a tu SDK (`sdk.dir=/ruta/a/Android/Sdk`)

### Comandos

```bash
# Ejecutar pruebas unitarias
./gradlew testDebugUnitTest

# Compilar APK debug
./gradlew assembleDebug

# Compilar APK release optimizado con R8 (~1.5 MB universal)
./gradlew assembleRelease
```

> **Firma release opcional:** copia [`keystore.properties.example`](keystore.properties.example) como `keystore.properties` (ignorado por Git) y coloca la ruta y credenciales de tu archivo `.jks`. Si no existe `keystore.properties`, `assembleRelease` usará automáticamente la firma de depuración local.

El APK release se genera en:
`app/build/outputs/apk/release/app-release.apk`

---

## Instalación y permisos en Android

1. Instala el APK en tu dispositivo Android (Android 8.0 o superior).
2. Abre la aplicación y pulsa **Dar acceso** para activar *Acceso a notificaciones*.
   - **Nota para Android 13 / 14 / 15 / 16:** al instalar un APK manualmente fuera de Play Store, Android bloquea inicialmente este permiso por seguridad. Toca **Info app** dentro de la app → menú `⋮` (esquina superior derecha) → **Permitir ajustes restringidos**, y luego habilita el acceso a notificaciones.
3. Pulsa **Quitar límite batería** para evitar que el sistema (especialmente MIUI/HyperOS, OneUI o EMUI) suspenda el servicio.
4. Usa el botón **Simular** en la pantalla de Inicio para verificar la captura, el Regex y el audio/TTS en tiempo real.

---

## Aviso de seguridad

Esta aplicación actúa únicamente como un asistente auditivo y de registro basado en las notificaciones recibidas en el dispositivo. **Las notificaciones pueden ser suplantadas o demoradas por red**; verifica siempre cualquier evento o movimiento directamente dentro de la aplicación oficial correspondiente.

---

## Licencia (Uso No Comercial)

Este proyecto se distribuye bajo la licencia **[PolyForm Noncommercial License 1.0.0](LICENSE)** (`Copyright (c) 2026 lund133369`).

- **Permitido:** uso personal, estudio, pruebas, modificación y redistribución **estrictamente sin fines comerciales**, conservando el aviso de autoría y la licencia.
- **No permitido:** uso comercial, venta, comercialización, inclusión en productos/servicios con fines de lucro o uso en operaciones comerciales sin autorización previa por escrito del autor.
- **Sin garantía:** el software se entrega *"tal cual"* (`AS IS`), sin garantías ni responsabilidad por parte del autor.
