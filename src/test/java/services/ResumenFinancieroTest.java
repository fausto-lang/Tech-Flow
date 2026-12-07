package services;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@DisplayName("Resumen financiero del panel")
class ResumenFinancieroTest {

    private static final LocalDate DIA = LocalDate.of(2026, 5, 10);
    private static final LocalDateTime APERTURA = DIA.atTime(8, 0);

    private static final String[] CABECERA_VENTAS = {"idVenta", "idOrden", "estado", "ciCliente",
            "nombreCliente", "idProducto", "nombreProducto", "cantidad", "precioUnitario",
            "total", "fechaVenta", "ciEmpleado", "idCliente", "telefonoCliente", "idGarantia"};
    private static final String[] CABECERA_MOVIMIENTOS = {"idMovimiento", "ciVendedor", "tipo",
            "idOrden", "totalVenta", "montoRecibido", "vuelto", "variacionFondo",
            "ciAdministrador", "fecha"};

    @TempDir
    Path directorio;

    private MotorCSV csv() {
        return new MotorCSV(directorio);
    }

    private ResumenFinanciero resumen() {
        return new ResumenFinanciero(csv());
    }

    private String[] venta(String idVenta, String idOrden, String estado,
                           String total, LocalDateTime fecha) {
        return new String[]{idVenta, idOrden, estado, "CI-CLI", "Cliente", "P1", "Producto",
                "1", "10.00", total, fecha.toString(), "CI-VEN", "CLI-1", "70000000", "GAR-1"};
    }

    private String[] movimiento(String id, String tipo, String variacion, LocalDateTime fecha) {
        return new String[]{id, "CI-VEN", tipo, "", "", "", "", variacion, "CI-ADM", fecha.toString()};
    }

    private void escribirVentas(String[]... filas) {
        List<String[]> datos = new java.util.ArrayList<>();
        datos.add(CABECERA_VENTAS.clone());
        datos.addAll(List.of(filas));
        assertTrue(csv().escribirCSV(csv().rutaDatos("ventas.csv").toString(), datos, false));
    }

    private void escribirMovimientos(String[]... filas) {
        List<String[]> datos = new java.util.ArrayList<>();
        datos.add(CABECERA_MOVIMIENTOS.clone());
        datos.addAll(List.of(filas));
        assertTrue(csv().escribirCSV(csv().rutaDatos("movimientos_caja.csv").toString(), datos, false));
    }

    private void escribirCaja(String estado, String apertura, String cierre, String saldoInicial) {
        List<String[]> datos = new java.util.ArrayList<>();
        datos.add(new String[]{"estado", "fechaApertura", "fechaCierre", "ciEmpleado", "saldoInicial"});
        datos.add(new String[]{estado, apertura, cierre, "CI-ADM", saldoInicial});
        assertTrue(csv().escribirCSV(csv().rutaDatos("caja.csv").toString(), datos, false));
    }

    @Test
    @DisplayName("Suma solo las ventas confirmadas del día y cuenta órdenes distintas")
    void sumaVentasConfirmadasDelDia() {
        escribirVentas(
                venta("V1", "ORD-1", "CONFIRMADA", "100.00", DIA.atTime(9, 0)),
                venta("V2", "ORD-1", "CONFIRMADA", "50.00", DIA.atTime(9, 5)),
                venta("V3", "ORD-2", "CONFIRMADA", "30.00", DIA.atTime(10, 0)),
                venta("V4", "ORD-3", "PROFORMA", "999.00", DIA.atTime(10, 30)),
                venta("V5", "ORD-4", "ANULADA", "888.00", DIA.atTime(11, 0)),
                venta("V6", "ORD-5", "CONFIRMADA", "777.00", DIA.minusDays(1).atTime(12, 0)));

        ResumenFinanciero.VentasDelDia resumen = resumen().ventasDelDia(DIA);

        assertEquals(DIA, resumen.fecha());
        assertEquals(new BigDecimal("180.00"), resumen.total());
        assertEquals(2, resumen.cantidadVentas());
        assertEquals(3, resumen.lineas());
        assertEquals(3, resumen.filas().size());
    }

    @Test
    @DisplayName("El efectivo ignora transferencias internas y no duplica las ventas")
    void efectivoDisponibleEvitaDobleConteo() {
        escribirCaja("ABIERTA", APERTURA.toString(), "", "100.00");
        escribirVentas(
                venta("V1", "ORD-1", "CONFIRMADA", "50.00", DIA.atTime(9, 0)),
                venta("V2", "ORD-2", "CONFIRMADA", "30.00", DIA.atTime(10, 0)),
                venta("V3", "ORD-3", "ANULADA", "999.00", DIA.atTime(10, 30)));
        escribirMovimientos(
                movimiento("M1", "ASIGNACION_FONDO", "20.00", DIA.atTime(8, 30)),
                movimiento("M2", "REPOSICION_FONDO", "10.00", DIA.atTime(9, 30)),
                movimiento("M3", "RETIRO_FONDO", "-15.00", DIA.atTime(10, 30)),
                movimiento("M4", "VENTA", "50.00", DIA.atTime(9, 0)),
                movimiento("M5", "INGRESO_CAJA", "12.00", DIA.atTime(10, 45)),
                movimiento("M6", "EGRESO_CAJA", "-5.00", DIA.atTime(11, 0)),
                movimiento("M7", "AJUSTE_CAJA", "-2.00", DIA.atTime(11, 15)));

        ResumenFinanciero.CajaDisponible caja = resumen().cajaDisponible();

        assertTrue(caja.abierta());
        assertTrue(caja.saldoInicialRegistrado());
        assertEquals(new BigDecimal("100.00"), caja.saldoInicial());
        assertEquals(new BigDecimal("12.00"), caja.otrosIngresos());
        assertEquals(new BigDecimal("7.00"), caja.egresos());
        assertEquals(new BigDecimal("80.00"), caja.ventasEfectivo());
        assertEquals(new BigDecimal("185.00"), caja.disponible());
    }

