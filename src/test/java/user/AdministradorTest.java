package user;

import java.nio.file.Path;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import models.Producto;
import models.Proveedor;
import services.MotorCSV;
import services.PasswordHasher;

@DisplayName("administrador")
class AdministradorTest {

    private static final String NOMBRE_INVALIDO = "@@@";
    private static final String CI_INVALIDA = "@@@";
    private static final String CONTRASENA_CORTA = "123";
    private static final String NOMBRE_CON_ACENTOS = "José Núñez";

    @TempDir
    Path directorio;

    private Administrador gestor() {
        return new Administrador("CI-ADM", "Admin", "pw", directorio);
    }

    private Producto producto(String id, int stock) {
        return new Producto(id, "Producto " + id, 10.0, 15.0, "desc", stock, "Marca", "Cat");
    }

    private MotorCSV csv() {
        return new MotorCSV(directorio);
    }

    @Test
    @DisplayName("El constructor asigna el rol ADMINISTRADOR")
    void constructorAsignaRolAdministrador() {
        assertEquals(Rol.ADMINISTRADOR, gestor().getRol());
    }

    @Test
    @DisplayName("El administrador asigna, repone y concilia el fondo de un cajero")
    void administraFondoDeCambioDelCajero() {
        csv().escribirCSV(csv().rutaDatos("empleado.csv").toString(), List.of(
                new String[]{"ci", "nombre", "rol", "contrasena"},
                new String[]{"CI-VEN", "Vendedor", "CAJERO", "pw"}));
        Administrador administrador = gestor();

        assertTrue(administrador.asignarFondoCambio("CI-VEN", new BigDecimal("50.00")));
        assertFalse(administrador.asignarFondoCambio("CI-VEN", new BigDecimal("10.00")));
        assertTrue(administrador.reponerFondoCambio("CI-VEN", new BigDecimal("20.00")));
        assertFalse(administrador.retirarFondoCambio("CI-VEN", new BigDecimal("100.00")));
        assertTrue(administrador.retirarFondoCambio("CI-VEN", new BigDecimal("15.00")));

        assertEquals(new BigDecimal("55.00"), administrador.consultarSaldoFondoCambio("CI-VEN"));
        assertEquals(3, administrador.consultarMovimientosFondoCambio("CI-VEN").size());
    }

    @Test
    @DisplayName("El administrador no puede asignar fondos a empleados que no son cajeros")
    void noAdministraFondoDeOtrosRoles() {
        csv().escribirCSV(csv().rutaDatos("empleado.csv").toString(), List.of(
                new String[]{"ci", "nombre", "rol", "contrasena"},
                new String[]{"CI-ALM", "Almacen", "ALMACENERO", "pw"}));

        assertFalse(gestor().asignarFondoCambio("CI-ALM", new BigDecimal("50.00")));
        assertNull(gestor().consultarSaldoFondoCambio("CI-ALM"));
    }

    @Test
    @DisplayName("El gestor es una instancia de Empleado")
    void gestorEsInstanciaDeEmpleado() {
        assertTrue(gestor() instanceof Empleado);
    }

    @Test
    @DisplayName("Abrir la caja devuelve true")
    void abrirCajaDevuelveTrue() {
        Administrador gestor = gestor();
        assertTrue(gestor.abrirCaja());
    }

    @Test
    @DisplayName("Abrir la caja registra el estado abierta")
    void abrirCajaRegistraEstadoAbierta() {
        Administrador gestor = gestor();
        gestor.abrirCaja();
        assertEquals("ABIERTA", csv().leerCSV(csv().rutaDatos("caja.csv").toString()).get(1)[0]);
    }

    @Test
    @DisplayName("Cerrar la caja devuelve true")
    void cerrarCajaDevuelveTrue() {
        Administrador gestor = gestor();
        assertTrue(gestor.cerrarCaja());
    }

    @Test
    @DisplayName("Cerrar la caja registra el estado cerrada")
    void cerrarCajaRegistraEstadoCerrada() {
        Administrador gestor = gestor();
        gestor.abrirCaja();
        gestor.cerrarCaja();
        assertEquals("CERRADA", csv().leerCSV(csv().rutaDatos("caja.csv").toString()).get(1)[0]);
    }

    @Test
    @DisplayName("Abrir la caja persiste el saldo inicial declarado")
    void abrirCajaPersisteSaldoInicial() {
        Administrador gestor = gestor();
        assertTrue(gestor.abrirCaja(new BigDecimal("250.50")));

        List<String[]> filas = csv().leerCSV(csv().rutaDatos("caja.csv").toString());
        assertEquals("saldoInicial", filas.get(0)[4]);
        assertEquals("ABIERTA", filas.get(1)[0]);
        assertEquals("250.50", filas.get(1)[4]);
    }

