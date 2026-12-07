package user;

import config.ArchivosCSV;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import models.CompraCliente;
import models.Producto;
import services.CajaVendedor;
import services.MotorCSV;
import services.ValidadorDatos;

/** Cajero responsable de preparar proformas, confirmar ventas y emitir facturas. */
public class Vendedor extends Empleado {

    /** Plazo máximo, en días calendario, para anular una venta confirmada. */
    public static final int DIAS_LIMITE_DEVOLUCION = 7;

    private static final int MESES_GARANTIA = 12;
    private static final String[] CABECERA_VENTAS = {"idVenta", "idOrden", "estado", "ciCliente",
            "nombreCliente", "idProducto", "nombreProducto", "cantidad", "precioUnitario",
            "total", "fechaVenta", "ciEmpleado", "idCliente", "telefonoCliente", "idGarantia"};
    private static final String[] CABECERA_GARANTIAS = {"idGarantia", "idVenta", "idOrden", "idCliente",
            "ciCliente", "nombreCliente", "telefonoCliente", "idProducto", "nombreProducto",
            "fechaInicio", "fechaFin", "estado", "ciEmpleado"};

    private final MotorCSV motorCSV;
    private final CajaVendedor cajaVendedor;

    public Vendedor(String ci, String nombre, String contrasena) {
        this(ci, nombre, contrasena, new MotorCSV());
    }

    public Vendedor(String ci, String nombre, String contrasena, Path directorioDatos) {
        this(ci, nombre, contrasena, new MotorCSV(directorioDatos));
    }

    private Vendedor(String ci, String nombre, String contrasena, MotorCSV motorCSV) {
        super(ci, nombre, contrasena, Rol.CAJERO);
        this.motorCSV = motorCSV;
        this.cajaVendedor = new CajaVendedor(motorCSV);
    }

    /** Ejecuta una venta de una línea; el segundo argumento es el nombre del cliente. */
    public boolean venderProducto(String codigoProducto, String nombreCliente, int cantidad) {
        if (!cajaAbierta() || !ValidadorDatos.nombreCompletoClienteValido(nombreCliente) || cantidad <= 0) {
            return false;
        }
        Map<String, Integer> productos = new LinkedHashMap<>();
        productos.put(codigoProducto, cantidad);
        String idOrden = generarOrdenDeVenta(nombreCliente, "00000000", "0000000", productos);
        return idOrden != null && confirmarVenta(idOrden);
    }

    /** Crea y persiste una proforma con uno o varios productos seleccionados. */
    public String generarOrdenDeVenta(String nombreCliente, Map<String, Integer> productos) {
        return generarOrdenDeVenta(nombreCliente, "00000000", "0000000", productos);
    }

    /** Crea una proforma conservando los datos necesarios para identificar al cliente en la venta. */
    public String generarOrdenDeVenta(String nombreCliente, String ciCliente, String telefonoCliente,
                                      Map<String, Integer> productos) {
        if (!ValidadorDatos.nombreCompletoClienteValido(nombreCliente)
                || !ValidadorDatos.ciValida(ciCliente)
                || !ValidadorDatos.telefonoValido(telefonoCliente)
                || productos == null || productos.isEmpty()) {
            return null;
        }
        String ci = ciCliente == null ? "" : ciCliente.trim();
        String telefono = telefonoCliente == null ? "" : telefonoCliente.trim();
        Map<String, Producto> seleccion = new LinkedHashMap<>();
        Map<String, Integer> cantidadesSeleccionadas = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> linea : productos.entrySet()) {
            if (linea.getKey() == null || linea.getKey().isBlank()
                    || linea.getValue() == null || linea.getValue() <= 0) {
                return null;
            }
            Producto producto = buscarEnInventario(linea.getKey());
            if (producto == null) {
                return null;
            }
            String idProducto = producto.getIdProducto();
            int cantidadTotal;
            try {
                cantidadTotal = Math.addExact(
                        cantidadesSeleccionadas.getOrDefault(idProducto, 0), linea.getValue());
            } catch (ArithmeticException e) {
                return null;
            }
            if (producto.getStock() < cantidadTotal) {
                return null;
            }
            cantidadesSeleccionadas.put(idProducto, cantidadTotal);
            seleccion.putIfAbsent(idProducto, producto);
        }

