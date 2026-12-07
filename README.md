# Tech-Flow

Aplicación de escritorio para apoyar la gestión de inventario, entradas y ventas
de una tienda. Está desarrollada en Java 17 con JavaFX y guarda sus datos locales
en archivos CSV dentro de `data/`. La interfaz adapta su tamaño inicial al espacio
disponible del monitor, compacta la navegación en ventanas estrechas y permite
desplazarse por las vistas, formularios y ventanas emergentes cuando el espacio
vertical es limitado.

## Funcionalidades

- Acceso de empleados con los roles administrador, cajero y almacenero.
- Administración de caja, productos, empleados y proveedores.
- Panel administrativo con un indicador de dinero disponible en caja, barra de estado y actualización automática al cambiar ventas o movimientos; el detalle de ventas permanece en una tabla.
- Consulta de inventario y alerta visual para productos con cinco unidades o menos.
- Alta de productos en almacén con validaciones inmediatas, mensajes específicos por campo y sugerencias de categorías existentes.
- Registro e importación de entradas de almacén.
- Búsqueda de productos, carrito, proformas, ventas, anulaciones por CI con listado de compras y plazo de devolución de siete días para ventas confirmadas, y garantías.
- Validación de datos del cliente en ventas, exigiendo nombre y apellido, CI y teléfono válidos.
- Cobro en efectivo con registro del monto recibido, vuelto y ventas por cajero; el administrador declara el saldo inicial al abrir la caja y asigna, repone y concilia fondos de cambio individuales.
- El saldo de caja se calcula desde `ventas.csv`, `caja.csv` y `movimientos_caja.csv` con una única fuente de verdad; no se duplican ventas ni se cuentan como ingresos las transferencias internas de fondos de cajero. Si falta el saldo inicial, se solicita un conteo físico en lugar de estimarlo.
- Exportación de resúmenes e informes de texto desde las pantallas correspondientes.

## Requisitos

- JDK 17.
- Maven instalado y disponible como `mvn`.
- Entorno gráfico de escritorio para ejecutar JavaFX.

## Compilar, probar y ejecutar

Desde esta carpeta, donde se encuentra `pom.xml`:

```powershell
mvn test
mvn javafx:run
```

Para limpiar y ejecutar las pruebas:

```powershell
mvn clean test
```

Las pruebas usan JUnit 5. Los resultados detallados se guardan en
`target/surefire-reports/`.

El punto de entrada configurado por Maven es la interfaz JavaFX (`com.overbyte.Main`).
El código también conserva un menú de consola en `src/main/java/Main.java`; ese
archivo no es el punto de entrada que usa `mvn javafx:run`.

## Datos y copias de seguridad

La aplicación usa los CSV de `data/` como almacenamiento de trabajo. Haz una
copia de esa carpeta antes de ejecutar operaciones que modifiquen datos o de
reemplazar archivos. Las contraseñas se guardan en texto legible en
`data/empleado.csv`; los datos de muestra no deben reutilizarse como credenciales
de producción. `data/movimientos_caja.csv` conserva el historial de asignaciones,
reposiciones, retiros y vueltos por cajero.

## Documentación

La carpeta [`documentacion/`](documentacion/DOCUMENTACION.md) contiene el informe técnico,
el manual de instalación y el manual de usuario, junto con instrucciones para
generar sus PDF.

## Actualización de pruebas (primera etapa)

### Qué se hizo

- Se agregaron tests unitarios (JUnit 5, un assert por test) para reforzar validaciones de datos, sin modificar código de producción.
- Nuevos/actualizados:
  - `src/test/java/services/ValidadorDatosTest.java` (nuevo): validación de CI de Bolivia.
  - `src/test/java/user/AdministradorTest.java`: validaciones de CI al crear empleado.
  - `src/test/java/services/VerificadorTest.java`: casos de login esperados por CI.
- Regla de CI definida para las pruebas:
  - Para dar de alta empleados: **CI numérica de 8 o 9 dígitos**.
  - Login esperado: **CI + contraseña**.
  - Para `ValidadorDatos.ciValida(...)` (CI general): rango de **3.000.000** a **25.000.000**.
  - La CI de empleado rechaza longitudes distintas de 8 o 9 dígitos, letras, espacios, guiones, decimales y códigos tipo `ADM-001`.

### Resultado actual de estas pruebas

Ejecución:

```bash
mvn -q -Dtest=ValidadorDatosTest,AdministradorTest,VerificadorTest test
```

Resultado observado: **109 tests, 12 fallas, 1 error**. Las fallas/errores corresponden a brechas de implementación actual (no a errores de compilación de los tests).

### Qué se espera que implemente desarrollo

- Hacer que `ValidadorDatos.ciValida(...)` cumpla la regla de CI (numérica y rango 3.000.000–25.000.000).
- Hacer que `Administrador.anadirEmpleado(...)` rechace CI inválidas y no persista cambios cuando la validación falla.
- Migrar el login (`Verificador.iniciarSesion`) a autenticación por **CI + contraseña** (no por nombre), rechazando `ADM-001`/formatos no válidos.
- Actualizar datos semilla/fixtures para no depender de `ADM-001` (usar CI válida) y mantener consistencia con el nuevo login.
- Mantener el criterio de validación: entrada inválida => error/rechazo claro y sin efectos secundarios (no modificar CSV/stock/caja).

### Próxima etapa (después de poner esto en verde)

- Reforzar validaciones de Vendedor/Almacén con casos borde y pruebas de “no side effects”.
- Arreglar fixtures de `MainTest` para que la suite de integración vuelva a dar señal.
- Agregar tests para: “Mis ventas” (cajero), oneshot/setup inicial de admin, recuperación de cuenta, notificaciones y dinero para cambio.

### Recomendación de implementación (algoritmos)

- Para las validaciones de entrada (CI, teléfono, identificador, nombre/texto, contraseña), se recomienda implementar un **DFA (Autómata Finito Determinista)** por tipo de campo.
- Motivo: hace explícitos los estados de validación, evita ambigüedades de regex y facilita probar bordes (acepta/rechaza).
- Los tests de `ValidadorDatosTest` deben usarse como guía de comportamiento; la implementación interna puede cambiar a DFA sin cambiar el contrato esperado.
- (tareas) pendientes - test guía (mover a `src/test/java` cuando exista la clase): `documentacion/(tareas) pendientes/AutomataFinitoDeterministaTest.java`.
