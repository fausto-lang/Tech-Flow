package services;

import config.ArchivosCSV;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Fuente única de verdad para los indicadores financieros del panel.
 *
 * <p>No modifica archivos: se limita a leer {@code ventas.csv}, {@code caja.csv}
 * y {@code movimientos_caja.csv}. Las ventas del día y el efectivo vendido se
 * toman de {@code ventas.csv} (solo filas {@code CONFIRMADA}). El efectivo
 * disponible se calcula con el saldo de apertura, las ventas en efectivo del
 * período y los ingresos/egresos explícitos de caja. Los movimientos {@code VENTA}
 * se excluyen porque su importe ya se cuenta desde {@code ventas.csv}. Las
 * asignaciones, reposiciones y retiros de fondos de cajero son transferencias
 * internas y no cambian el efectivo total de la tienda.</p>
 *
 * <p>Si no hay saldo de apertura registrado, el efectivo disponible es
 * desconocido. El historial de fondos por cajero no permite reconstruir el
 * saldo físico total; el panel solicita un conteo al abrir la caja.</p>
 */
public final class ResumenFinanciero {

    private static final BigDecimal CERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private static final Set<String> MOVIMIENTOS_DERIVADOS_DE_VENTA = Set.of("VENTA");
    private static final Set<String> TRANSFERENCIAS_FONDO_CAJERO = Set.of(
            "ASIGNACION_FONDO", "REPOSICION_FONDO", "RETIRO_FONDO");

    private final MotorCSV motorCSV;

    public ResumenFinanciero(MotorCSV motorCSV) {
        this.motorCSV = motorCSV;
    }

    /**
     * Calcula las ventas confirmadas de un día.
     *
     * <p>Una venta puede ocupar varias filas (una por producto). El total suma
     * todas las líneas, pero {@code cantidadVentas} cuenta órdenes distintas,
     * no filas.</p>
     */
    public VentasDelDia ventasDelDia(LocalDate dia) {
        LocalDate fecha = dia == null ? LocalDate.now() : dia;
        List<String[]> filas = leer(ArchivosCSV.VENTAS);
        Map<String, Integer> columnas = columnas(filas);
        List<String[]> delDia = new ArrayList<>();
        Set<String> ordenes = new HashSet<>();
        BigDecimal total = CERO;

        for (int i = 1; i < filas.size(); i++) {
            String[] fila = filas.get(i);
            if (!esVentaConfirmada(fila, columnas)) {
                continue;
            }
            LocalDateTime fechaVenta = leerFecha(
                    texto(fila, columna(columnas, "fechaVenta", 10)), false);
            if (fechaVenta == null || !fechaVenta.toLocalDate().equals(fecha)) {
                continue;
            }
            BigDecimal importe = leerMonto(texto(fila, columna(columnas, "total", 9)));
            if (importe == null) {
                continue;
            }

            total = total.add(importe);
            String referencia = texto(fila, columna(columnas, "idOrden", 1)).trim();
            if (referencia.isEmpty()) {
                referencia = texto(fila, columna(columnas, "idVenta", 0)).trim();
            }
            ordenes.add(referencia.isEmpty()
                    ? "fila-" + i
                    : referencia.toUpperCase(Locale.ROOT));
            delDia.add(fila.clone());
        }

        return new VentasDelDia(fecha, money(total), ordenes.size(), delDia.size(), delDia);
    }

    /**
     * Calcula el efectivo disponible en caja para la sesión registrada.
     *
     * <p>Fórmula: saldo inicial + ventas en efectivo + ingresos de caja
     * − egresos. Las transferencias entre caja y fondos de cajero no cambian
     * el total consolidado. Los movimientos de venta no se suman de nuevo porque
     * las ventas ya se leen de {@code ventas.csv}, lo que además hace que una
     * venta anulada deje de contar automáticamente.</p>
     */
    public CajaDisponible cajaDisponible() {
        EstadoCaja estado = leerEstadoCaja();
        BigDecimal saldoInicial = estado.saldoInicialRegistrado()
                ? estado.saldoInicial() : null;

        BigDecimal[] movimientos = sumarMovimientos(estado.apertura(), estado.cierre());
        BigDecimal ventas = ventasEnEfectivo(estado.apertura(), estado.cierre());
        BigDecimal disponible = saldoInicial == null ? null : saldoInicial
                .add(movimientos[0])
                .subtract(movimientos[1])
                .add(ventas);

        return new CajaDisponible(
                estado.abierta(),
                saldoInicial == null ? null : money(saldoInicial),
                estado.saldoInicialRegistrado(),
                money(movimientos[0]),
                money(movimientos[1]),
                money(ventas),
                disponible == null ? null : money(disponible),
                estado.apertura(),
                estado.cierre());
    }

