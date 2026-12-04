# Galería Pro

Aplicación Android para explorar y abrir archivos locales desde el teléfono.

## Funciones de esta primera versión
- Secciones para fotografías, videos y documentos.
- Selector de archivos nativo de Android (Storage Access Framework).
- Apertura con aplicaciones compatibles instaladas: PDF, Word, Excel, PowerPoint, TXT, CSV, imágenes y videos.
- Sección «Apoyar al desarrollador» con el correo PayPal indicado por el desarrollador.
- Por defecto no sube los archivos personales a servidores ni requiere cuenta.

## Mi nube (opcional, apagado por defecto)
En Ajustes > «Conectar a mi nube» se puede conectar la app a una nube privada propia (servidor + clave que el usuario escribe; la clave queda cifrada solo en ese teléfono). Sin activarlo y sin clave, la app nunca contacta ningún servidor. Conectada, la sección «Mi nube» muestra y descarga los archivos de la nube, y las fotos y videos nuevos del teléfono se suben solos (solo por Wi-Fi por defecto). La API del servidor (`api.php`) no vive en este repo: solo existe en el servidor del usuario.

## Donaciones
Desarrollador: **Efrain Vazquez**  
Correo PayPal: **2cctv4@gmail.com**

El botón de PayPal abre el sitio oficial; el usuario puede copiar el correo para localizar/enviar el pago. Para un enlace de donación directo se debe configurar y verificar un enlace PayPal.Me o un enlace oficial de cobro en la cuenta del desarrollador. No se ha inventado uno.

## Compilar
Requiere JDK 17 y Android SDK. Ejecuta:
`gradle assembleDebug`

La APK se genera en `app/build/outputs/apk/debug/app-debug.apk`.

## Estado
Versión inicial del proyecto. La organización visual persistente por álbumes, miniaturas, favoritos, duplicados, papelera y visor integrado son mejoras previstas; no se anuncian como disponibles en esta versión.
