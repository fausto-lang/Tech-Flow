package services;

import config.ArchivosCSV;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Registra los pagos y movimientos del fondo de cambio individual por vendedor. */
public final class CajaVendedor {

    private static final String[] CABECERA = {"idMovimiento", "ciVendedor", "tipo", "idOrden",
            "totalVenta", "montoRecibido", "vuelto", "variacionFondo", "ciAdministrador", "fecha"};
    private static final Object BLOQUEO = new Object();

    private final MotorCSV motorCSV;

    public CajaVendedor(MotorCSV motorCSV) {
        this.motorCSV = motorCSV;
    }

    public BigDecimal saldoFondoCambio(String ciVendedor) {
        synchronized (BLOQUEO) {
            return saldoFondoCambio(leerMovimientos(), ciVendedor);
        }
    }

    public List<String[]> movimientosVendedor(String ciVendedor) {
        synchronized (BLOQUEO) {
            List<String[]> resultado = new ArrayList<>();
            List<String[]> movimientos = leerMovimientos();
            for (int i = 1; i < movimientos.size(); i++) {
                String[] fila = movimientos.get(i);
                if (fila.length > 1 && fila[1].equals(ciVendedor)) {
                    resultado.add(fila.clone());
                }
            }
            return resultado;
        }
    }

    public boolean tieneAsignacionInicial(String ciVendedor) {
        synchronized (BLOQUEO) {
            List<String[]> movimientos = leerMovimientos();
            for (int i = 1; i < movimientos.size(); i++) {
                String[] fila = movimientos.get(i);
                if (fila.length > 2 && fila[1].equals(ciVendedor)
                        && fila[2].equals("ASIGNACION_FONDO")) {
                    return true;
                }
            }
            return false;
        }
    }

    public boolean tieneVentaRegistrada(String idOrden) {
        synchronized (BLOQUEO) {
            return tieneVentaRegistrada(leerMovimientos(), idOrden);
        }
    }

    public boolean registrarAsignacion(String ciAdministrador, String ciVendedor, BigDecimal monto) {
        return registrarMovimientoFondo(ciAdministrador, ciVendedor, monto, "ASIGNACION_FONDO", true);
    }

    public boolean registrarReposicion(String ciAdministrador, String ciVendedor, BigDecimal monto) {
        return registrarMovimientoFondo(ciAdministrador, ciVendedor, monto, "REPOSICION_FONDO", false);
    }

    public boolean registrarRetiro(String ciAdministrador, String ciVendedor, BigDecimal monto) {
        return registrarMovimientoFondo(ciAdministrador, ciVendedor, monto, "RETIRO_FONDO", false);
    }

    public boolean registrarVenta(String ciVendedor, String idOrden, BigDecimal total, BigDecimal recibido) {
        BigDecimal totalMoneda = normalizarMonto(total);
        BigDecimal recibidoMoneda = normalizarMonto(recibido);
        if (vacio(ciVendedor) || vacio(idOrden) || totalMoneda == null || recibidoMoneda == null
                || totalMoneda.signum() <= 0 || recibidoMoneda.compareTo(totalMoneda) < 0) {
            return false;
        }
        BigDecimal vuelto = recibidoMoneda.subtract(totalMoneda);
        synchronized (BLOQUEO) {
            List<String[]> movimientos = leerMovimientos();
            if (tieneVentaRegistrada(movimientos, idOrden)
                    || vuelto.compareTo(saldoFondoCambio(movimientos, ciVendedor)) > 0) {
                return false;
            }
            movimientos.add(new String[]{generarIdMovimiento(), ciVendedor, "VENTA", idOrden,
                    totalMoneda.toPlainString(), recibidoMoneda.toPlainString(), vuelto.toPlainString(),
                    vuelto.negate().toPlainString(), "", LocalDateTime.now().toString()});
            return guardarMovimientos(movimientos);
        }
    }

    public static BigDecimal normalizarMonto(BigDecimal monto) {
        if (monto == null || monto.signum() < 0) {
            return null;
        }
        try {
            return monto.setScale(2, RoundingMode.UNNECESSARY);
        } catch (ArithmeticException e) {
            return null;
        }
    }

