# 🎵 YT-Music Clone 📱

Un clon nativo, premium y de alto rendimiento de **YouTube Music** desarrollado para dispositivos Android utilizando las tecnologías de desarrollo más modernas y eficientes.

Este proyecto cuenta con una interfaz inmersiva AMOLED, reproducción de audio nativa en segundo plano, soporte para descargas y persistencia de base de datos fuera de línea, y un canal interactivo inmersivo para artistas.

---

## ✨ Características Destacadas

* 🎨 **Diseño Ultra-Premium**: Interfaz AMOLED optimizada para pantallas oscuras, con gradientes suaves, efectos dinámicos de vidrio empañado (blur), tipografía moderna (*Outfit* / *Inter*) y micro-animaciones en Compose.
* 🎙️ **Canal de Artista Interactivo (¡Nuevo!)**: Navegación dinámica y fluida desde cualquier canción para explorar el feed completo del artista: biografía interactiva, canciones más populares, álbumes y sencillos, y navegación ilimitada entre artistas recomendados.
* 🔊 **Reproducción en Segundo Plano**: Integración nativa con **Android Media3** y **ExoPlayer**, lo que garantiza controles de reproducción en barra de notificaciones, pantalla de bloqueo y dispositivos conectados por Bluetooth.
* 📥 **Descargas y Modo Offline**: Guardado persistente de canciones en almacenamiento interno a través de **WorkManager** y base de datos local **Room**, permitiendo reproducir tu música favorita sin conexión a internet.
* 🔍 **Búsqueda Avanzada**: Búsqueda integrada consumiendo directamente el backend nativo de YouTube Music (InnerTube), con filtros inteligentes por canciones, álbumes, artistas y playlists.
* 🎤 **Letras Sincronizadas**: Visualización en tiempo real de la letra de la canción activa en el reproductor expandido, con autodesplazamiento interactivo.

---

## 🛠️ Arquitectura y Tecnologías Utilizadas

El proyecto sigue las directrices oficiales de Google para arquitectura móvil moderna y limpia:

* **Arquitectura**: **MVVM (Model-View-ViewModel)** limpio con separación de capas (Data -> Repository -> ViewModel -> UI Compose).
* **UI**: **Jetpack Compose** y **Material 3** declarativo, garantizando máximo rendimiento gráfico y reactividad.
* **Inyección de Dependencias**: **Koin** nativo en Kotlin para una inyección limpia, ligera y testeable.
* **Base de Datos Local**: **Room Database** para la gestión de descargas, historial de reproducción local y favoritos.
* **Cliente de Red / Parsing**: Implementación a medida consumiendo la API de **InnerTube (YouTube Music)** con serialización segura en Kotlin.
* **Procesos en Segundo Plano**: **WorkManager** para la descarga asíncrona y segura de canciones.

---

## 🚀 Cómo Compilar y Ejecutar

Este proyecto está configurado con Gradle y listo para ejecutarse en cualquier emulador o dispositivo físico Android:

1. Clona el repositorio:
   ```bash
   git clone https://github.com/TU_USUARIO/YT-MUSIC.git
   ```
2. Abre el proyecto en **Android Studio (Ladybug o superior)** o utiliza la terminal.
3. Compila el proyecto ejecutando:
   ```bash
   ./gradlew assembleDebug
   ```
4. Instala el APK generado en tu dispositivo móvil.

---

## 📄 Licencia

Este proyecto está desarrollado bajo la licencia MIT. Siéntete libre de colaborar, realizar forks y sugerir mejoras. ¡Que disfrutes la música! 🎧
