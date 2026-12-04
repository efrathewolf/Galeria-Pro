# Reglas R8/ProGuard para Tink, la librería criptográfica de
# androidx.security:security-crypto (usada para guardar la clave de "Mi nube").
# Tink referencia anotaciones (Error Prone / javax.annotation) que R8 no
# encuentra en el classpath. Son anotaciones de análisis estático, no se
# necesitan en tiempo de ejecución, así que solo se silencian las
# advertencias de clases faltantes.
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn com.google.crypto.tink.**
