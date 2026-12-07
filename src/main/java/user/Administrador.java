package user;

import config.ArchivosCSV;
import java.math.BigDecimal;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import models.Producto;
import models.Proveedor;
import services.MotorCSV;
import services.CajaVendedor;
import services.PasswordHasher;
import services.ValidadorDatos;

/** Clase Administrador con acceso a caja, reportes, personal, proveedores e inventario. */
public class Administrador extends Empleado {

    private static final String[] CABECERA_EMPLEADOS = {"ci", "nombre", "rol", "contrasena"};
    private static final String[] CABECERA_PROVEEDORES = {"idProveedor", "nombreProveedor", "contactoProveedor"};
    private static final int STOCK_CRITICO = 5;

    private final MotorCSV motorCSV;
    private final CajaVendedor cajaVendedor;

    public Administrador(String ci, String nombre, String contrasena) {
        this(ci, nombre, contrasena, Paths.get(System.getProperty("techflow.data.dir", "data")));
    }

    public Administrador(String ci, String nombre, String contrasena, Path directorioDatos) {
        super(ci, nombre, contrasena, Rol.ADMINISTRADOR);
        this.motorCSV = new MotorCSV(directorioDatos);
        this.cajaVendedor = new CajaVendedor(motorCSV);
    }

    public BigDecimal consultarSaldoFondoCambio(String ciVendedor) {
        return esCajeroRegistrado(ciVendedor) ? cajaVendedor.saldoFondoCambio(ciVendedor) : null;
    }

    public List<String[]> consultarMovimientosFondoCambio(String ciVendedor) {
        return esCajeroRegistrado(ciVendedor)
                ? cajaVendedor.movimientosVendedor(ciVendedor) : List.of();
    }

    public boolean tieneAsignacionFondoCambio(String ciVendedor) {
        return esCajeroRegistrado(ciVendedor) && cajaVendedor.tieneAsignacionInicial(ciVendedor);
    }

    public boolean asignarFondoCambio(String ciVendedor, BigDecimal monto) {
        return esCajeroRegistrado(ciVendedor)
                && cajaVendedor.registrarAsignacion(getCi(), ciVendedor, monto);
    }

    public boolean reponerFondoCambio(String ciVendedor, BigDecimal monto) {
        return esCajeroRegistrado(ciVendedor)
                && cajaVendedor.registrarReposicion(getCi(), ciVendedor, monto);
    }

    public boolean retirarFondoCambio(String ciVendedor, BigDecimal monto) {
        return esCajeroRegistrado(ciVendedor)
                && cajaVendedor.registrarRetiro(getCi(), ciVendedor, monto);
    }

    public List<String[]> listarCajeros() {
        List<String[]> resultado = new ArrayList<>();
        for (String[] fila : motorCSV.leerCSV(ruta(ArchivosCSV.EMPLEADOS))) {
            if (fila.length > 2 && fila[2].equalsIgnoreCase(Rol.CAJERO.name())) {
                resultado.add(new String[]{fila[0], fila[1]});
            }
        }
        return resultado;
    }

    public boolean abrirCaja() {
        return abrirCaja(BigDecimal.ZERO.setScale(2));
    }

    /**
     * Abre la caja registrando el efectivo inicial declarado.
     * El monto queda persistido en caja.csv para que el panel no tenga que
     * asumir un saldo inicial cero.
     */
    public boolean abrirCaja(BigDecimal saldoInicial) {
        BigDecimal monto = CajaVendedor.normalizarMonto(saldoInicial);
        return monto != null && escribirEstadoCaja(
                "ABIERTA", monto, LocalDateTime.now().toString());
    }

    public boolean cerrarCaja() {
        List<String[]> filas = motorCSV.leerCSV(ruta(ArchivosCSV.CAJA));
        String apertura = valorCaja(filas, "fechaApertura");
        BigDecimal saldo = parsearMonto(valorCaja(filas, "saldoInicial"));
        return escribirEstadoCaja("CERRADA", saldo, apertura);
    }