    /** @return total de ventas confirmadas en efectivo dentro del período. */
    private BigDecimal ventasEnEfectivo(LocalDateTime desde, LocalDateTime hasta) {
        List<String[]> filas = leer(ArchivosCSV.VENTAS);
        Map<String, Integer> columnas = columnas(filas);
        BigDecimal total = CERO;
        for (int i = 1; i < filas.size(); i++) {
            String[] fila = filas.get(i);
            if (!esVentaEnEfectivo(fila, columnas)) {
                continue;
            }
            LocalDateTime fecha = leerFecha(
                    texto(fila, columna(columnas, "fechaVenta", 10)), false);
            if (fecha == null || !enPeriodo(fecha, desde, hasta)) {
                continue;
            }
            BigDecimal importe = leerMonto(texto(fila, columna(columnas, "total", 9)));
            if (importe != null) {
                total = total.add(importe);
            }
        }
        return total;
    }

    /** Suma ingresos y egresos explícitos; el fondo individual se trata como transferencia interna. */
    private BigDecimal[] sumarMovimientos(LocalDateTime desde, LocalDateTime hasta) {
        BigDecimal ingresos = CERO;
        BigDecimal egresos = CERO;
        List<String[]> movimientos = leer(ArchivosCSV.MOVIMIENTOS_CAJA);
        Map<String, Integer> columnas = columnas(movimientos);
        for (int i = 1; i < movimientos.size(); i++) {
            String[] fila = movimientos.get(i);
            String tipo = texto(fila, columna(columnas, "tipo", 2))
                    .trim().toUpperCase(Locale.ROOT);
            if (MOVIMIENTOS_DERIVADOS_DE_VENTA.contains(tipo)
                    || TRANSFERENCIAS_FONDO_CAJERO.contains(tipo)) {
                continue;
            }
            LocalDateTime fecha = leerFecha(
                    texto(fila, columna(columnas, "fecha", 9)), false);
            if (fecha == null) {
                if (!enPeriodo(null, desde, hasta)) {
                    continue;
                }
            } else if (!enPeriodo(fecha, desde, hasta)) {
                continue;
            }
            BigDecimal variacion = leerMonto(
                    texto(fila, columna(columnas, "variacionFondo", 7)));
            if (variacion == null) {
                continue;
            }
            switch (tipo) {
                case "INGRESO_CAJA" -> ingresos = ingresos.add(variacion.abs());
                case "EGRESO_CAJA", "GASTO_CAJA" -> egresos = egresos.add(variacion.abs());
                case "AJUSTE_CAJA" -> {
                    if (variacion.signum() >= 0) {
                        ingresos = ingresos.add(variacion);
                    } else {
                        egresos = egresos.add(variacion.abs());
                    }
                }
                default -> throw new IllegalStateException(
                        "Tipo de movimiento de caja no reconocido: " + tipo);
            }
        }
        return new BigDecimal[]{ingresos, egresos};
    }

    private EstadoCaja leerEstadoCaja() {
        List<String[]> filas = leer(ArchivosCSV.CAJA);
        if (filas.size() < 2 || filas.get(1).length == 0) {
            return new EstadoCaja(false, null, null, CERO, false);
        }
        Map<String, Integer> columnas = columnas(filas);
        String[] fila = filas.get(1);
        boolean abierta = "ABIERTA".equalsIgnoreCase(texto(fila, 0).trim());
        LocalDateTime apertura = leerFecha(
                texto(fila, columna(columnas, "fechaApertura", 1)), false);
        LocalDateTime cierre = leerFecha(
                texto(fila, columna(columnas, "fechaCierre", 2)), true);
        if (abierta) {
            cierre = null;
        }
        String saldoTexto = texto(fila, columna(columnas, "saldoInicial", 4));
        BigDecimal saldo = leerMonto(saldoTexto);
        boolean registrado = !saldoTexto.trim().isEmpty() && saldo != null;
        return new EstadoCaja(abierta, apertura, cierre,
                saldo == null ? CERO : saldo, registrado);
    }

    private boolean esVentaConfirmada(String[] fila, Map<String, Integer> columnas) {
        return "CONFIRMADA".equalsIgnoreCase(
                texto(fila, columna(columnas, "estado", 2)).trim());
    }