    @Test
    @DisplayName("Cerrar la caja conserva el saldo inicial y la fecha de apertura")
    void cerrarCajaConservaSaldoInicial() {
        Administrador gestor = gestor();
        assertTrue(gestor.abrirCaja(new BigDecimal("120.00")));
        List<String[]> antes = csv().leerCSV(csv().rutaDatos("caja.csv").toString());
        String apertura = antes.get(1)[1];

        assertTrue(gestor.cerrarCaja());
        List<String[]> despues = csv().leerCSV(csv().rutaDatos("caja.csv").toString());
        assertEquals("CERRADA", despues.get(1)[0]);
        assertEquals(apertura, despues.get(1)[1]);
        assertEquals("120.00", despues.get(1)[4]);
    }

    @Test
    @DisplayName("No se abre la caja con un saldo inicial inválido")
    void noAbreCajaConSaldoInvalido() {
        Administrador gestor = gestor();
        assertFalse(gestor.abrirCaja(new BigDecimal("-1.00")));
        assertFalse(gestor.abrirCaja(new BigDecimal("10.999")));
    }

    @Test
    @DisplayName("Ver ventas e ingresos diarios no lanza excepcion")
    void verVentasEIngresosDiariosNoLanzaExcepcion() {
        Administrador gestor = gestor();
        assertDoesNotThrow(gestor::verVentasEIngresosDiarios);
    }

    @Test
    @DisplayName("Ver inventario no lanza excepcion")
    void verInventarioNoLanzaExcepcion() {
        Administrador gestor = gestor();
        assertDoesNotThrow(gestor::verInventario);
    }

    @Test
    @DisplayName("Ver analisis de entradas diarias no lanza excepcion")
    void verAnalisisEntradasDiariasNoLanzaExcepcion() {
        Administrador gestor = gestor();
        assertDoesNotThrow(gestor::verAnalisisEntradasDiarias);
    }

    @Test
    @DisplayName("Consultar ventas por rango con fechas nulas no lanza excepcion")
    void consultarVentasRangoFechasNulasNoLanzaExcepcion() {
        Administrador gestor = gestor();
        assertDoesNotThrow(() -> gestor.consultarVentasPorRangoFechas(null, null));
    }

    @Test
    @DisplayName("Consultar ventas por rango con fecha fin menor a inicio no lanza excepcion")
    void consultarVentasRangoFechaFinMenorNoLanzaExcepcion() {
        Administrador gestor = gestor();
        assertDoesNotThrow(() -> gestor.consultarVentasPorRangoFechas(LocalDate.now(), LocalDate.now().minusDays(1)));
    }

    @Test
    @DisplayName("Registrar entrada de producto devuelve true")
    void registrarEntradaProductoDevuelveTrue() {
        Administrador gestor = gestor();
        assertTrue(gestor.ingresarEntradaProducto(producto("P1", 4)));
    }

    @Test
    @DisplayName("Registrar entrada de producto nulo devuelve false")
    void registrarEntradaProductoNuloDevuelveFalse() {
        Administrador gestor = gestor();
        assertFalse(gestor.ingresarEntradaProducto(null));
    }

    @Test
    @DisplayName("Registrar entrada de producto actualiza el stock en inventario")
    void registrarEntradaProductoActualizaStock() {
        Administrador gestor = gestor();
        gestor.ingresarEntradaProducto(producto("P1", 4));
        assertEquals("4", csv().leerCSV(csv().rutaDatos("inventario.csv").toString()).get(1)[7]);
    }

    @Test
    @DisplayName("Registrar entrada de producto deja registro en entradas")
    void registrarEntradaProductoDejaRegistroEnEntradas() {
        Administrador gestor = gestor();
        gestor.ingresarEntradaProducto(producto("P1", 4));
        assertEquals(2, csv().leerCSV(csv().rutaDatos("entradas.csv").toString()).size());
    }

    @Test
    @DisplayName("Importar entradas desde CSV devuelve true")
    void importarEntradasDesdeCSVDevuelveTrue() {
        Administrador gestor = gestor();
        csv().escribirCSV(csv().rutaDatos("proveedores.csv").toString(), List.of(
                new String[]{"idProveedor", "nombreProveedor", "contactoProveedor"},
                new String[]{"PROV-1", "Proveedor", "123"}));
        String fuente = directorio.resolve("entradas.txt").toString();
        csv().escribirCSV(fuente, List.of(
                new String[]{"idProveedor", "idProducto", "nombreProducto", "marca", "categoria", "precio", "cantidad"},
                new String[]{"PROV-1", "P1", "Nuevo", "Marca", "Cat", "10", "3"}));
        assertTrue(gestor.ingresarEntradasDesdeCSV(fuente));
    }