    /** Muestra ventas confirmadas del día, independientemente del estado de la caja. */
    public void verVentasEIngresosDiarios() {
        List<String[]> ventas = motorCSV.leerCSV(ruta(ArchivosCSV.VENTAS));
        double ingresos = 0;
        LocalDate hoy = LocalDate.now();
        System.out.println("--- VENTAS DEL " + hoy + " ---");
        for (int i = 1; i < ventas.size(); i++) {
            String[] fila = ventas.get(i);
            try {
                String estado = valor(fila, 2, "CONFIRMADA");
                String fecha = valor(fila, 10, valor(fila, 6, ""));
                if (estado.equalsIgnoreCase("CONFIRMADA") && fecha.startsWith(hoy.toString())) {
                    String id = valor(fila, 0, "");
                    String cliente = valor(fila, 4, valor(fila, 1, ""));
                    double total = Double.parseDouble(valor(fila, 9, valor(fila, 2, "0")));
                    System.out.println("Venta " + id + " | Cliente: " + cliente + " | Total: $" + total);
                    ingresos += total;
                }
            } catch (NumberFormatException ignored) {
                // Se omiten filas mal formadas sin detener el reporte.
            }
        }
        System.out.println("Ingresos confirmados: $" + ingresos);
    }

    public void verInventario() {
        List<String[]> productos = motorCSV.leerCSV(ruta(ArchivosCSV.INVENTARIO));
        System.out.println("--- INVENTARIO ---");
        for (int i = 1; i < productos.size(); i++) {
            String[] fila = productos.get(i);
            System.out.println("ID: " + valor(fila, 0, "") + " | " + valor(fila, 1, "")
                    + " | Marca: " + valor(fila, 2, "") + " | Stock: " + valor(fila, 7, "0"));
        }
    }

    /** Registra una recepción. En el modelo actual, stock representa la cantidad recibida. */
    public boolean ingresarEntradaProducto(Producto entrada) {
        if (entrada == null || entrada.getStock() <= 0) {
            return false;
        }
        Almacen almacen = new Almacen(getCi(), getNombre(), getContrasena(), directorioDatos());
        Producto existente = leerProducto(entrada.getIdProducto());
        if (existente == null) {
            return almacen.ingresarProductoNuevo(entrada);
        }
        return almacen.ingresarProductoExistente(entrada.getIdProducto(), entrada.getStock());
    }

    public boolean ingresarEntradasDesdeCSV(String rutaArchivo) {
        return new Almacen(getCi(), getNombre(), getContrasena(), directorioDatos())
                .ingresarEntradaDesdeArchivo(rutaArchivo);
    }

    /** Muestra un resumen de entradas recibidas hoy. */
    public void verAnalisisEntradasDiarias() {
        LocalDate hoy = LocalDate.now();
        int unidades = 0;
        int registros = 0;
        for (String[] fila : motorCSV.leerCSV(ruta(ArchivosCSV.ENTRADAS))) {
            if (fila.length > 6 && fila[6].startsWith(hoy.toString())) {
                try {
                    unidades += Integer.parseInt(fila[4]);
                    registros++;
                } catch (NumberFormatException ignored) {
                    // Ignora registros dañados del archivo para preservar el resto del reporte.
                }
            }
        }
        System.out.println("Entradas hoy: " + registros + " registros, " + unidades + " unidades.");
    }

    public boolean anadirEmpleado(Empleado empleado) {
        if (empleado == null || vacio(empleado.getCi()) || vacio(empleado.getNombre())
                || !ValidadorDatos.contrasenaValida(empleado.getContrasena()) || empleado.getRol() == null
                || !ValidadorDatos.ciEmpleadoValida(empleado.getCi())
                || !ValidadorDatos.nombreEmpleadoValido(empleado.getNombre())) {
            return false;
        }
        String ci = empleado.getCi().trim();
        List<String[]> filas = leerConCabecera(ArchivosCSV.EMPLEADOS, CABECERA_EMPLEADOS);
        if (existeValor(filas, 0, ci)) {
            return false;
        }
        if (existeValor(filas, 1, empleado.getNombre())) {
            return false;
        }
        filas.add(new String[]{ci, empleado.getNombre(), empleado.getRol().name(),
                PasswordHasher.hash(empleado.getContrasena())});
        return motorCSV.escribirCSV(ruta(ArchivosCSV.EMPLEADOS), filas, false);
    }