    @Test
    @DisplayName("Sin saldo inicial registrado el disponible queda desconocido")
    void noEstimaSaldoInicialConDatosLegacy() {
        List<String[]> caja = new java.util.ArrayList<>();
        caja.add(new String[]{"estado", "fechaApertura", "fechaCierre", "ciEmpleado"});
        caja.add(new String[]{"ABIERTA", APERTURA.toString(), "", "CI-ADM"});
        assertTrue(csv().escribirCSV(csv().rutaDatos("caja.csv").toString(), caja, false));

        escribirVentas(venta("V1", "ORD-1", "CONFIRMADA", "30.00", DIA.atTime(10, 0)));
        escribirMovimientos(
                movimiento("M0", "ASIGNACION_FONDO", "200.00", APERTURA.minusDays(1).withHour(10)),
                movimiento("M1", "RETIRO_FONDO", "-50.00", APERTURA.minusDays(1).withHour(12)),
                movimiento("M2", "REPOSICION_FONDO", "20.00", DIA.atTime(9, 0)));

        ResumenFinanciero.CajaDisponible cajaDisponible = resumen().cajaDisponible();

        assertFalse(cajaDisponible.saldoInicialRegistrado());
        assertNull(cajaDisponible.saldoInicial());
        assertEquals(BigDecimal.ZERO.setScale(2), cajaDisponible.otrosIngresos());
        assertEquals(new BigDecimal("30.00"), cajaDisponible.ventasEfectivo());
        assertNull(cajaDisponible.disponible());
    }

    @Test
    @DisplayName("Una caja cerrada ignora ventas y movimientos posteriores al cierre")
    void cajaCerradaRespetaElCierre() {
        LocalDateTime cierre = DIA.atTime(12, 0);
        escribirCaja("CERRADA", APERTURA.toString(), cierre.toString(), "50.00");
        escribirVentas(
                venta("V1", "ORD-1", "CONFIRMADA", "40.00", DIA.atTime(11, 0)),
                venta("V2", "ORD-2", "CONFIRMADA", "999.00", DIA.atTime(13, 0)));
        escribirMovimientos(
                movimiento("M1", "RETIRO_FONDO", "-10.00", DIA.atTime(11, 30)),
                movimiento("M2", "REPOSICION_FONDO", "500.00", DIA.atTime(13, 30)),
                movimiento("M3", "EGRESO_CAJA", "-10.00", DIA.atTime(11, 45)));

        ResumenFinanciero.CajaDisponible caja = resumen().cajaDisponible();

        assertFalse(caja.abierta());
        assertEquals(cierre, caja.fechaCierre());
        assertEquals(new BigDecimal("40.00"), caja.ventasEfectivo());
        assertEquals(new BigDecimal("10.00"), caja.egresos());
        assertEquals(new BigDecimal("80.00"), caja.disponible());
    }

    @Test
    @DisplayName("Si existe medioPago, solo el efectivo entra en la caja")
    void respetaMedioPagoCuandoExiste() {
        String[] cabecera = java.util.Arrays.copyOf(CABECERA_VENTAS, CABECERA_VENTAS.length + 1);
        cabecera[CABECERA_VENTAS.length] = "medioPago";
        String[] efectivo = java.util.Arrays.copyOf(
                venta("V1", "ORD-1", "CONFIRMADA", "10.00", DIA.atTime(9, 0)), 16);
        efectivo[15] = "EFECTIVO";
        String[] tarjeta = java.util.Arrays.copyOf(
                venta("V2", "ORD-2", "CONFIRMADA", "20.00", DIA.atTime(9, 30)), 16);
        tarjeta[15] = "TARJETA";
        String[] sinMedio = java.util.Arrays.copyOf(
                venta("V3", "ORD-3", "CONFIRMADA", "5.00", DIA.atTime(10, 0)), 16);
        sinMedio[15] = "";

        List<String[]> datos = new java.util.ArrayList<>();
        datos.add(cabecera);
        datos.add(efectivo);
        datos.add(tarjeta);
        datos.add(sinMedio);
        assertTrue(csv().escribirCSV(csv().rutaDatos("ventas.csv").toString(), datos, false));
        escribirCaja("ABIERTA", APERTURA.toString(), "", "0.00");

        ResumenFinanciero.VentasDelDia ventas = resumen().ventasDelDia(DIA);
        ResumenFinanciero.CajaDisponible caja = resumen().cajaDisponible();

        assertEquals(new BigDecimal("35.00"), ventas.total());
        assertEquals(3, ventas.cantidadVentas());
        assertEquals(new BigDecimal("15.00"), caja.ventasEfectivo());
        assertEquals(new BigDecimal("15.00"), caja.disponible());
    }

    @Test
    @DisplayName("Sin archivos no presenta un saldo de caja inventado")
    void sinArchivosNoInventaSaldo() {
        ResumenFinanciero resumen = resumen();

        ResumenFinanciero.VentasDelDia ventas = resumen.ventasDelDia(DIA);
        ResumenFinanciero.CajaDisponible caja = resumen.cajaDisponible();

        assertNotNull(ventas);
        assertEquals(BigDecimal.ZERO.setScale(2), ventas.total());
        assertEquals(0, ventas.cantidadVentas());
        assertFalse(caja.abierta());
        assertNull(caja.disponible());
    }
}