    @Test
    @DisplayName("Importar entradas desde ruta vacia devuelve false")
    void importarEntradasDesdeRutaVaciaDevuelveFalse() {
        Administrador gestor = gestor();
        assertFalse(gestor.ingresarEntradasDesdeCSV(""));
    }

    @Test
    @DisplayName("Importar entradas actualiza el stock del producto")
    void importarEntradasActualizaStock() {
        Administrador gestor = gestor();
        csv().escribirCSV(csv().rutaDatos("proveedores.csv").toString(), List.of(
                new String[]{"idProveedor", "nombreProveedor", "contactoProveedor"},
                new String[]{"PROV-1", "Proveedor", "123"}));
        String fuente = directorio.resolve("entradas.txt").toString();
        csv().escribirCSV(fuente, List.of(
                new String[]{"idProveedor", "idProducto", "nombreProducto", "marca", "categoria", "precio", "cantidad"},
                new String[]{"PROV-1", "P1", "Nuevo", "Marca", "Cat", "10", "3"}));
        gestor.ingresarEntradasDesdeCSV(fuente);
        assertEquals("3", csv().leerCSV(csv().rutaDatos("inventario.csv").toString()).get(1)[7]);
    }

    @Test
    @DisplayName("Agregar un empleado devuelve true")
    void agregarEmpleadoDevuelveTrue() {
        Administrador gestor = gestor();
        Empleado empleado = new Empleado("12345678", "Bea", "pw1234", Rol.CAJERO);
        assertTrue(gestor.anadirEmpleado(empleado));
    }

    @Test
    @DisplayName("Agregar un empleado persiste la contraseña como hash")
    void agregarEmpleadoGuardaHashDeContrasena() {
        Administrador gestor = gestor();
        gestor.anadirEmpleado(new Empleado("12345678", "Bea", "pw1234", Rol.CAJERO));

        String almacenada = csv().leerCSV(csv().rutaDatos("empleado.csv").toString()).get(1)[3];
        assertTrue(PasswordHasher.isHashed(almacenada));
        assertTrue(PasswordHasher.matches("pw1234", almacenada));
    }

    @Test
    @DisplayName("Agregar un empleado con un nombre de menos de tres letras devuelve false")
    void agregarEmpleadoNombreCortoDevuelveFalse() {
        Administrador gestor = gestor();
        Empleado empleado = new Empleado("12345678", "Al", "pw1234", Rol.CAJERO);
        assertFalse(gestor.anadirEmpleado(empleado));
    }

    @Test
    @DisplayName("Agregar un empleado duplicado devuelve false")
    void agregarEmpleadoDuplicadoDevuelveFalse() {
        Administrador gestor = gestor();
        Empleado empleado = new Empleado("12345678", "Bea", "pw1234", Rol.CAJERO);
        gestor.anadirEmpleado(empleado);
        assertFalse(gestor.anadirEmpleado(empleado));
    }

    @Test
    @DisplayName("Actualizar empleado conserva su contraseña si no se solicita un cambio")
    void actualizarEmpleadoConservaContrasenaSiNoSeCambia() {
        Administrador gestor = gestor();
        gestor.anadirEmpleado(new Empleado("12345678", "Bea", "pw1234", Rol.CAJERO));

        assertTrue(gestor.actualizarEmpleado(
                "12345678", new Empleado("12345679", "Beatriz", "", Rol.ALMACENERO)));

        String[] actualizado = csv().leerCSV(csv().rutaDatos("empleado.csv").toString()).get(1);
        assertEquals("12345679", actualizado[0]);
        assertEquals("Beatriz", actualizado[1]);
        assertEquals("ALMACENERO", actualizado[2]);
        assertTrue(PasswordHasher.matches("pw1234", actualizado[3]));
    }

    @Test
    @DisplayName("Actualizar empleado permite establecer una nueva contraseña válida")
    void actualizarEmpleadoCambiaContrasena() {
        Administrador gestor = gestor();
        gestor.anadirEmpleado(new Empleado("12345678", "Bea", "pw1234", Rol.CAJERO));

        assertTrue(gestor.actualizarEmpleado(
                "12345678", new Empleado("12345678", "Bea", "nueva123", Rol.CAJERO)));

        String[] actualizado = csv().leerCSV(csv().rutaDatos("empleado.csv").toString()).get(1);
        assertTrue(PasswordHasher.matches("nueva123", actualizado[3]));
    }