    public boolean actualizarEmpleado(String ciOriginal, Empleado empleado) {
        if (vacio(ciOriginal) || empleado == null || vacio(empleado.getCi())
                || vacio(empleado.getNombre()) || empleado.getRol() == null
                || !ValidadorDatos.ciEmpleadoValida(empleado.getCi())
                || !ValidadorDatos.nombreEmpleadoValido(empleado.getNombre())
                || (!vacio(empleado.getContrasena())
                        && !ValidadorDatos.contrasenaValida(empleado.getContrasena()))) {
            return false;
        }

        String ci = empleado.getCi().trim();
        String nombre = empleado.getNombre().trim();
        List<String[]> filas = leerConCabecera(ArchivosCSV.EMPLEADOS, CABECERA_EMPLEADOS);
        int indiceObjetivo = -1;
        for (int i = 1; i < filas.size(); i++) {
            String[] fila = filas.get(i);
            if (fila.length > 0 && fila[0].equalsIgnoreCase(ciOriginal.trim())) {
                indiceObjetivo = i;
                continue;
            }
            if (fila.length > 0 && fila[0].equalsIgnoreCase(ci)) {
                return false;
            }
            if (fila.length > 1 && fila[1].equalsIgnoreCase(nombre)) {
                return false;
            }
        }
        if (indiceObjetivo < 0 || filas.get(indiceObjetivo).length < 4) {
            return false;
        }

        String[] empleadoActual = filas.get(indiceObjetivo);
        if (Rol.ADMINISTRADOR.name().equalsIgnoreCase(empleadoActual[2])
                && empleado.getRol() != Rol.ADMINISTRADOR
                && filas.stream().skip(1).filter(fila -> fila.length > 2
                        && Rol.ADMINISTRADOR.name().equalsIgnoreCase(fila[2])).count() <= 1) {
            return false;
        }

        String[] actualizada = empleadoActual.clone();
        actualizada[0] = ci;
        actualizada[1] = nombre;
        actualizada[2] = empleado.getRol().name();
        if (!vacio(empleado.getContrasena())) {
            actualizada[3] = PasswordHasher.hash(empleado.getContrasena());
        } else {
            actualizada[3] = PasswordHasher.hashIfNeeded(actualizada[3]);
        }
        filas.set(indiceObjetivo, actualizada);
        return motorCSV.escribirCSV(ruta(ArchivosCSV.EMPLEADOS), filas, false);
    }

    public boolean restablecerContrasenaEmpleado(String ci, String nuevaContrasena) {
        if (vacio(ci) || !ValidadorDatos.contrasenaValida(nuevaContrasena)) {
            return false;
        }
        List<String[]> empleados = leerConCabecera(ArchivosCSV.EMPLEADOS, CABECERA_EMPLEADOS);
        for (int i = 1; i < empleados.size(); i++) {
            String[] fila = empleados.get(i);
            if (fila.length < 4 || !fila[0].equalsIgnoreCase(ci.trim())) {
                continue;
            }
            String[] actualizada = fila.clone();
            actualizada[3] = PasswordHasher.hash(nuevaContrasena);
            empleados.set(i, actualizada);
            return motorCSV.escribirCSV(ruta(ArchivosCSV.EMPLEADOS), empleados, false);
        }
        return false;
    }

    public boolean eliminarEmpleado(String ci) {
        if (vacio(ci)) {
            return false;
        }
        List<String[]> empleados = leerConCabecera(ArchivosCSV.EMPLEADOS, CABECERA_EMPLEADOS);
        String[] objetivo = empleados.stream().skip(1)
                .filter(fila -> fila.length > 2 && fila[0].equalsIgnoreCase(ci))
                .findFirst().orElse(null);
        if (objetivo == null) {
            return false;
        }
        if (objetivo[2].equalsIgnoreCase(Rol.ADMINISTRADOR.name())
                && empleados.stream().skip(1).filter(fila -> fila.length > 2
                        && fila[2].equalsIgnoreCase(Rol.ADMINISTRADOR.name())).count() <= 1) {
            return false;
        }
        return eliminarPorClave(ArchivosCSV.EMPLEADOS, ci);
    }