    private boolean registrarMovimientoFondo(String ciAdministrador, String ciVendedor,
                                               BigDecimal monto, String tipo, boolean asignacionInicial) {
        BigDecimal montoMoneda = normalizarMonto(monto);
        if (vacio(ciAdministrador) || vacio(ciVendedor) || montoMoneda == null
                || montoMoneda.signum() <= 0) {
            return false;
        }
        synchronized (BLOQUEO) {
            List<String[]> movimientos = leerMovimientos();
            BigDecimal saldo = saldoFondoCambio(movimientos, ciVendedor);
            boolean asignacionRegistrada = tieneAsignacion(movimientos, ciVendedor);
            if ((asignacionInicial && asignacionRegistrada)
                    || (!asignacionInicial && !asignacionRegistrada)
                    || (tipo.equals("RETIRO_FONDO") && montoMoneda.compareTo(saldo) > 0)) {
                return false;
            }
            BigDecimal variacion = tipo.equals("RETIRO_FONDO") ? montoMoneda.negate() : montoMoneda;
            movimientos.add(new String[]{generarIdMovimiento(), ciVendedor, tipo, "",
                    "", "", "", variacion.toPlainString(), ciAdministrador, LocalDateTime.now().toString()});
            return guardarMovimientos(movimientos);
        }
    }

    private List<String[]> leerMovimientos() {
        Path ruta = motorCSV.rutaDatos(ArchivosCSV.MOVIMIENTOS_CAJA);
        List<String[]> filas = motorCSV.leerCSV(ruta.toString());
        if (filas.isEmpty()) {
            if (Files.exists(ruta)) {
                try {
                    if (Files.size(ruta) > 0) {
                        throw new IllegalStateException("No se pudo leer el archivo de movimientos de caja.");
                    }
                } catch (IOException e) {
                    throw new IllegalStateException("No se pudo consultar el archivo de movimientos de caja.", e);
                }
            }
            filas.add(CABECERA.clone());
        } else if (!java.util.Arrays.equals(filas.get(0), CABECERA)) {
            throw new IllegalStateException("El archivo de movimientos de caja tiene una cabecera inválida.");
        }
        for (int i = 1; i < filas.size(); i++) {
            if (filas.get(i).length < CABECERA.length) {
                throw new IllegalStateException("Hay un movimiento de caja incompleto.");
            }
        }
        return filas;
    }

    private boolean guardarMovimientos(List<String[]> filas) {
        return motorCSV.escribirCSV(motorCSV.rutaDatos(ArchivosCSV.MOVIMIENTOS_CAJA).toString(), filas, false);
    }

    private BigDecimal saldoFondoCambio(List<String[]> movimientos, String ciVendedor) {
        BigDecimal saldo = BigDecimal.ZERO.setScale(2);
        for (int i = 1; i < movimientos.size(); i++) {
            String[] fila = movimientos.get(i);
            if (fila.length > 7 && fila[1].equals(ciVendedor)) {
                try {
                    saldo = saldo.add(new BigDecimal(fila[7]));
                } catch (NumberFormatException e) {
                    throw new IllegalStateException("Hay un movimiento de caja con importe inválido.", e);
                }
            }
        }
        return saldo;
    }

    private boolean tieneVentaRegistrada(List<String[]> movimientos, String idOrden) {
        for (int i = 1; i < movimientos.size(); i++) {
            String[] fila = movimientos.get(i);
            if (fila.length > 3 && fila[2].equals("VENTA") && fila[3].equals(idOrden)) {
                return true;
            }
        }
        return false;
    }

    private boolean tieneAsignacion(List<String[]> movimientos, String ciVendedor) {
        for (int i = 1; i < movimientos.size(); i++) {
            String[] fila = movimientos.get(i);
            if (fila.length > 2 && fila[1].equals(ciVendedor)
                    && fila[2].equals("ASIGNACION_FONDO")) {
                return true;
            }
        }
        return false;
    }

    private String generarIdMovimiento() {
        return "CAJ-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private boolean vacio(String valor) {
        return valor == null || valor.isBlank();
    }
}