    @Test
    @DisplayName("Restablecer contraseña guarda un hash verificable")
    void restablecerContrasenaGuardaHash() {
        Administrador gestor = gestor();
        gestor.anadirEmpleado(new Empleado("12345678", "Bea", "pw1234", Rol.CAJERO));

        assertTrue(gestor.restablecerContrasenaEmpleado("12345678", "claveNueva"));

        String almacenada = csv().leerCSV(csv().rutaDatos("empleado.csv").toString()).get(1)[3];
        assertTrue(PasswordHasher.isHashed(almacenada));
        assertTrue(PasswordHasher.matches("claveNueva", almacenada));
        assertFalse(PasswordHasher.matches("pw1234", almacenada));
    }

    @Test
    @DisplayName("Actualizar empleado rechaza datos inválidos y duplicados")
    void actualizarEmpleadoRechazaDatosInvalidosODuplicados() {
        Administrador gestor = gestor();
        gestor.anadirEmpleado(new Empleado("12345678", "Bea", "pw1234", Rol.CAJERO));
        gestor.anadirEmpleado(new Empleado("87654321", "Luis", "pw1234", Rol.ALMACENERO));

        assertFalse(gestor.actualizarEmpleado(
                "12345678", new Empleado("12", "Bea", "", Rol.CAJERO)));
        assertFalse(gestor.actualizarEmpleado(
                "12345678", new Empleado("12345678", "Luis", "", Rol.CAJERO)));
        assertFalse(gestor.actualizarEmpleado(
                "NO-EXISTE", new Empleado("12345679", "Beatriz", "", Rol.CAJERO)));
    }

    @Test
    @DisplayName("Actualizar empleado no permite quitar el rol del único administrador")
    void actualizarEmpleadoConservaUltimoAdministrador() {
        Administrador gestor = gestor();
        csv().escribirCSV(csv().rutaDatos("empleado.csv").toString(), List.of(
                new String[]{"ci", "nombre", "rol", "contrasena"},
                new String[]{"12345678", "Admin", "ADMINISTRADOR", "pw1234"}));

        assertFalse(gestor.actualizarEmpleado(
                "12345678", new Empleado("12345678", "Admin", "", Rol.CAJERO)));
    }

    @Test
    @DisplayName("Eliminar un empleado existente devuelve true")
    void eliminarEmpleadoExistenteDevuelveTrue() {
        Administrador gestor = gestor();
        Empleado empleado = new Empleado("12345678", "Bea", "pw1234", Rol.CAJERO);
        gestor.anadirEmpleado(empleado);
        assertTrue(gestor.eliminarEmpleado("12345678"));
    }

    @Test
    @DisplayName("Eliminar un empleado inexistente devuelve false")
    void eliminarEmpleadoInexistenteDevuelveFalse() {
        Administrador gestor = gestor();
        assertFalse(gestor.eliminarEmpleado("NO-EXISTE"));
    }

    @Test
    @DisplayName("Agregar un empleado nulo devuelve false")
    void agregarEmpleadoNuloDevuelveFalse() {
        Administrador gestor = gestor();
        assertFalse(gestor.anadirEmpleado(null));
    }

    @Test
    @DisplayName("Agregar un proveedor devuelve true")
    void agregarProveedorDevuelveTrue() {
        Administrador gestor = gestor();
        Proveedor proveedor = new Proveedor("Proveedor", "PROV-01", 70123456);
        assertTrue(gestor.anadirProveedor(proveedor));
    }

    @Test
    @DisplayName("Generar ID de proveedor devuelve un código único y persistible")
    void generarIdProveedorDevuelveCodigoUnicoYPersistible() {
        Administrador gestor = gestor();
        String id = gestor.generarIdProveedor();

        assertTrue(id.matches("PROV-[0-9A-F]{8}"));
        assertTrue(gestor.anadirProveedor(new Proveedor("Proveedor", id, 70123456)));
        assertFalse(id.equals(gestor.generarIdProveedor()));
    }

    @Test
    @DisplayName("Agregar un proveedor duplicado devuelve false")
    void agregarProveedorDuplicadoDevuelveFalse() {
        Administrador gestor = gestor();
        Proveedor proveedor = new Proveedor("Proveedor", "PROV-01", 70123456);
        gestor.anadirProveedor(proveedor);
        assertFalse(gestor.anadirProveedor(proveedor));
    }

    @Test
    @DisplayName("Eliminar un proveedor existente devuelve true")
    void eliminarProveedorExistenteDevuelveTrue() {
        Administrador gestor = gestor();
        Proveedor proveedor = new Proveedor("Proveedor", "PROV-01", 70123456);
        gestor.anadirProveedor(proveedor);
        assertTrue(gestor.eliminarProveedor("PROV-01"));
    }