    public boolean anadirProveedor(Proveedor proveedor) {
        if (proveedor == null || vacio(proveedor.getCodigoProveedor()) || vacio(proveedor.getNombreProveedor())
                || !ValidadorDatos.nombreProveedorValido(proveedor.getNombreProveedor())
                || !ValidadorDatos.codigoProveedorValido(proveedor.getCodigoProveedor())
                || !ValidadorDatos.telefonoValido(proveedor.getContactoProveedor())) {
            return false;
        }
        List<String[]> filas = leerConCabecera(ArchivosCSV.PROVEEDORES, CABECERA_PROVEEDORES);
        if (existeValor(filas, 0, proveedor.getCodigoProveedor())) {
            return false;
        }
        filas.add(new String[]{proveedor.getCodigoProveedor(), proveedor.getNombreProveedor(),
                String.valueOf(proveedor.getContactoProveedor())});
        return motorCSV.escribirCSV(ruta(ArchivosCSV.PROVEEDORES), filas, false);
    }

    /** Genera un identificador de proveedor que no exista en el CSV. */
    public String generarIdProveedor() {
        return generarIdentificador(ArchivosCSV.PROVEEDORES, "PROV");
    }

    public boolean eliminarProveedor(String idProveedor) {
        return eliminarPorClave(ArchivosCSV.PROVEEDORES, idProveedor);
    }

    public boolean anadirProducto(Producto producto) {
        if (!productoValido(producto)) {
            return false;
        }
        List<String[]> filas = leerConCabecera(ArchivosCSV.INVENTARIO, ArchivosCSV.INVENTARIO_ENCABEZADO);
        if (existeValor(filas, 0, producto.getIdProducto())) {
            return false;
        }
        filas.add(filaProducto(producto));
        return motorCSV.escribirCSV(ruta(ArchivosCSV.INVENTARIO), filas, false);
    }

    public boolean actualizarProducto(Producto producto) {
        if (!productoValido(producto)) {
            return false;
        }
        List<String[]> filas = motorCSV.leerCSV(ruta(ArchivosCSV.INVENTARIO));
        int indiceProducto = -1;
        for (int i = 1; i < filas.size(); i++) {
            String[] fila = filas.get(i);
            if (fila.length >= 8 && fila[0].equalsIgnoreCase(producto.getIdProducto())) {
                if (indiceProducto >= 0) {
                    return false;
                }
                indiceProducto = i;
            }
        }
        if (indiceProducto < 0) {
            return false;
        }

        String[] filaActualizada = filas.get(indiceProducto).clone();
        filaActualizada[1] = producto.getNombre();
        filaActualizada[2] = producto.getMarca();
        filaActualizada[3] = producto.getCategoria();
        filaActualizada[4] = producto.getDescripcion();
        filaActualizada[5] = String.format(java.util.Locale.ROOT, "%.2f", producto.getPrecioEntrada());
        filaActualizada[6] = String.format(java.util.Locale.ROOT, "%.2f", producto.getPrecioVenta());
        filas.set(indiceProducto, filaActualizada);
        return motorCSV.escribirCSV(ruta(ArchivosCSV.INVENTARIO), filas, false);
    }

    /** Genera un identificador de producto que no exista en el CSV. */
    public String generarIdProducto() {
        return generarIdentificador(ArchivosCSV.INVENTARIO, "PROD");
    }

    public boolean eliminarProducto(String codigo) {
        return eliminarPorClave(ArchivosCSV.INVENTARIO, codigo);
    }