        String idOrden = generarIdOrden();
        String fecha = LocalDateTime.now().toString();
        List<String[]> ventas = leerVentas();
        for (Map.Entry<String, Producto> entrada : seleccion.entrySet()) {
            Producto producto = entrada.getValue();
            int cantidad = cantidadesSeleccionadas.get(entrada.getKey());
            double precio = producto.getPrecioVenta();
            double total = precio * cantidad;
            String idVenta = generarIdVenta();
            ventas.add(new String[]{idVenta, idOrden, "PROFORMA", ci, nombreCliente.trim(),
                    producto.getIdProducto(), producto.getNombre(), String.valueOf(cantidad),
                    String.valueOf(precio), String.valueOf(total), fecha, getCi(),
                    ci.isBlank() ? "CLI-PENDIENTE" : "CLI-" + ci, telefono,
                    "GAR-PEND-" + idVenta});
        }
        return motorCSV.escribirCSV(ruta(ArchivosCSV.VENTAS), ventas, false) ? idOrden : null;
    }

    /**
     * Busca las compras y proformas activas de un cliente por su CI.
     * Agrupa las líneas por orden para mostrar una sola compra con su fecha y total.
     * También encuentra ventas antiguas que solo tienen el idCliente asociado.
     */
    public List<CompraCliente> buscarComprasCliente(String ci) {
        List<CompraCliente> compras = new ArrayList<>();
        String ciBuscada = normalizarCi(ci);
        if (ciBuscada.isEmpty()) {
            return compras;
        }
        Set<String> idsCliente = idsClientePorCi(ciBuscada);
        Map<String, CompraBuilder> porOrden = new LinkedHashMap<>();
        List<String[]> ventas = leerVentas();
        for (int i = 1; i < ventas.size(); i++) {
            String[] fila = ventas.get(i);
            if (fila.length <= 10 || texto(fila, 2).equalsIgnoreCase("ANULADA")) {
                continue;
            }
            if (!coincideCliente(fila, ciBuscada, idsCliente)) {
                continue;
            }
            String referencia = texto(fila, 1).isBlank() ? texto(fila, 0) : texto(fila, 1);
            CompraBuilder compra = porOrden.computeIfAbsent(referencia, CompraBuilder::new);
            compra.agregar(fila);
        }
        for (CompraBuilder compra : porOrden.values()) {
            compras.add(compra.construir());
        }
        compras.sort((a, b) -> {
            if (a.getFecha() == null && b.getFecha() == null) {
                return a.getReferencia().compareToIgnoreCase(b.getReferencia());
            }
            if (a.getFecha() == null) {
                return 1;
            }
            if (b.getFecha() == null) {
                return -1;
            }
            return b.getFecha().compareTo(a.getFecha());
        });
        return compras;
    }

    private Set<String> idsClientePorCi(String ciBuscada) {
        Set<String> ids = new HashSet<>();
        List<String[]> clientes = motorCSV.leerCSV(ruta(ArchivosCSV.CLIENTES));
        if (clientes.isEmpty()) {
            return ids;
        }
        int columnaId = columna(clientes.get(0), "idCliente");
        int columnaCi = columna(clientes.get(0), "ci");
        if (columnaId < 0) {
            return ids;
        }
        for (int i = 1; i < clientes.size(); i++) {
            String[] fila = clientes.get(i);
            String id = texto(fila, columnaId).trim();
            if (id.isEmpty()) {
                continue;
            }
            boolean coincideCi = columnaCi >= 0 && normalizarCi(texto(fila, columnaCi)).equals(ciBuscada);
            boolean coincideId = normalizarCi(id).equals(ciBuscada);
            if (coincideCi || coincideId) {
                ids.add(normalizarCi(id));
            }
        }
        return ids;
    }

    private boolean coincideCliente(String[] fila, String ciBuscada, Set<String> idsCliente) {
        String ciFila = texto(fila, 3).trim();
        if (normalizarCi(ciFila).equals(ciBuscada)) {
            return true;
        }
        String idCliente = texto(fila, 12).trim();
        return (!idCliente.isEmpty() && idsCliente.contains(normalizarCi(idCliente)))
                || (!ciFila.isEmpty() && idsCliente.contains(normalizarCi(ciFila)));
    }

    private static String normalizarCi(String ci) {
        return ci == null ? "" : ci.replaceAll("[\\s.\\-]", "").toUpperCase(Locale.ROOT);
    }

    private static LocalDateTime parseFecha(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        String fecha = valor.trim();
        try {
            return LocalDateTime.parse(fecha);
        } catch (DateTimeParseException e) {
            try {
                return LocalDate.parse(fecha).atStartOfDay();
            } catch (DateTimeParseException ignorada) {
                return null;
            }
        }
    }

    private static boolean dentroDelPlazoDeDevolucion(LocalDateTime fecha) {
        if (fecha == null) {
            return false;
        }
        long dias = Math.max(0, ChronoUnit.DAYS.between(fecha.toLocalDate(), LocalDate.now()));
        return dias <= DIAS_LIMITE_DEVOLUCION;
    }

    /** Constructor auxiliar para agrupar las líneas de una misma orden. */
    private static final class CompraBuilder {
        private final String referencia;
        private final List<String> productos = new ArrayList<>();
        private BigDecimal total = BigDecimal.ZERO;
        private LocalDateTime fecha;
        private String estado = "";
        private int lineas;

        private CompraBuilder(String referencia) {
            this.referencia = referencia;
        }

        private void agregar(String[] fila) {
            lineas++;
            if (estado.isBlank()) {
                estado = texto(fila, 2).trim().toUpperCase(Locale.ROOT);
            }
            if (fecha == null) {
                fecha = parseFecha(texto(fila, 10));
            }
            try {
                total = total.add(new BigDecimal(texto(fila, 9).trim()));
            } catch (NumberFormatException ignorada) {
                // Si una línea tiene un importe inválido, se conserva el total de las demás.
            }
            String producto = texto(fila, 6).trim();
            String cantidad = texto(fila, 7).trim();
            if (!producto.isEmpty()) {
                productos.add(cantidad.isEmpty() ? producto : producto + " x" + cantidad);
            }
        }

        private CompraCliente construir() {
            long dias = fecha == null ? -1
                    : Math.max(0, ChronoUnit.DAYS.between(fecha.toLocalDate(), LocalDate.now()));
            boolean confirmada = "CONFIRMADA".equals(estado);
            boolean dentroPlazo = !confirmada
                    || (fecha != null && dias <= DIAS_LIMITE_DEVOLUCION);
            String resumen;
            if (productos.isEmpty()) {
                resumen = "Sin detalle de productos";
            } else if (productos.size() <= 2) {
                resumen = String.join(", ", productos);
            } else {
                resumen = productos.get(0) + ", " + productos.get(1)
                        + " (+" + (productos.size() - 2) + ")";
            }
            return new CompraCliente(referencia, fecha,
                    total.setScale(2, RoundingMode.HALF_UP), estado, lineas, resumen,
                    dias, dentroPlazo, dentroPlazo);
        }
    }

    /** Anula una orden pendiente o una venta confirmada, restituyendo su inventario. */
    public boolean eliminarVenta(String idVenta) {
        if (idVenta == null || idVenta.isBlank()) {
            return false;
        }
        String referencia = idVenta.trim();
        List<String[]> ventas = leerVentas();
        boolean encontrada = false;
        boolean confirmada = false;
        boolean anulada = false;
        LocalDateTime fechaConfirmada = null;
        for (String[] fila : ventas) {
            if (fila.length > 2
                    && (fila[0].equalsIgnoreCase(referencia) || fila[1].equalsIgnoreCase(referencia))) {
                encontrada = true;
                if (fila[2].equalsIgnoreCase("CONFIRMADA")) {
                    confirmada = true;
                    if (fechaConfirmada == null) {
                        fechaConfirmada = parseFecha(fila.length > 10 ? fila[10] : "");
                    }
                }
                anulada |= fila[2].equalsIgnoreCase("ANULADA");
            }
        }
        if (anulada) {
            return false;
        }
        if (!encontrada) {
            return false;
        }
        if (confirmada && !dentroDelPlazoDeDevolucion(fechaConfirmada)) {
            return false;
        }
        if (confirmada && !actualizarStockDesdeVentas(ventas, referencia, true)) {
            return false;
        }
        for (String[] fila : ventas) {
            if (fila.length > 1
                    && (fila[0].equalsIgnoreCase(referencia) || fila[1].equalsIgnoreCase(referencia))) {
                fila[2] = "ANULADA";
            }
        }
        return motorCSV.escribirCSV(ruta(ArchivosCSV.VENTAS), ventas, false);
    }

    /** Genera un identificador de proforma para compatibilidad con el contrato anterior. */
    public String generarOrdenDeVenta(Producto producto) {
        return producto == null ? null : generarIdOrden();
    }

    /** Importa órdenes desde CSV/TXT con columnas idOrden (opcional), nombreCliente, idProducto y cantidad. */
    public boolean ingresarOrdenDesdeArchivo(String rutaArchivo) {
        if (rutaArchivo == null || rutaArchivo.isBlank()) {
            return false;
        }
        List<String[]> filas = motorCSV.leerCSV(rutaArchivo);
        if (filas.size() < 2) {
            return false;
        }
        Map<String, Map<String, Integer>> ordenes = new LinkedHashMap<>();
        Map<String, String> clientes = new HashMap<>();
        Map<String, String> cis = new HashMap<>();
        Map<String, String> telefonos = new HashMap<>();
        String[] encabezado = filas.get(0);
        int colOrden = columna(encabezado, "idOrden");
        int colCliente = columna(encabezado, "nombreCliente");
        int colProducto = columna(encabezado, "idProducto");
        int colCantidad = columna(encabezado, "cantidad");
        int colCi = columna(encabezado, "ciCliente");
        int colTelefono = columna(encabezado, "telefonoCliente");
        if (colCliente < 0 || colProducto < 0 || colCantidad < 0
                || colCi < 0 || colTelefono < 0) {
            return false;
        }
        for (int i = 1; i < filas.size(); i++) {
            String[] fila = filas.get(i);
            if (Math.max(colCliente, Math.max(colProducto, colCantidad)) >= fila.length) {
                return false;
            }
            String id = colOrden >= 0 && colOrden < fila.length && !fila[colOrden].isBlank()
                    ? fila[colOrden].trim().toUpperCase(Locale.ROOT) : "IMPORT-" + i;
            try {
                int cantidad = Integer.parseInt(fila[colCantidad]);
                if (cantidad <= 0 || fila[colCliente].isBlank() || fila[colProducto].isBlank()
                        || !ValidadorDatos.nombreCompletoClienteValido(fila[colCliente])
                        || colCi >= fila.length || colTelefono >= fila.length
                        || !ValidadorDatos.ciValida(fila[colCi])
                        || !ValidadorDatos.telefonoValido(fila[colTelefono])) {
                    return false;
                }
                String nombreCliente = fila[colCliente].trim();
                String ciCliente = fila[colCi].trim();
                String telefonoCliente = fila[colTelefono].trim();
                if (!datosClienteConsistentes(id, nombreCliente, ciCliente, telefonoCliente,
                        clientes, cis, telefonos)) {
                    return false;
                }
                Producto producto = buscarEnInventario(fila[colProducto].trim());
                if (producto == null) {
                    return false;
                }
                ordenes.computeIfAbsent(id, clave -> new LinkedHashMap<>())
                        .merge(producto.getIdProducto(), cantidad, Math::addExact);
                clientes.putIfAbsent(id, nombreCliente);
                cis.putIfAbsent(id, ciCliente);
                telefonos.putIfAbsent(id, telefonoCliente);
            } catch (NumberFormatException | ArithmeticException e) {
                return false;
            }
        }
        for (Map.Entry<String, Map<String, Integer>> orden : ordenes.entrySet()) {
            for (Map.Entry<String, Integer> linea : orden.getValue().entrySet()) {
                Producto producto = buscarEnInventario(linea.getKey());
                if (producto == null || producto.getStock() < linea.getValue()) {
                    return false;
                }
            }
        }
        for (Map.Entry<String, Map<String, Integer>> orden : ordenes.entrySet()) {
            if (generarOrdenDeVenta(clientes.get(orden.getKey()),
                    cis.get(orden.getKey()), telefonos.get(orden.getKey()),
                    orden.getValue()) == null) {
                return false;
            }
        }
        return !ordenes.isEmpty();
    }

    private boolean datosClienteConsistentes(String idOrden, String nombreCliente, String ciCliente,
                                              String telefonoCliente, Map<String, String> clientes,
                                              Map<String, String> cis, Map<String, String> telefonos) {
        if (!clientes.containsKey(idOrden)) {
            return true;
        }
        return clientes.get(idOrden).equalsIgnoreCase(nombreCliente)
                && normalizarCi(cis.get(idOrden)).equals(normalizarCi(ciCliente))
                && telefonos.get(idOrden).replaceAll("[^0-9]", "")
                        .equals(telefonoCliente.replaceAll("[^0-9]", ""));
    }

    /** Confirma todas las líneas de una proforma y descuenta las existencias. */
    public boolean confirmarVenta(String idOrden) {
        BigDecimal total = totalOrdenProforma(idOrden);
        return total != null && confirmarVenta(idOrden, total);
    }

    /** Confirma una proforma registrando el efectivo recibido y el vuelto entregado. */
    public boolean confirmarVenta(String idOrden, BigDecimal montoRecibido) {
        if (!cajaAbierta() || idOrden == null || idOrden.isBlank()) {
            return false;
        }
        List<String[]> ventas = leerVentas();
        boolean encontrada = false;
        for (String[] fila : ventas) {
            if (fila.length > 1 && fila[1].equals(idOrden)) {
                if (fila.length <= 11 || !fila[11].equals(getCi())) {
                    return false;
                }
                if (!fila[2].equals("PROFORMA")) {
                    return false;
                }
                encontrada = true;
            }
        }
        BigDecimal total = totalOrdenProforma(ventas, idOrden);
        String nombreCliente = nombreCliente(ventas, idOrden);
        BigDecimal recibido = CajaVendedor.normalizarMonto(montoRecibido);
        if (!encontrada || !ValidadorDatos.nombreCompletoClienteValido(nombreCliente)
                || total == null || total.signum() <= 0 || recibido == null
                || recibido.compareTo(total) < 0
                || cajaVendedor.tieneVentaRegistrada(idOrden)) {
            return false;
        }
        BigDecimal vuelto = recibido.subtract(total);
        if (vuelto.compareTo(cajaVendedor.saldoFondoCambio(getCi())) > 0) {
            return false;
        }
        if (!actualizarStockDesdeVentas(ventas, idOrden, false)) {
            return false;
        }
        String ciCliente = datoCliente(ventas, idOrden, 3);
        String telefonoCliente = datoCliente(ventas, idOrden, 13);
        String idCliente = guardarCliente(nombreCliente, ciCliente, telefonoCliente);
        if (idCliente == null) {
            return false;
        }
        for (String[] fila : ventas) {
            if (fila.length > 1 && fila[1].equals(idOrden)) {
                fila[2] = "CONFIRMADA";
                fila[10] = LocalDateTime.now().toString();
                fila[12] = idCliente;
                fila[13] = telefonoCliente;
            }
        }
        if (!crearGarantias(ventas, idOrden, idCliente, ciCliente, nombreCliente, telefonoCliente)) {
            return false;
        }
        if (!motorCSV.escribirCSV(ruta(ArchivosCSV.VENTAS), ventas, false)) {
            return false;
        }
        if (!cajaVendedor.registrarVenta(getCi(), idOrden, total, recibido)) {
            return false;
        }
        System.out.println(generarFactura(idOrden, nombreCliente, lineasFactura(ventas, idOrden)));
        return true;
    }

    /** Calcula el total monetario de los productos seleccionados, redondeado a centavos. */
    public BigDecimal calcularTotalVenta(Map<String, Integer> productos) {
        if (productos == null || productos.isEmpty()) {
            return BigDecimal.ZERO.setScale(2);
        }
        BigDecimal total = BigDecimal.ZERO;
        for (Map.Entry<String, Integer> linea : productos.entrySet()) {
            Producto producto = buscarEnInventario(linea.getKey());
            if (producto == null || linea.getValue() == null || linea.getValue() <= 0) {
                return null;
            }
            if (!Double.isFinite(producto.getPrecioVenta()) || producto.getPrecioVenta() <= 0) {
                return null;
            }
            total = total.add(BigDecimal.valueOf(producto.getPrecioVenta())
                    .multiply(BigDecimal.valueOf(linea.getValue())));
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    /** @return saldo actual del fondo de cambio de este vendedor. */
    public BigDecimal getSaldoFondoCambio() {
        return cajaVendedor.saldoFondoCambio(getCi());
    }

    /** @return total histórico de ventas confirmadas y no anuladas de este vendedor. */
    public BigDecimal getTotalVentasConfirmadas() {
        BigDecimal total = BigDecimal.ZERO;
        for (String[] fila : motorCSV.leerCSV(ruta(ArchivosCSV.VENTAS))) {
            if (fila.length > 11 && fila[2].equalsIgnoreCase("CONFIRMADA")
                    && fila[11].equalsIgnoreCase(getCi())) {
                try {
                    BigDecimal subtotal = new BigDecimal(fila[9]);
                    if (subtotal.signum() <= 0) {
                        return null;
                    }
                    total = total.add(subtotal);
                } catch (NumberFormatException e) {
                    throw new IllegalStateException("Hay una venta del vendedor con importe inválido.", e);
                }
            }
        }
        return total.setScale(2, RoundingMode.HALF_UP);
    }

    private BigDecimal totalOrdenProforma(String idOrden) {
        if (idOrden == null || idOrden.isBlank()) {
            return null;
        }
        return totalOrdenProforma(leerVentas(), idOrden);
    }

    private BigDecimal totalOrdenProforma(List<String[]> ventas, String idOrden) {
        BigDecimal total = BigDecimal.ZERO;
        boolean encontrada = false;
        for (String[] fila : ventas) {
            if (fila.length > 11 && fila[1].equals(idOrden) && fila[2].equals("PROFORMA")
                    && fila[11].equals(getCi())) {
                try {
                    total = total.add(new BigDecimal(fila[9]));
                } catch (NumberFormatException e) {
                    return null;
                }
                encontrada = true;
            }
        }
        return encontrada ? total.setScale(2, RoundingMode.HALF_UP) : null;
    }

    /** Busca garantías por su código, ID de venta u orden e informa si siguen vigentes. */
    public List<String> consultarGarantia(String referencia) {
        List<String> resultado = new ArrayList<>();
        if (referencia == null || referencia.isBlank()) {
            return List.of("Debe indicar un código de garantía, venta u orden.");
        }
        List<String[]> garantias = motorCSV.leerCSV(ruta(ArchivosCSV.GARANTIAS));
        List<String[]> ventas = motorCSV.leerCSV(ruta(ArchivosCSV.VENTAS));
        for (int i = 1; i < garantias.size(); i++) {
            String[] garantia = garantias.get(i);
            if (garantia.length < CABECERA_GARANTIAS.length
                    || !(garantia[0].equalsIgnoreCase(referencia.trim())
                    || garantia[1].equalsIgnoreCase(referencia.trim())
                    || garantia[2].equalsIgnoreCase(referencia.trim()))) {
                continue;
            }
            boolean ventaConfirmada = ventas.stream().skip(1)
                    .anyMatch(fila -> fila.length > 2 && fila[0].equals(garantia[1])
                            && fila[2].equalsIgnoreCase("CONFIRMADA"));
            LocalDate inicio;
            LocalDate fin;
            try {
                inicio = LocalDate.parse(garantia[9]);
                fin = LocalDate.parse(garantia[10]);
            } catch (RuntimeException e) {
                resultado.add(garantia[0] + " | Fechas de garantía invalidas.");
                continue;
            }
            boolean vigente = ventaConfirmada && garantia[11].equalsIgnoreCase("VIGENTE")
                    && !LocalDate.now().isBefore(inicio) && !LocalDate.now().isAfter(fin);
            resultado.add(garantia[0] + " | " + garantia[8] + " | Cliente: " + garantia[5]
                    + " | CI: " + garantia[4] + " | Inicio: " + inicio + " | Vence: " + fin
                    + " | Estado: " + (vigente ? "VIGENTE" : "NO VIGENTE"));
        }
        if (resultado.isEmpty()) {
            resultado.add("No se encontraron garantías para: " + referencia);
        }
        return resultado;
    }

    /** Busca por ID exacto o por coincidencia de nombre/marca. */
    public Producto buscarEnInventario(String terminoBusqueda) {
        if (terminoBusqueda == null || terminoBusqueda.isBlank()) {
            return null;
        }
        String termino = terminoBusqueda.trim();
        for (String[] fila : motorCSV.leerCSV(ruta(ArchivosCSV.INVENTARIO))) {
            if (fila.length < 8 || fila[0].equalsIgnoreCase("idProducto")) {
                continue;
            }
            if (fila[0].equalsIgnoreCase(termino) || fila[1].toLowerCase().contains(termino.toLowerCase())
                    || fila[2].toLowerCase().contains(termino.toLowerCase())) {
                return productoDesdeFila(fila);
            }
        }
        return null;
    }

    /** Lee el catálogo una sola vez para que la vista pueda filtrar y paginar en memoria. */
    public List<Producto> listarProductos() {
        List<Producto> productos = new ArrayList<>();
        for (String[] fila : motorCSV.leerCSV(ruta(ArchivosCSV.INVENTARIO))) {
            Producto producto = productoDesdeFila(fila);
            if (producto != null) {
                productos.add(producto);
            }
        }
        return productos;
    }

    private Producto productoDesdeFila(String[] fila) {
        if (fila == null || fila.length < 8 || fila[0].equalsIgnoreCase("idProducto")) {
            return null;
        }
        try {
            return new Producto(fila[0], fila[1], Double.parseDouble(fila[5]),
                    Double.parseDouble(fila[6]), fila[4], Integer.parseInt(fila[7]), fila[2], fila[3]);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Construye una factura legible para una orden, incluyendo sus líneas y total. */
    public String generarFactura(String idOrden, String nombreCliente, List<String> lineas) {
        StringBuilder factura = new StringBuilder("=== FACTURA ===\nOrden: ").append(idOrden)
                .append("\nCliente: ").append(nombreCliente).append('\n');
        double total = 0;
        for (String linea : lineas) {
            factura.append(linea).append('\n');
            int separador = linea.lastIndexOf('|');
            if (separador >= 0) {
                try {
                    total += Double.parseDouble(linea.substring(separador + 1).trim());
                } catch (NumberFormatException ignored) {
                    // La línea permanece en la factura aunque un dato externo esté mal formado.
                }
            }
        }
        return factura.append("TOTAL: $").append(String.format(java.util.Locale.ROOT, "%.2f", total)).append('\n')
                .append("================").toString();
    }

    public String generarFactura(Producto venta) {
        if (venta == null) {
            return "Factura no disponible: producto inexistente.";
        }
        return generarFactura("SIN-ORDEN", "Consumidor final",
                List.of(venta.getNombre() + " x1 | " + String.format(java.util.Locale.ROOT, "%.2f", venta.getPrecioVenta())));
    }

    public double calcularCosto(double pCosto, double oCosto, double iva) {
        return pCosto + (oCosto * 0.20) + iva;
    }

    /** Busca coincidencias parciales por ID, nombre o marca, indexadas por identificador. */
    public Map<String, Object> buscarPorRazon(String razon) {
        Map<String, Object> resultados = new HashMap<>();
        if (razon == null || razon.isBlank()) {
            return resultados;
        }
        String criterio = razon.trim().toLowerCase(Locale.ROOT);
        for (String[] fila : motorCSV.leerCSV(ruta(ArchivosCSV.INVENTARIO))) {
            if (fila.length >= 8 && !fila[0].equalsIgnoreCase("idProducto")
                    && (fila[0].toLowerCase(Locale.ROOT).contains(criterio)
                    || fila[1].toLowerCase(Locale.ROOT).contains(criterio)
                    || fila[2].toLowerCase(Locale.ROOT).contains(criterio))) {
                resultados.put(fila[0], fila[1] + " | Marca: " + fila[2] + " | Stock: " + fila[7]);
            }
        }
        return resultados;
    }

    private boolean actualizarStockDesdeVentas(List<String[]> ventas, String id, boolean devolver) {
        List<String[]> inventario = motorCSV.leerCSV(ruta(ArchivosCSV.INVENTARIO));
        Map<String, Integer> cantidades = new LinkedHashMap<>();
        for (String[] fila : ventas) {
            if (fila.length > 7 && (fila[0].equalsIgnoreCase(id) || fila[1].equalsIgnoreCase(id))
                    && (!devolver || fila[2].equalsIgnoreCase("CONFIRMADA"))) {
                if (fila[5].isBlank()) {
                    return false;
                }
                try {
                    int cantidad = Integer.parseInt(fila[7]);
                    if (cantidad <= 0) {
                        return false;
                    }
                    cantidades.merge(fila[5], cantidad, Math::addExact);
                } catch (NumberFormatException | ArithmeticException e) {
                    return false;
                }
            }
        }
        for (Map.Entry<String, Integer> linea : cantidades.entrySet()) {
            String[] producto = buscarFila(inventario, linea.getKey());
            if (producto == null) {
                return false;
            }
            int stock;
            try {
                stock = Integer.parseInt(producto[7]);
            } catch (NumberFormatException e) {
                return false;
            }
            if (!devolver && stock < linea.getValue()) {
                return false;
            }
            try {
                producto[7] = String.valueOf(devolver
                        ? Math.addExact(stock, linea.getValue()) : stock - linea.getValue());
            } catch (ArithmeticException e) {
                return false;
            }
        }
        return !cantidades.isEmpty() && motorCSV.escribirCSV(ruta(ArchivosCSV.INVENTARIO), inventario, false);
    }

    private String[] buscarFila(List<String[]> filas, String idProducto) {
        for (int i = 1; i < filas.size(); i++) {
            if (filas.get(i).length > 7 && filas.get(i)[0].equalsIgnoreCase(idProducto)) {
                return filas.get(i);
            }
        }
        return null;
    }

    private List<String[]> leerVentas() {
        List<String[]> ventas = motorCSV.leerCSV(ruta(ArchivosCSV.VENTAS));
        if (ventas.isEmpty()) {
            ventas.add(CABECERA_VENTAS.clone());
            return ventas;
        }
        if (ventas.get(0).length < CABECERA_VENTAS.length) {
            ventas.set(0, CABECERA_VENTAS.clone());
            for (int i = 1; i < ventas.size(); i++) {
                ventas.set(i, Arrays.copyOf(ventas.get(i), CABECERA_VENTAS.length));
            }
        }
        return ventas;
    }

    private boolean cajaAbierta() {
        List<String[]> caja = motorCSV.leerCSV(ruta(ArchivosCSV.CAJA));
        return caja.size() > 1 && caja.get(1).length > 0 && caja.get(1)[0].equalsIgnoreCase("ABIERTA");
    }

    private String ruta(String archivo) {
        return motorCSV.rutaDatos(archivo).toString();
    }

    private String generarIdOrden() {
        return "ORD-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private String generarIdVenta() {
        return "VEN-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    private int columna(String[] encabezado, String nombre) {
        for (int i = 0; i < encabezado.length; i++) {
            if (encabezado[i].equalsIgnoreCase(nombre)) {
                return i;
            }
        }
        return -1;
    }

    private String nombreCliente(List<String[]> ventas, String idOrden) {
        for (String[] fila : ventas) {
            if (fila.length > 4 && fila[1].equals(idOrden)) {
                return fila[4];
            }
        }
        return "Consumidor final";
    }

    private String guardarCliente(String nombre, String ci, String telefono) {
        if (!ValidadorDatos.textoValido(nombre)
                || !ValidadorDatos.ciValida(ci)
                || !ValidadorDatos.telefonoValido(telefono)) {
            return null;
        }
        List<String[]> clientes = motorCSV.leerCSV(ruta(ArchivosCSV.CLIENTES));
        if (clientes.isEmpty()) {
            clientes.add(new String[]{"idCliente", "nombreCliente"});
        }
        int columnaId = columna(clientes.get(0), "idCliente");
        int columnaNombre = columna(clientes.get(0), "nombreCliente");
        if (columnaId < 0 || columnaNombre < 0) {
            return null;
        }
        int columnaCi = asegurarColumna(clientes, "ci");
        int columnaTelefono = asegurarColumna(clientes, "telefono");
        int ancho = clientes.get(0).length;
        for (int i = 1; i < clientes.size(); i++) {
            clientes.set(i, Arrays.copyOf(clientes.get(i), ancho));
        }
        for (int i = 1; i < clientes.size(); i++) {
            String[] fila = clientes.get(i);
            boolean mismaIdentidad = !ci.isBlank()
                    ? texto(fila, columnaCi).equalsIgnoreCase(ci.trim())
                    : texto(fila, columnaNombre).trim().equalsIgnoreCase(nombre.trim());
            if (mismaIdentidad && !texto(fila, columnaId).isBlank()) {
                fila[columnaNombre] = nombre.trim();
                if (!ci.isBlank()) {
                    fila[columnaCi] = ci.trim();
                }
                if (!telefono.isBlank()) {
                    fila[columnaTelefono] = telefono.trim();
                }
                return motorCSV.escribirCSV(ruta(ArchivosCSV.CLIENTES), clientes, false)
                    ? texto(fila, columnaId) : null;
            }
        }
        String idCliente = "CLI-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String[] nuevoCliente = new String[ancho];
        nuevoCliente[columnaId] = idCliente;
        nuevoCliente[columnaNombre] = nombre.trim();
        nuevoCliente[columnaCi] = ci.trim();
        nuevoCliente[columnaTelefono] = telefono.trim();
        clientes.add(nuevoCliente);
        return motorCSV.escribirCSV(ruta(ArchivosCSV.CLIENTES), clientes, false) ? idCliente : null;
    }

    private int asegurarColumna(List<String[]> filas, String nombre) {
        String[] encabezado = filas.get(0);
        int existente = columna(encabezado, nombre);
        if (existente >= 0) {
            return existente;
        }
        String[] extendido = Arrays.copyOf(encabezado, encabezado.length + 1);
        extendido[encabezado.length] = nombre;
        filas.set(0, extendido);
        for (int i = 1; i < filas.size(); i++) {
            filas.set(i, Arrays.copyOf(filas.get(i), extendido.length));
        }
        return extendido.length - 1;
    }

    private static String texto(String[] fila, int indice) {
        return fila.length > indice && fila[indice] != null ? fila[indice] : "";
    }

    private String datoCliente(List<String[]> ventas, String idOrden, int indice) {
        for (String[] fila : ventas) {
            if (fila.length > 4 && fila[1].equals(idOrden)) {
                return fila.length > indice ? fila[indice] : "";
            }
        }
        return "";
    }

    private boolean crearGarantias(List<String[]> ventas, String idOrden, String idCliente,
                                   String ciCliente, String nombre, String telefono) {
        List<String[]> garantias = motorCSV.leerCSV(ruta(ArchivosCSV.GARANTIAS));
        if (garantias.isEmpty()) {
            garantias.add(CABECERA_GARANTIAS.clone());
        }
        if (!Arrays.equals(garantias.get(0), CABECERA_GARANTIAS)) {
            return false;
        }
        for (String[] venta : ventas) {
            if (venta.length < CABECERA_VENTAS.length || !venta[1].equals(idOrden)) {
                continue;
            }
            String[] existente = buscarGarantia(garantias, venta[0]);
            String idGarantia;
            if (existente != null) {
                idGarantia = existente[0];
            } else {
                idGarantia = "GAR-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
                LocalDate inicio;
                try {
                    inicio = LocalDate.parse(venta[10].substring(0, 10));
                } catch (RuntimeException e) {
                    inicio = LocalDate.now();
                }
                LocalDate fin = inicio.plusMonths(MESES_GARANTIA);
                garantias.add(new String[]{idGarantia, venta[0], idOrden, idCliente, ciCliente, nombre,
                        telefono, venta[5], venta[6], inicio.toString(), fin.toString(), "VIGENTE", getCi()});
            }
            venta[14] = idGarantia;
        }
        return garantias.size() > 1 && motorCSV.escribirCSV(ruta(ArchivosCSV.GARANTIAS), garantias, false);
    }

    private String[] buscarGarantia(List<String[]> garantias, String idVenta) {
        for (int i = 1; i < garantias.size(); i++) {
            if (garantias.get(i).length > 1 && garantias.get(i)[1].equals(idVenta)) {
                return garantias.get(i);
            }
        }
        return null;
    }

    private List<String> lineasFactura(List<String[]> ventas, String idOrden) {
        List<String> lineas = new ArrayList<>();
        List<String[]> garantias = motorCSV.leerCSV(ruta(ArchivosCSV.GARANTIAS));
        for (String[] fila : ventas) {
            if (fila.length > 9 && fila[1].equals(idOrden)) {
                lineas.add(fila[6] + " x" + fila[7] + " | " + fila[9]);
                if (fila.length > 14) {
                    String[] garantia = buscarGarantia(garantias, fila[0]);
                    if (garantia != null) {
                        lineas.add("Garantia " + garantia[0] + " valida hasta " + garantia[10]);
                    }
                }
            }
        }
        return lineas;
    }
}