    @Test
    @DisplayName("Eliminar un proveedor inexistente devuelve false")
    void eliminarProveedorInexistenteDevuelveFalse() {
        Administrador gestor = gestor();
        assertFalse(gestor.eliminarProveedor("NO-EXISTE"));
    }

    @Test
    @DisplayName("Agregar un producto devuelve true")
    void agregarProductoDevuelveTrue() {
        Administrador gestor = gestor();
        assertTrue(gestor.anadirProducto(producto("P1", 4)));
    }

    @Test
    @DisplayName("Actualizar un producto conserva su stock y modifica sus datos")
    void actualizarProductoConservaStockYModificaDatos() {
        Administrador gestor = gestor();
        gestor.anadirProducto(producto("P1", 4));
        Producto actualizado = new Producto(
                "P1", "Producto actualizado", 12.0, 20.0, "Descripción nueva", 99, "Marca nueva", "Categoría nueva");

        assertTrue(gestor.actualizarProducto(actualizado));
        String[] fila = csv().leerCSV(csv().rutaDatos("inventario.csv").toString()).get(1);
        assertEquals("Producto actualizado", fila[1]);
        assertEquals("12.00", fila[5]);
        assertEquals("20.00", fila[6]);
        assertEquals("4", fila[7]);
    }

    @Test
    @DisplayName("Actualizar un producto rechaza nombre inválido y venta no superior a compra")
    void actualizarProductoRechazaDatosInvalidosSinModificarlo() {
        Administrador gestor = gestor();
        gestor.anadirProducto(producto("P1", 4));
        Producto nombreInvalido = new Producto("P1", "@@@", 10.0, 15.0, "desc", 4, "Marca", "Cat");
        Producto margenInvalido = new Producto("P1", "Producto válido", 10.0, 10.0, "desc", 4, "Marca", "Cat");

        assertFalse(gestor.actualizarProducto(nombreInvalido));
        assertFalse(gestor.actualizarProducto(margenInvalido));
        String[] fila = csv().leerCSV(csv().rutaDatos("inventario.csv").toString()).get(1);
        assertEquals("Producto P1", fila[1]);
        assertEquals("15.00", fila[6]);
    }

    @Test
    @DisplayName("Generar ID de producto devuelve un código único y persistible")
    void generarIdProductoDevuelveCodigoUnicoYPersistible() {
        Administrador gestor = gestor();
        String id = gestor.generarIdProducto();

        assertTrue(id.matches("PROD-[0-9A-F]{8}"));
        assertTrue(gestor.anadirProducto(producto(id, 4)));
        assertFalse(id.equals(gestor.generarIdProducto()));
    }

    @Test
    @DisplayName("Agregar un producto duplicado devuelve false")
    void agregarProductoDuplicadoDevuelveFalse() {
        Administrador gestor = gestor();
        gestor.anadirProducto(producto("P1", 4));
        assertFalse(gestor.anadirProducto(producto("P1", 4)));
    }

    @Test
    @DisplayName("Eliminar un producto existente devuelve true")
    void eliminarProductoExistenteDevuelveTrue() {
        Administrador gestor = gestor();
        gestor.anadirProducto(producto("P1", 4));
        assertTrue(gestor.eliminarProducto("P1"));
    }

    @Test
    @DisplayName("Eliminar un producto inexistente devuelve false")
    void eliminarProductoInexistenteDevuelveFalse() {
        Administrador gestor = gestor();
        assertFalse(gestor.eliminarProducto("NO-EXISTE"));
    }

    @Test
    @DisplayName("Generar pedido para proveedor registrado no lanza excepcion")
    void generarPedidoProveedorRegistradoNoLanzaExcepcion() {
        Administrador gestor = gestor();
        csv().escribirCSV(csv().rutaDatos("proveedores.csv").toString(), List.of(
                new String[]{"idProveedor", "nombreProveedor", "contactoProveedor"},
                new String[]{"PROV-1", "Proveedor", "123"}));
        assertDoesNotThrow(() -> gestor.generarPedidoProveedor("PROV-1", List.of(producto("P1", 3))));
    }

    @Test
    @DisplayName("Generar pedido registra dos filas en el archivo de pedidos")
    void generarPedidoRegistraDosFilasEnPedidosCSV() {
        Administrador gestor = gestor();
        csv().escribirCSV(csv().rutaDatos("proveedores.csv").toString(), List.of(
                new String[]{"idProveedor", "nombreProveedor", "contactoProveedor"},
                new String[]{"PROV-1", "Proveedor", "123"}));
        gestor.generarPedidoProveedor("PROV-1", List.of(producto("P1", 3)));
        assertEquals(2, csv().leerCSV(csv().rutaDatos("pedidos.csv").toString()).size());
    }