    /** Persiste un pedido de proveedor y devuelve silenciosamente si los datos no son válidos. */
    public void generarPedidoProveedor(String idProveedor, List<Producto> productos) {
        if (vacio(idProveedor) || productos == null || productos.isEmpty() || !existeProveedor(idProveedor)) {
            return;
        }
        String idPedido = "PED-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String rutaPedidos = ruta(ArchivosCSV.PEDIDOS);
        List<String[]> pedidos = leerConCabecera(ArchivosCSV.PEDIDOS,
                new String[]{"idPedido", "idProveedor", "idProducto", "cantidad", "fechaPedido", "ciEmpleado"});
        for (Producto producto : productos) {
            if (producto != null && producto.getStock() > 0) {
                pedidos.add(new String[]{idPedido, idProveedor, producto.getIdProducto(),
                        String.valueOf(producto.getStock()), LocalDate.now().toString(), getCi()});
            }
        }
        motorCSV.escribirCSV(rutaPedidos, pedidos, false);
    }

    /** Lista productos con cinco unidades o menos; el umbral queda centralizado para cambiarlo fácilmente. */
    public List<Producto> listarProductosProximosAAgotarse() {
        List<Producto> resultado = new ArrayList<>();
        for (String[] fila : motorCSV.leerCSV(ruta(ArchivosCSV.INVENTARIO))) {
            if (fila.length < 8 || fila[0].equalsIgnoreCase("idProducto")) {
                continue;
            }
            try {
                if (Integer.parseInt(fila[7]) <= STOCK_CRITICO) {
                    resultado.add(new Producto(fila[0], fila[1], Double.parseDouble(fila[5]),
                            Double.parseDouble(fila[6]), fila[4], Integer.parseInt(fila[7]), fila[2], fila[3]));
                }
            } catch (NumberFormatException ignored) {
                // Omite producto cuyo registro numérico no es válido.
            }
        }
        return Collections.unmodifiableList(resultado);
    }

    public void consultarVentasPorRangoFechas(LocalDate inicio, LocalDate fin) {
        if (inicio == null || fin == null || inicio.isAfter(fin)) {
            return;
        }
        for (String[] fila : motorCSV.leerCSV(ruta(ArchivosCSV.VENTAS))) {
            if (fila.length <= 10 || !fila[2].equalsIgnoreCase("CONFIRMADA")) {
                continue;
            }
            try {
                LocalDate fecha = LocalDate.parse(fila[10].substring(0, 10));
                if (!fecha.isBefore(inicio) && !fecha.isAfter(fin)) {
                    System.out.println("Venta " + fila[0] + " | " + fila[4] + " | $" + fila[9] + " | " + fecha);
                }
            } catch (RuntimeException ignored) {
                // Omite fila cuya fecha no respete el esquema.
            }
        }
    }

    public boolean exportarReporteExcelOCSV(String ruta) {
        return motorCSV.exportarReporte(ruta);
    }

    private boolean escribirEstadoCaja(String estado, BigDecimal saldoInicial, String apertura) {
        List<String[]> filas = new ArrayList<>();
        filas.add(new String[]{"estado", "fechaApertura", "fechaCierre", "ciEmpleado", "saldoInicial"});
        filas.add(new String[]{estado,
                apertura == null ? "" : apertura,
                estado.equals("CERRADA") ? LocalDateTime.now().toString() : "",
                getCi(),
                saldoInicial == null ? "" : saldoInicial.toPlainString()});
        return motorCSV.escribirCSV(ruta(ArchivosCSV.CAJA), filas, false);
    }

    private String valorCaja(List<String[]> filas, String columna) {
        if (filas.size() < 2 || filas.get(0) == null || filas.get(1) == null) {
            return "";
        }
        String[] cabecera = filas.get(0);
        for (int i = 0; i < cabecera.length; i++) {
            if (cabecera[i] != null && cabecera[i].equalsIgnoreCase(columna)) {
                String[] fila = filas.get(1);
                return i < fila.length && fila[i] != null ? fila[i] : "";
            }
        }
        return "";
    }

