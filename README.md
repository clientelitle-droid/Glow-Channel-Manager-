# Glow Channel Manager

Aplicación Android ligera e independiente para revisar y administrar listas IPTV.

## Objetivo
- Importar listas M3U/M3U8 sin modificar el archivo original.
- Clasificar canales online, offline, lentos y con errores.
- Editar nombres, URLs, grupos y categorías.
- Detectar idioma mediante metadatos y nombre, con corrección manual.
- Crear copias de seguridad y exportar listas.

## Estado
La base Android y el flujo de compilación inicial están creados. La importación, verificación de streams, editor y exportadores se implementarán por etapas y se validarán con GitHub Actions antes de entregar un APK.

## Compilación
GitHub Actions ejecuta la tarea :app:assembleDebug al hacer push a main o manualmente desde Actions.