    @Test
    @DisplayName("Listar productos proximos a agotarse devuelve uno")
    void listarProductosProximosAAgotarseDevuelveUno() {
        Administrador gestor = gestor();
        gestor.anadirProducto(producto("P1", 3));
        gestor.anadirProducto(producto("P2", 20));
        assertEquals(1, gestor.listarProductosProximosAAgotarse().size());
    }

    @Test
    @DisplayName("Exportar reporte devuelve true")
    void exportarReporteDevuelveTrue() {
        Administrador gestor = gestor();
        gestor.anadirProducto(producto("P1", 3));
        gestor.anadirProducto(producto("P2", 20));
        String salida = directorio.resolve("reporte.csv").toString();
        assertTrue(gestor.exportarReporteExcelOCSV(salida));
    }

    @Test
    @DisplayName("El reporte exportado tiene la cabecera tipo")
    void reporteExportadoTieneCabeceraTipo() {
        Administrador gestor = gestor();
        gestor.anadirProducto(producto("P1", 3));
        gestor.anadirProducto(producto("P2", 20));
        String salida = directorio.resolve("reporte.csv").toString();
        gestor.exportarReporteExcelOCSV(salida);
        assertEquals("tipo", csv().leerCSV(salida).get(0)[0]);
    }

    @Test
    @DisplayName("No se puede eliminar al unico administrador registrado")
    void noSeEliminaAlUltimoAdministrador() {
        csv().escribirCSV(csv().rutaDatos("empleado.csv").toString(), List.of(
                new String[]{"ci", "nombre", "rol", "contrasena"},
                new String[]{"CI-ADM", "Admin", "ADMINISTRADOR", "pw"}));
        assertFalse(gestor().eliminarEmpleado("CI-ADM"));
    }

    @Test
    @DisplayName("Al intentar eliminar al unico administrador el archivo conserva dos filas")
    void intentoEliminarUltimoAdministradorConservaDosFilas() {
        csv().escribirCSV(csv().rutaDatos("empleado.csv").toString(), List.of(
                new String[]{"ci", "nombre", "rol", "contrasena"},
                new String[]{"CI-ADM", "Admin", "ADMINISTRADOR", "pw"}));
        gestor().eliminarEmpleado("CI-ADM");
        assertEquals(2, csv().leerCSV(csv().rutaDatos("empleado.csv").toString()).size());
    }

    @Test
    @DisplayName("Eliminar un administrador cuando queda otro devuelve true")
    void eliminarAdministradorCuandoQuedaOtroDevuelveTrue() {
        csv().escribirCSV(csv().rutaDatos("empleado.csv").toString(), List.of(
                new String[]{"ci", "nombre", "rol", "contrasena"},
                new String[]{"CI-ADM", "Admin", "ADMINISTRADOR", "pw"},
                new String[]{"CI-ADM-2", "Admin Dos", "ADMINISTRADOR", "pw2"}));
        assertTrue(gestor().eliminarEmpleado("CI-ADM"));
    }

    @Test
    @DisplayName("Tras eliminar un administrador queda el otro en el archivo")
    void trasEliminarAdministradorQuedaElOtro() {
        csv().escribirCSV(csv().rutaDatos("empleado.csv").toString(), List.of(
                new String[]{"ci", "nombre", "rol", "contrasena"},
                new String[]{"CI-ADM", "Admin", "ADMINISTRADOR", "pw"},
                new String[]{"CI-ADM-2", "Admin Dos", "ADMINISTRADOR", "pw2"}));
        gestor().eliminarEmpleado("CI-ADM");
        assertEquals("CI-ADM-2", csv().leerCSV(csv().rutaDatos("empleado.csv").toString()).get(1)[0]);
    }

    @Test
    @DisplayName("Agregar producto con precio no finito devuelve false")
    void agregarProductoPrecioNoFinitoDevuelveFalse() {
        Administrador gestor = gestor();
        Producto producto = new Producto("P-NAN", "Producto", Double.NaN, 15.0,
                "desc", 1, "Marca", "Cat");
        assertFalse(gestor.anadirProducto(producto));
    }

    @Test
    @DisplayName("Producto con precio no finito no se persiste en inventario")
    void productoPrecioNoFinitoNoSePersiste() {
        Administrador gestor = gestor();
        Producto producto = new Producto("P-NAN", "Producto", Double.NaN, 15.0,
                "desc", 1, "Marca", "Cat");
        gestor.anadirProducto(producto);
        assertTrue(csv().leerCSV(csv().rutaDatos("inventario.csv").toString()).isEmpty());
    }