    private BigDecimal parsearMonto(String valor) {
        if (valor == null || valor.isBlank()) {
            return null;
        }
        try {
            return CajaVendedor.normalizarMonto(
                    new BigDecimal(valor.trim().replace(',', '.')));
        } catch (NumberFormatException | ArithmeticException e) {
            return null;
        }
    }

    private boolean esCajeroRegistrado(String ciVendedor) {
        if (ciVendedor == null || ciVendedor.isBlank()) {
            return false;
        }
        for (String[] fila : motorCSV.leerCSV(ruta(ArchivosCSV.EMPLEADOS))) {
            if (fila.length > 2 && fila[0].equalsIgnoreCase(ciVendedor.trim())
                    && fila[2].equalsIgnoreCase(Rol.CAJERO.name())) {
                return true;
            }
        }
        return false;
    }

    private boolean eliminarPorClave(String archivo, String clave) {
        if (vacio(clave)) {
            return false;
        }
        return motorCSV.eliminarFilaPorClave(ruta(archivo), 0, clave);
    }

    private boolean existeValor(List<String[]> filas, int columna, String valor) {
        for (int i = 1; i < filas.size(); i++) {
            if (filas.get(i).length > columna && filas.get(i)[columna].equalsIgnoreCase(valor)) {
                return true;
            }
        }
        return false;
    }

    private List<String[]> leerConCabecera(String archivo, String[] cabecera) {
        List<String[]> filas = motorCSV.leerCSV(ruta(archivo));
        if (filas.isEmpty()) {
            filas.add(cabecera.clone());
        }
        return filas;
    }

    private boolean existeProveedor(String codigo) {
        return existeValor(motorCSV.leerCSV(ruta(ArchivosCSV.PROVEEDORES)), 0, codigo);
    }

    private String generarIdentificador(String archivo, String prefijo) {
        List<String[]> filas = motorCSV.leerCSV(ruta(archivo));
        String identificador;
        do {
            identificador = prefijo + "-" + UUID.randomUUID()
                    .toString().substring(0, 8).toUpperCase(java.util.Locale.ROOT);
        } while (existeValor(filas, 0, identificador));
        return identificador;
    }

    private Producto leerProducto(String codigo) {
        for (String[] fila : motorCSV.leerCSV(ruta(ArchivosCSV.INVENTARIO))) {
            if (fila.length >= 8 && fila[0].equalsIgnoreCase(codigo)) {
                try {
                    return new Producto(fila[0], fila[1], Double.parseDouble(fila[5]), Double.parseDouble(fila[6]),
                            fila[4], Integer.parseInt(fila[7]), fila[2], fila[3]);
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    private String[] filaProducto(Producto producto) {
        return new String[]{producto.getIdProducto(), producto.getNombre(), producto.getMarca(), producto.getCategoria(),
                producto.getDescripcion(), String.format(java.util.Locale.ROOT, "%.2f", producto.getPrecioEntrada()),
                String.format(java.util.Locale.ROOT, "%.2f", producto.getPrecioVenta()),
                String.valueOf(producto.getStock())};
    }

    private boolean productoValido(Producto producto) {
        return producto != null && !vacio(producto.getIdProducto()) && !vacio(producto.getNombre())
                && producto.getStock() >= 0 && Double.isFinite(producto.getPrecioEntrada())
                && Double.isFinite(producto.getPrecioVenta())
                && producto.getPrecioEntrada() > 0 && producto.getPrecioVenta() > producto.getPrecioEntrada()
                && ValidadorDatos.textoValido(producto.getNombre())
                && ValidadorDatos.textoValido(producto.getMarca())
                && ValidadorDatos.textoValido(producto.getCategoria())
                && ValidadorDatos.textoValido(producto.getDescripcion());
    }

    private String ruta(String archivo) {
        return motorCSV.rutaDatos(archivo).toString();
    }

    private Path directorioDatos() {
        return Paths.get(ruta("")).normalize();
    }

    private String valor(String[] fila, int indice, String porDefecto) {
        return fila.length > indice ? fila[indice] : porDefecto;
    }

    private boolean vacio(String valor) {
        return valor == null || valor.isBlank();
    }
}