    private boolean esVentaEnEfectivo(String[] fila, Map<String, Integer> columnas) {
        if (!esVentaConfirmada(fila, columnas)) {
            return false;
        }
        int colMedio = columna(columnas, "medioPago",
                columna(columnas, "metodoPago",
                        columna(columnas, "medio_pago", -1)));
        if (colMedio < 0 || colMedio >= fila.length) {
            // El esquema actual no registra medio de pago: toda venta es efectivo.
            return true;
        }
        String medio = fila[colMedio] == null
                ? "" : fila[colMedio].trim().toUpperCase(Locale.ROOT);
        return medio.isEmpty()
                || medio.contains("EFECTIVO")
                || medio.equals("CASH")
                || medio.equals("CONTADO");
    }

    private boolean enPeriodo(LocalDateTime fecha, LocalDateTime desde, LocalDateTime hasta) {
        if (fecha == null) {
            return desde == null && hasta == null;
        }
        return (desde == null || !fecha.isBefore(desde))
                && (hasta == null || !fecha.isAfter(hasta));
    }

    private List<String[]> leer(String archivo) {
        return motorCSV.leerCSV(motorCSV.rutaDatos(archivo).toString());
    }

    private Map<String, Integer> columnas(List<String[]> filas) {
        Map<String, Integer> mapa = new HashMap<>();
        if (filas.isEmpty()) {
            return mapa;
        }
        String[] cabecera = filas.get(0);
        for (int i = 0; i < cabecera.length; i++) {
            if (cabecera[i] != null && !cabecera[i].isBlank()) {
                mapa.put(cabecera[i].trim().toLowerCase(Locale.ROOT), i);
            }
        }
        return mapa;
    }

    private int columna(Map<String, Integer> columnas, String nombre, int porDefecto) {
        Integer indice = columnas.get(nombre.toLowerCase(Locale.ROOT));
        return indice == null ? porDefecto : indice;
    }

    private String texto(String[] fila, int indice) {
        return indice >= 0 && indice < fila.length && fila[indice] != null
                ? fila[indice] : "";
    }

    private BigDecimal leerMonto(String valor) {
        if (valor == null) {
            return null;
        }
        String limpio = valor.trim().replace("$", "").replace(" ", "");
        if (limpio.isEmpty()) {
            return null;
        }
        if (limpio.contains(",") && !limpio.contains(".")) {
            limpio = limpio.replace(',', '.');
        }
        try {
            return new BigDecimal(limpio);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private LocalDateTime leerFecha(String valor, boolean finDelDia) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String fecha = valor.trim();
        try {
            return LocalDateTime.parse(fecha);
        } catch (DateTimeParseException e) {
            try {
                LocalDate dia = LocalDate.parse(fecha);
                return finDelDia ? dia.atTime(LocalTime.MAX) : dia.atStartOfDay();
            } catch (DateTimeParseException ignorada) {
                if (fecha.length() >= 10) {
                    try {
                        LocalDate dia = LocalDate.parse(fecha.substring(0, 10));
                        return finDelDia ? dia.atTime(LocalTime.MAX) : dia.atStartOfDay();
                    } catch (DateTimeParseException sinFormato) {
                        return null;
                    }
                }
                return null;
            }
        }
    }

    private BigDecimal money(BigDecimal valor) {
        return valor == null ? CERO : valor.setScale(2, RoundingMode.HALF_UP);
    }

    /** Resumen de ventas de un día concreto. */
    public record VentasDelDia(LocalDate fecha, BigDecimal total, int cantidadVentas,
                               int lineas, List<String[]> filas) {

        public VentasDelDia {
            filas = List.copyOf(filas);
        }

        public static VentasDelDia vacio(LocalDate fecha) {
            return new VentasDelDia(fecha == null ? LocalDate.now() : fecha,
                    CERO, 0, 0, List.of());
        }
    }

    /** Estado y composición del efectivo disponible. */
    public record CajaDisponible(boolean abierta, BigDecimal saldoInicial,
                                 boolean saldoInicialRegistrado, BigDecimal otrosIngresos,
                                 BigDecimal egresos, BigDecimal ventasEfectivo,
                                 BigDecimal disponible, LocalDateTime fechaApertura,
                                 LocalDateTime fechaCierre) {

        public static CajaDisponible vacio() {
            return new CajaDisponible(false, null, false, CERO, CERO, CERO,
                    null, null, null);
        }
    }

    private record EstadoCaja(boolean abierta, LocalDateTime apertura,
                              LocalDateTime cierre, BigDecimal saldoInicial,
                              boolean saldoInicialRegistrado) {
    }
}