    @Test
    @DisplayName("Un pedido invalido no crea un archivo de pedidos")
    void pedidoInvalidoNoPersiste() {
        Administrador gestor = gestor();

        gestor.generarPedidoProveedor("PROV-INEXISTENTE", List.of(producto("P1", 3)));

        assertFalse(csv().existeArchivo(csv().rutaDatos("pedidos.csv").toString()));
    }

    @Test
    @DisplayName("Rechaza un empleado con nombre simbolico")
    public void rechazaEmpleadoConNombreSimbolico() {
        Administrador gestor = gestor();
        Empleado empleado = new Empleado("12345678", NOMBRE_INVALIDO, "pw1234", Rol.CAJERO);
        assertFalse(gestor.anadirEmpleado(empleado));
    }

    @Test
    @DisplayName("Rechaza un empleado con ci simbolica")
    public void rechazaEmpleadoConCiSimbolica() {
        Administrador gestor = gestor();
        Empleado empleado = new Empleado(CI_INVALIDA, "Beatriz", "pw1234", Rol.CAJERO);
        assertFalse(gestor.anadirEmpleado(empleado));
    }

    @Test
    @DisplayName("Rechaza un empleado con contrasena menor a seis caracteres")
    public void rechazaEmpleadoConContrasenaCorta() {
        Administrador gestor = gestor();
        Empleado empleado = new Empleado("12345678", "Beatriz", CONTRASENA_CORTA, Rol.CAJERO);
        assertFalse(gestor.anadirEmpleado(empleado));
    }

    @Test
    @DisplayName("Rechaza un empleado con nombre duplicado aunque la ci sea distinta")
    public void rechazaEmpleadoConNombreDuplicado() {
        Administrador gestor = gestor();
        gestor.anadirEmpleado(new Empleado("12345678", "Beatriz", "pw1234", Rol.CAJERO));
        Empleado duplicado = new Empleado("87654321", "Beatriz", "pw1234", Rol.CAJERO);
        assertFalse(gestor.anadirEmpleado(duplicado));
    }

    @Test
    @DisplayName("Acepta un empleado con nombre acentuado")
    public void aceptaEmpleadoConNombreAcentuado() {
        Administrador gestor = gestor();
        Empleado empleado = new Empleado("12345678", NOMBRE_CON_ACENTOS, "pw1234", Rol.CAJERO);
        assertTrue(gestor.anadirEmpleado(empleado));
    }

    @Test
    @DisplayName("Rechaza un proveedor con nombre simbolico")
    public void rechazaProveedorConNombreSimbolico() {
        Administrador gestor = gestor();
        Proveedor proveedor = new Proveedor(NOMBRE_INVALIDO, "PROV-X", 70123456);
        assertFalse(gestor.anadirProveedor(proveedor));
    }

    @Test
    @DisplayName("Rechaza un proveedor con telefono de menos de siete digitos")
    public void rechazaProveedorConTelefonoCorto() {
        Administrador gestor = gestor();
        Proveedor proveedor = new Proveedor("Proveedor Válido", "PROV-X", 123);
        assertFalse(gestor.anadirProveedor(proveedor));
    }

    @Test
    @DisplayName("Acepta un proveedor con telefono de siete digitos")
    public void aceptaProveedorConTelefonoValido() {
        Administrador gestor = gestor();
        Proveedor proveedor = new Proveedor("Proveedor Válido", "PROV-X", 70123456);
        assertTrue(gestor.anadirProveedor(proveedor));
    }

    @Test
    @DisplayName("Rechaza un proveedor con nombre de menos de tres letras")
    public void rechazaProveedorConNombreCorto() {
        Administrador gestor = gestor();
        Proveedor proveedor = new Proveedor("AB", "PROV-X", 70123456);
        assertFalse(gestor.anadirProveedor(proveedor));
    }

    @Test
    @DisplayName("Rechaza un producto con nombre simbolico")
    public void rechazaProductoConNombreSimbolico() {
        Administrador gestor = gestor();
        Producto producto = new Producto("P-X", NOMBRE_INVALIDO, 10.0, 15.0,
                "desc", 1, "Marca", "Cat");
        assertFalse(gestor.anadirProducto(producto));
    }

    @Test
    @DisplayName("Rechaza un producto con marca vacia")
    public void rechazaProductoConMarcaVacia() {
        Administrador gestor = gestor();
        Producto producto = new Producto("P-X", "Producto Válido", 10.0, 15.0,
                "desc", 1, "", "Cat");
        assertFalse(gestor.anadirProducto(producto));
    }

