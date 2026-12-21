# Tesorería Escolar

Aplicación multiplataforma (**Android + Escritorio + soporte iOS**) construida con **Kotlin Multiplatform (KMP)** y **Compose Multiplatform**, diseñada bajo **Clean Architecture + MVVM** para tesoreras de salón o escuela.

## Funcionalidades principales
- **Tarjetas por concepto**: Crea tarjetas independientes (ej. *Gas*, *Pago de fichas*, *Aniversario*) con cuotas **Diarias, Semanales, Mensuales o Únicas**.
- **Padrón flexible de padres**: Agrega padres dentro de cada tarjeta conforme se acercan a pagar o reutiliza padres ya registrados en otras tarjetas. Soporte para **múltiples hijos** (1 hijo por defecto, multiplicación automática si tiene 2 o más).
- **Cálculo automático de periodos**: Registra el monto que entregó el padre y el sistema marca automáticamente los periodos cubiertos (incluyendo **adelantos** y **pagos parciales**).
- **Ingresos y egresos en cada tarjeta**: Controla compras, gastos y otros ingresos con saldo real en caja y monto pendiente por cobrar.
- **Reportes en PDF**: Genera y descarga/comparte el balance completo en PDF tanto en Android como en Escritorio.
- **Modo Invitado + Respaldo con Google**: Funciona 100% sin internet con SQLite local (**SQLDelight**) y permite vincular la cuenta de invitado con **Google (Supabase)** sin perder ningún registro.

## Arquitectura
- `:shared` — Código compartido (Clean Architecture: `domain`, `data`, `presentation`, `di` + SQLDelight + Supabase + puentes `expect`/`actual`).
- `:androidApp` — Aplicación Android (APK + FileProvider PDF + deep link OAuth `tesoreria://auth-callback`).
- `:desktopApp` — Aplicación de Escritorio JVM (Windows / macOS / Linux + OpenPDF + OAuth `http://localhost:8080/callback`).
- `docs/` — Página web de descargas y Política de Privacidad para GitHub Pages.
- `supabase/schema.sql` — Esquema PostgreSQL + políticas RLS.

## Configuración rápida de Supabase
Crea o edita `local.properties` en la raíz del proyecto:
```properties
SUPABASE_URL=https://apgybrtubuqolmgkppkh.supabase.co
SUPABASE_ANON_KEY=TU_CLAVE_PUBLISHABLE_O_ANON
```

## Comandos útiles
- **Pruebas unitarias**: `./gradlew :shared:desktopTest`
- **Ejecutar en Escritorio**: `./gradlew :desktopApp:run`
- **Empaquetar instalador Escritorio**: `./gradlew :desktopApp:packageDistributionForCurrentOS`
- **Compilar APK Android Debug**: `./gradlew :androidApp:assembleDebug`