    @Test
    @DisplayName("Rechaza un producto con categoria vacia")
    public void rechazaProductoConCategoriaVacia() {
        Administrador gestor = gestor();
        Producto producto = new Producto("P-X", "Producto Válido", 10.0, 15.0,
                "desc", 1, "Marca", "");
        assertFalse(gestor.anadirProducto(producto));
    }

    @Test
    @DisplayName("Rechaza un producto con precio de venta menor al de compra")
    public void rechazaProductoConPrecioVentaMenorAlCosto() {
        Administrador gestor = gestor();
        Producto producto = new Producto("P-X", "Producto Válido", 100.0, 90.0,
                "desc", 1, "Marca", "Cat");
        assertFalse(gestor.anadirProducto(producto));
    }

    @Test
    @DisplayName("Rechaza un producto con precio de compra cero")
    public void rechazaProductoConPrecioCompraCero() {
        Administrador gestor = gestor();
        Producto producto = new Producto("P-X", "Producto Válido", 0.0, 15.0,
                "desc", 1, "Marca", "Cat");
        assertFalse(gestor.anadirProducto(producto));
    }

    @Test
    @DisplayName("Rechaza un producto con precio de venta cero")
    public void rechazaProductoConPrecioVentaCero() {
        Administrador gestor = gestor();
        Producto producto = new Producto("P-X", "Producto Válido", 10.0, 0.0,
                "desc", 1, "Marca", "Cat");
        assertFalse(gestor.anadirProducto(producto));
    }

    @Test
    @DisplayName("Rechaza un producto con precio de venta igual al de compra")
    public void rechazaProductoConPrecioVentaIgualAlCosto() {
        Administrador gestor = gestor();
        Producto producto = new Producto("P-X", "Producto Válido", 10.0, 10.0,
                "desc", 1, "Marca", "Cat");
        assertFalse(gestor.anadirProducto(producto));
    }

    @Test
    @DisplayName("Rechaza un empleado con CI de siete dígitos")
    public void rechazaEmpleadoConCiMenorAlMinimo() {
        Administrador gestor = gestor();
        Empleado empleado = new Empleado("1234567", "Beatriz", "pw1234", Rol.CAJERO);
        assertFalse(gestor.anadirEmpleado(empleado));
    }

    @Test
    @DisplayName("Rechaza un empleado con CI de diez dígitos")
    public void rechazaEmpleadoConCiMayorAlMaximo() {
        Administrador gestor = gestor();
        Empleado empleado = new Empleado("1234567890", "Beatriz", "pw1234", Rol.CAJERO);
        assertFalse(gestor.anadirEmpleado(empleado));
    }

    @Test
    @DisplayName("Rechaza un empleado con CI no numerica")
    public void rechazaEmpleadoConCiNoNumerica() {
        Administrador gestor = gestor();
        Empleado empleado = new Empleado("ABC1234", "Beatriz", "pw1234", Rol.CAJERO);
        assertFalse(gestor.anadirEmpleado(empleado));
    }

    @Test
    @DisplayName("Rechaza un empleado con codigo ADM-001")
    public void rechazaEmpleadoConCodigoAdm001() {
        Administrador gestor = gestor();
        Empleado empleado = new Empleado("ADM-001", "Beatriz", "pw1234", Rol.CAJERO);
        assertFalse(gestor.anadirEmpleado(empleado));
    }

    @Test
    @DisplayName("Acepta un empleado con CI de ocho dígitos")
    public void aceptaEmpleadoConCiMinima() {
        Administrador gestor = gestor();
        Empleado empleado = new Empleado("12345678", "Beatriz", "pw1234", Rol.CAJERO);
        assertTrue(gestor.anadirEmpleado(empleado));
    }

    @Test
    @DisplayName("Acepta un empleado con CI de nueve dígitos")
    public void aceptaEmpleadoConCiMaxima() {
        Administrador gestor = gestor();
        Empleado empleado = new Empleado("123456789", "Beatriz", "pw1234", Rol.CAJERO);
        assertTrue(gestor.anadirEmpleado(empleado));
    }

    @Test
    @DisplayName("Empleado invalido por CI no se persiste en empleados")
    public void empleadoConCiInvalidaNoSePersiste() {
        Administrador gestor = gestor();
        gestor.anadirEmpleado(new Empleado("1234567", "Beatriz", "pw1234", Rol.CAJERO));
        assertFalse(csv().existeArchivo(csv().rutaDatos("empleado.csv").toString()));
    }
}
