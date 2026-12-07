import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Scanner;

import models.Producto;
import services.ValidadorDatos;
import services.Verificador;
import user.Almacen;
import user.Empleado;
import user.Administrador;
import user.Rol;
import user.Vendedor;

/** Punto de entrada de la aplicación de inventario y ventas. */
public class Main {

    public static void main(String[] args) {
        try (Scanner scanner = new Scanner(System.in)) {
            Verificador verificador = new Verificador();
            System.out.println("=== SISTEMA DE INVENTARIO Y VENTAS ===");
            while (true) {
                Rol rol = seleccionarRol(scanner);
                if (rol == null) {
                    return;
                }

                Empleado operador = autenticar(scanner, verificador, rol);
                if (operador == null) {
                    continue;
                }

                System.out.println("Sesion iniciada: " + operador.getNombre() + " (" + operador.getRol() + ")");
                switch (operador.getRol()) {
                    case ADMINISTRADOR -> menuAdministrador(scanner, (Administrador) operador);
                    case CAJERO -> menuVendedor(scanner, (Vendedor) operador);
                    case ALMACENERO -> menuAlmacen(scanner, (Almacen) operador);
                }
            }
        }
    }

    private static Empleado autenticar(Scanner scanner, Verificador verificador, Rol rol) {
        for (int intento = 1; intento <= 5; intento++) {
            if (!scanner.hasNextLine()) {
                return null;
            }
            String nombre = leerTexto(scanner, "Nombre de usuario: ");
            String contrasena = leerTextoExacto(scanner, "Contrasena: ");
            Empleado operador = verificador.iniciarSesion(nombre, contrasena, rol);
            if (operador != null) {
                return operador;
            }
            int restantes = 5 - intento;
            if (restantes > 0) {
                System.out.println("Credenciales incorrectas. Intentos restantes: " + restantes);
            } else {
                System.out.println("Se agotaron los 5 intentos. Volviendo a seleccionar el rol.");
            }
        }
        return null;
    }

    private static Rol seleccionarRol(Scanner scanner) {
        while (true) {
            if (!scanner.hasNextLine()) {
                return null;
            }
            System.out.println("Tipo de operador: 1) Administrador  2) Cajero  3) Almacen  g) Modo GUI  0) Salir del sistema");
            String seleccion = leerTexto(scanner, "> ").trim().toLowerCase();
            switch (seleccion) {
                case "1", "admin", "administrador", "adm" -> { return Rol.ADMINISTRADOR; }
                case "2", "cajero", "vendedor" -> { return Rol.CAJERO; }
                case "3", "almacen", "almacenero" -> { return Rol.ALMACENERO; }
                case "g", "gui", "grafico", "ventana" -> {
                    lanzarGUI();
                    return null;
                }
                case "0", "salir" -> { return null; }
                default -> System.out.println("Seleccion no valida.");
            }
        }
    }

    private static void lanzarGUI() {
        try {
            com.overbyte.Main.main(new String[]{});
        } catch (Exception e) {
            System.out.println("No se pudo iniciar la interfaz grafica.");
            e.printStackTrace();
        }
    }

    private static void menuAdministrador(Scanner scanner, Administrador gestor) {
        boolean activo = true;
        while (activo) {
                System.out.println("""
                    ADMINISTRADOR | 1 Abrir caja | 2 Cerrar caja | 3 Ventas diarias
                    4 Inventario | 5 Alta empleado | 6 Baja empleado | 7 Alta proveedor
                    8 Baja proveedor | 9 Baja producto | 10 Entradas CSV/TXT
                    11 Entradas de hoy | 12 Fondo de cambio por cajero | 0 Cerrar sesion
                    """);
            switch (leerEntero(scanner, "> ")) {
                case 1 -> informar(gestor.abrirCaja());
                case 2 -> {
                    boolean cerrada = gestor.cerrarCaja();
                    informar(cerrada);
                    if (cerrada) {
                        System.out.println("La caja esta cerrada.");
                    }
                }
                case 3 -> gestor.verVentasEIngresosDiarios();
                case 4 -> gestor.verInventario();
                case 5 -> altaEmpleado(scanner, gestor);
                case 6 -> {
            String ci = leerTexto(scanner, "CI del empleado: ");
            if (ci.equalsIgnoreCase("ADM-001") || ci.equalsIgnoreCase("ADM-002")) {
                System.out.println("No se puede eliminar al ultimo administrador.");
            } else {
                informar(gestor.eliminarEmpleado(ci));
            }
        }
                case 7 -> altaProveedor(scanner, gestor);
                case 8 -> informar(gestor.eliminarProveedor(leerTexto(scanner, "ID del proveedor: ")));
        case 9 -> informar(gestor.eliminarProducto(leerTexto(scanner, "ID del producto: ")));
        case 10 -> informar(gestor.ingresarEntradasDesdeCSV(leerTexto(scanner, "Ruta del CSV/TXT: ")));
        case 11 -> gestor.verAnalisisEntradasDiarias();
        case 12 -> administrarFondoCambio(scanner, gestor);
                case 0 -> activo = false;
                default -> System.out.println("Opcion no valida.");
            }
        }
    }

    private static void administrarFondoCambio(Scanner scanner, Administrador administrador) {
        List<String[]> cajeros = administrador.listarCajeros();
        if (cajeros.isEmpty()) {
            System.out.println("No hay cajeros registrados.");
            return;
        }
        System.out.println("--- CAJEROS ---");
        for (String[] cajero : cajeros) {
            System.out.println(cajero[0] + " | " + cajero[1]);
        }
        String ci = leerTexto(scanner, "CI del cajero: ");
        BigDecimal saldo = administrador.consultarSaldoFondoCambio(ci);
        if (saldo == null) {
            System.out.println("El CI no corresponde a un cajero registrado.");
            return;
        }
        System.out.printf(java.util.Locale.ROOT, "Fondo disponible para vueltos: $%.2f%n",
        saldo.doubleValue());
        for (String[] movimiento : administrador.consultarMovimientosFondoCambio(ci)) {
            if (movimiento[2].equals("VENTA")) {
        System.out.printf(java.util.Locale.ROOT,
                "VENTA %s | Total: $%s | Recibido: $%s | Vuelto: $%s | Fondo: $%s%n",
                movimiento[3], movimiento[4], movimiento[5], movimiento[6], movimiento[7]);
            } else {
        System.out.printf("Movimiento %s | Variacion del fondo: $%s | Admin: %s | %s%n",
                movimiento[2], movimiento[7], movimiento[8], movimiento[9]);
            }
        }
        boolean asignado = administrador.tieneAsignacionFondoCambio(ci);
        int operacion;
        if (!asignado) {
            operacion = 1;
            System.out.println("Se registrara la asignacion inicial del fondo.");
        } else {
            operacion = leerEntero(scanner, "1 Reponer fondo | 2 Retirar/conciliar: ");
            if (operacion != 1 && operacion != 2) {
        System.out.println("Operacion no valida.");
        return;
            }
        }
        BigDecimal monto = leerMontoPositivo(scanner, "Importe del movimiento: ");
        boolean actualizado = !asignado
        ? administrador.asignarFondoCambio(ci, monto)
        : operacion == 1
            ? administrador.reponerFondoCambio(ci, monto)
            : administrador.retirarFondoCambio(ci, monto);
        informar(actualizado);
        if (actualizado) {
            System.out.printf(java.util.Locale.ROOT, "Nuevo fondo disponible: $%.2f%n",
            administrador.consultarSaldoFondoCambio(ci).doubleValue());
        }
    }

    private static void menuAlmacen(Scanner scanner, Almacen almacen) {
        boolean activo = true;
        while (activo) {
                System.out.println("""
                    ALMACEN | 1 Producto nuevo | 2 Recibir producto existente
                    3 Importar entradas CSV/TXT | 0 Cerrar sesion
                    """);
            switch (leerEntero(scanner, "> ")) {
                case 1 -> {
                    Producto producto = pedirProducto(scanner);
                    informar(productoValidoParaAlta(producto) && almacen.ingresarProductoNuevo(producto));
                }
                case 2 -> {
                    String id = leerTexto(scanner, "ID del producto: ");
                    int cantidad = leerEntero(scanner, "Cantidad recibida: ");
                    informar(almacen.ingresarProductoExistente(id, cantidad));
                }
                case 3 -> informar(almacen.ingresarEntradaDesdeArchivo(leerTexto(scanner, "Ruta del CSV/TXT: ")));
                case 0 -> activo = false;
                default -> System.out.println("Opcion no valida.");
            }
        }
    }

    private static void menuVendedor(Scanner scanner, Vendedor vendedor) {
        boolean activo = true;
        while (activo) {
            System.out.printf(java.util.Locale.ROOT,
                    "Ventas acumuladas: $%.2f | Fondo para vueltos: $%.2f%n",
                    vendedor.getTotalVentasConfirmadas().doubleValue(),
                    vendedor.getSaldoFondoCambio().doubleValue());
                System.out.println("""
                    CAJERO | 1 Nueva proforma/venta | 2 Importar orden CSV/TXT
                        3 Buscar nombre o marca | 4 Consultar garantia | 0 Cerrar sesion
                    """);
            switch (leerEntero(scanner, "> ")) {
                case 1 -> crearVenta(scanner, vendedor);
                case 2 -> informar(vendedor.ingresarOrdenDesdeArchivo(leerTexto(scanner, "Ruta del CSV/TXT: ")));
                case 3 -> System.out.println(vendedor.buscarPorRazon(leerTexto(scanner, "Nombre o marca: ")));
                case 4 -> consultarGarantia(scanner, vendedor);
                case 0 -> activo = false;
                default -> System.out.println("Opcion no valida.");
            }
        }
    }

    private static void crearVenta(Scanner scanner, Vendedor vendedor) {
        String cliente = leerTextoExacto(scanner, "Nombre del cliente para la factura: ");
        if (cliente.isEmpty()) {
            System.out.println("El nombre del cliente es obligatorio.");
            return;
        }
        if (cliente.isBlank()) {
            System.out.println("El nombre del cliente no puede estar vacio.");
            return;
        }
        if (!ValidadorDatos.nombreCompletoClienteValido(cliente)) {
            System.out.println("Ingrese al menos dos palabras válidas: nombre y apellido.");
            return;
        }
        Map<String, Integer> productos = new LinkedHashMap<>();
        while (true) {
            mostrarCarrito(vendedor, productos);
            System.out.println("1 Anadir producto | 2 Generar venta | 3 Generar proforma"
                    + " | 4 Eliminar producto | 5 Cambiar cantidad | 0 Cancelar");
            switch (leerEntero(scanner, "> ")) {
                case 1 -> anadirAlCarrito(scanner, vendedor, productos);
                case 2 -> {
                    if (productos.isEmpty()) {
                        System.out.println("Anada al menos un producto antes de vender.");
                    } else if (!Verificador.isCajaAbierta()) {
                        System.out.println("La caja esta cerrada. Un administrador debe abrirla para confirmar ventas.");
                    } else {
                        String ciCliente = leerTexto(scanner, "CI o documento del cliente: ");
                        String telefonoCliente = leerTexto(scanner, "Telefono de contacto: ");
                        if (!ValidadorDatos.ciValida(ciCliente) || !ValidadorDatos.telefonoValido(telefonoCliente)) {
                            System.out.println("CI y telefono son obligatorios; el telefono debe tener entre 7 y 15 digitos.");
                            continue;
                        }
                        BigDecimal total = vendedor.calcularTotalVenta(productos);
                        if (total == null || total.signum() <= 0) {
                            System.out.println("No se pudo calcular el total de la venta.");
                            continue;
                        }
                        BigDecimal recibido = leerMontoEfectivo(scanner, total,
                                vendedor.getSaldoFondoCambio());
                        if (recibido == null) {
                            return;
                        }
                        String idOrden = vendedor.generarOrdenDeVenta(
                                cliente, ciCliente, telefonoCliente, productos);
                        if (idOrden == null) {
                            System.out.println("No se genero la venta: revise los productos y el stock disponible.");
                        } else if (!vendedor.confirmarVenta(idOrden, recibido)) {
                            System.out.println("La venta no se confirmo. La proforma queda pendiente.");
                        } else {
                            System.out.printf(java.util.Locale.ROOT,
                                    "Recibido: $%.2f | Vuelto: $%.2f%n",
                                    recibido.doubleValue(), recibido.subtract(total).doubleValue());
                        }
                        return;
                    }
                }
                case 3 -> {
                    if (productos.isEmpty()) {
                        System.out.println("Anada al menos un producto para generar la proforma.");
                        continue;
                    }
                    String idOrden = vendedor.generarOrdenDeVenta(cliente, productos);
                    if (idOrden == null) {
                        System.out.println("No se genero la proforma: revise los productos y el stock disponible.");
                    } else {
                        imprimirProforma(vendedor, idOrden, cliente, productos);
                    }
                    return;
                }
                case 4 -> eliminarDelCarrito(scanner, vendedor, productos);
                case 5 -> cambiarCantidadCarrito(scanner, vendedor, productos);
                case 0 -> {
                    System.out.println("Carrito cancelado; no se guardo una venta ni una proforma.");
                    return;
                }
                default -> System.out.println("Opcion no valida.");
            }
        }
    }

    private static void mostrarCarrito(Vendedor vendedor, Map<String, Integer> productos) {
        System.out.println("--- CARRITO DE COMPRA ---");
        if (productos.isEmpty()) {
            System.out.println("(vacio)");
            return;
        }
        double total = 0;
        for (Map.Entry<String, Integer> linea : productos.entrySet()) {
            Producto producto = vendedor.buscarEnInventario(linea.getKey());
            if (producto == null) {
                System.out.println(linea.getKey() + " | producto ya no disponible");
                continue;
            }
            double precio = precioUnitario(vendedor, producto);
            double subtotal = precio * linea.getValue();
            total += subtotal;
            System.out.printf(java.util.Locale.ROOT, "%s | %s | %d x $%.2f = $%.2f%n",
                    producto.getIdProducto(), producto.getNombre(), linea.getValue(), precio, subtotal);
        }
        System.out.printf(java.util.Locale.ROOT, "Total estimado: $%.2f%n", total);
    }

    private static void anadirAlCarrito(Scanner scanner, Vendedor vendedor, Map<String, Integer> productos) {
        String busqueda = leerTexto(scanner, "Buscar producto por ID, nombre o marca: ");
        Producto producto = vendedor.buscarEnInventario(busqueda);
        if (producto == null) {
            System.out.println("No se encontro el producto.");
            return;
        }
        int actual = productos.getOrDefault(producto.getIdProducto(), 0);
        System.out.println(producto.getIdProducto() + " | " + producto.getNombre()
                + " | Stock disponible: " + producto.getStock() + " | En carrito: " + actual);
        int cantidad = leerEntero(scanner, "Cantidad a anadir: ");
        if (cantidad <= 0 || actual + cantidad > producto.getStock()) {
            System.out.println("Cantidad invalida o superior al stock disponible; no se modifico el carrito.");
            return;
        }
        productos.merge(producto.getIdProducto(), cantidad, Integer::sum);
    }

    private static void eliminarDelCarrito(Scanner scanner, Vendedor vendedor, Map<String, Integer> productos) {
        String busqueda = leerTexto(scanner, "ID, nombre o marca del producto a eliminar: ");
        Producto producto = vendedor.buscarEnInventario(busqueda);
        if (producto != null && productos.remove(producto.getIdProducto()) != null) {
            System.out.println("Producto eliminado del carrito.");
        } else {
            System.out.println("Ese producto no esta en el carrito.");
        }
    }

    private static void cambiarCantidadCarrito(Scanner scanner, Vendedor vendedor, Map<String, Integer> productos) {
        String busqueda = leerTexto(scanner, "ID, nombre o marca del producto: ");
        Producto producto = vendedor.buscarEnInventario(busqueda);
        if (producto == null || !productos.containsKey(producto.getIdProducto())) {
            System.out.println("Ese producto no esta en el carrito.");
            return;
        }
        int cantidad = leerEntero(scanner, "Nueva cantidad (0 elimina el producto): ");
        if (cantidad == 0) {
            productos.remove(producto.getIdProducto());
        } else if (cantidad < 0 || cantidad > producto.getStock()) {
            System.out.println("Cantidad invalida o superior al stock disponible.");
        } else {
            productos.put(producto.getIdProducto(), cantidad);
        }
    }

    private static void imprimirProforma(Vendedor vendedor, String idOrden, String cliente,
                                         Map<String, Integer> productos) {
        System.out.println("=== PROFORMA ===");
        System.out.println("Orden: " + idOrden + " | Cliente: " + cliente);
        for (Map.Entry<String, Integer> linea : productos.entrySet()) {
            Producto producto = vendedor.buscarEnInventario(linea.getKey());
            if (producto != null) {
                double precio = precioUnitario(vendedor, producto);
                System.out.printf(java.util.Locale.ROOT, "%s x%d | Unitario: $%.2f | Subtotal: $%.2f%n",
                        producto.getNombre(), linea.getValue(), precio, precio * linea.getValue());
            }
        }
        System.out.printf(java.util.Locale.ROOT, "Total cotizado: $%.2f%n", totalCarrito(vendedor, productos));
        System.out.println("La proforma no es una factura final y no descuenta inventario.");
    }

    private static double totalCarrito(Vendedor vendedor, Map<String, Integer> productos) {
        double total = 0;
        for (Map.Entry<String, Integer> linea : productos.entrySet()) {
            Producto producto = vendedor.buscarEnInventario(linea.getKey());
            if (producto != null) {
                total += precioUnitario(vendedor, producto) * linea.getValue();
            }
        }
        return total;
    }

    private static double precioUnitario(Vendedor vendedor, Producto producto) {
        return producto.getPrecioVenta();
    }

    private static void consultarGarantia(Scanner scanner, Vendedor vendedor) {
        String referencia = leerTexto(scanner, "Codigo de garantia, ID de venta u orden: ");
        for (String resultado : vendedor.consultarGarantia(referencia)) {
            System.out.println(resultado);
        }
    }


    private static void altaEmpleado(Scanner scanner, Administrador gestor) {
        String ci = leerTexto(scanner, "CI (8 o 9 digitos): ");
        String nombre = leerTexto(scanner, "Nombre: ");
        String contrasena = leerTextoExacto(scanner, "Contrasena: ");
        Rol rol = seleccionarRol(scanner);
        if (nombre.isBlank()) {
            System.out.println("El nombre del empleado es obligatorio.");
            informar(false);
            return;
        }
        boolean valido = ValidadorDatos.ciEmpleadoValida(ci)
                && ValidadorDatos.nombreEmpleadoValido(nombre) && contrasena.length() >= 6;
        informar(valido && gestor.anadirEmpleado(new Empleado(ci, nombre, contrasena, rol)));
    }

    private static void altaProveedor(Scanner scanner, Administrador gestor) {
        String id = leerTexto(scanner, "ID del proveedor: ");
        String nombre = leerTexto(scanner, "Nombre del proveedor: ");
        String contactoTexto = leerTexto(scanner, "Telefono/contacto numerico: ");
        if (nombre.isBlank()) {
            System.out.println("El nombre del proveedor es obligatorio.");
            informar(false);
            return;
        }
        if (contactoTexto.isBlank()) {
            System.out.println("El contacto del proveedor es obligatorio.");
            informar(false);
            return;
        }
        if (id.isBlank()) {
            System.out.println("El codigo del proveedor es obligatorio.");
            informar(false);
            return;
        }
        if (!ValidadorDatos.codigoProveedorValido(id)) {
            System.out.println("El codigo del proveedor no tiene un formato valido.");
            informar(false);
            return;
        }
        if (!ValidadorDatos.nombreProveedorValido(nombre)) {
            System.out.println("El nombre debe contener al menos tres letras y no incluir simbolos invalidos.");
            informar(false);
            return;
        }
        if (!contactoTexto.matches("\\d+")) {
            System.out.println("El contacto debe contener solo numeros.");
            informar(false);
            return;
        }
        if (contactoTexto.length() < 7) {
            System.out.println("El telefono debe tener al menos siete digitos.");
            informar(false);
            return;
        }
        if (contactoTexto.length() > 10) {
            System.out.println("El telefono no debe superar diez digitos.");
            informar(false);
            return;
        }
        final int contacto;
        try {
            contacto = Integer.parseInt(contactoTexto);
        } catch (NumberFormatException e) {
            System.out.println("El telefono excede el maximo numerico que admite el sistema.");
            informar(false);
            return;
        }
        if (!ValidadorDatos.telefonoValido(contacto)) {
            System.out.println("El telefono debe ser un numero positivo valido.");
            informar(false);
            return;
        }
        if (!gestor.anadirProveedor(new models.Proveedor(nombre, id, contacto))) {
            System.out.println("No se pudo guardar: el codigo puede estar duplicado.");
            informar(false);
            return;
        }
        informar(true);
    }

    private static Producto pedirProducto(Scanner scanner) {
        String id = leerTexto(scanner, "ID: ");
        String nombre = leerTexto(scanner, "Nombre: ");
        String marca = leerTexto(scanner, "Marca: ");
        String categoria = leerTexto(scanner, "Categoria: ");
        String descripcion = leerTexto(scanner, "Descripcion: ");
        double costo = leerDecimal(scanner, "Precio de entrada: ");
        double venta = leerDecimal(scanner, "Precio de venta: ");
        int stock = leerEntero(scanner, "Stock inicial: ");
        return new Producto(id, nombre, costo, venta, descripcion, stock, marca, categoria);
    }

    private static boolean productoValidoParaAlta(Producto producto) {
        if (producto == null || producto.getIdProducto() == null
                || producto.getIdProducto().length() < 2
                || !producto.getIdProducto().matches("[A-Za-z0-9-]+")
                || !ValidadorDatos.textoValido(producto.getNombre())
                || !ValidadorDatos.textoValido(producto.getMarca()) || !ValidadorDatos.textoValido(producto.getCategoria())
                || producto.getDescripcion() == null || producto.getDescripcion().isBlank()
                || producto.getStock() <= 0 || !Double.isFinite(producto.getPrecioEntrada())
                || !Double.isFinite(producto.getPrecioVenta())
                || producto.getPrecioEntrada() <= 0 || producto.getPrecioVenta() <= producto.getPrecioEntrada()) {
            if (producto == null || producto.getNombre() == null || producto.getNombre().isBlank()) {
                System.out.println("El nombre del producto es obligatorio.");
            }
            return false;
        }
        return true;
    }


    private static String leerTexto(Scanner scanner, String mensaje) {
        return leerTextoExacto(scanner, mensaje).trim();
    }

    private static String leerTextoExacto(Scanner scanner, String mensaje) {
        System.out.print(mensaje);
        return scanner.hasNextLine() ? scanner.nextLine() : "";
    }

    private static int leerEntero(Scanner scanner, String mensaje) {
        while (true) {
            if (!scanner.hasNextLine()) {
                return 0;
            }
            try {
                return Integer.parseInt(leerTexto(scanner, mensaje));
            } catch (NumberFormatException e) {
                System.out.println("Ingrese un numero entero.");
            }
        }
    }

    private static double leerDecimal(Scanner scanner, String mensaje) {
        while (true) {
            if (!scanner.hasNextLine()) {
                return Double.NaN;
            }
            try {
                double valor = Double.parseDouble(leerTexto(scanner, mensaje));
                if (!Double.isFinite(valor)) {
                    throw new NumberFormatException();
                }
                return valor;
            } catch (NumberFormatException e) {
                System.out.println("Ingrese un numero valido.");
            }
        }
    }

    private static BigDecimal leerMontoPositivo(Scanner scanner, String mensaje) {
        while (scanner.hasNextLine()) {
            try {
                BigDecimal monto = new BigDecimal(leerTexto(scanner, mensaje).replace(',', '.'))
                        .setScale(2, RoundingMode.UNNECESSARY);
                if (monto.signum() > 0) {
                    return monto;
                }
            } catch (NumberFormatException | ArithmeticException e) {
                System.out.println("Ingrese un importe positivo con hasta dos decimales.");
                continue;
            }
            System.out.println("Ingrese un importe positivo con hasta dos decimales.");
        }
        return null;
    }

    private static BigDecimal leerMontoEfectivo(Scanner scanner, BigDecimal total, BigDecimal fondoCambio) {
        while (scanner.hasNextLine()) {
            String entrada = leerTexto(scanner, "Monto recibido en efectivo: ").replace(',', '.');
            try {
                BigDecimal recibido = new BigDecimal(entrada).setScale(2, RoundingMode.UNNECESSARY);
                if (recibido.signum() < 0 || recibido.compareTo(total) < 0) {
                    System.out.println("El monto recibido debe cubrir el total de la venta.");
                    continue;
                }
                BigDecimal vuelto = recibido.subtract(total);
                if (vuelto.compareTo(fondoCambio) > 0) {
                    System.out.printf(java.util.Locale.ROOT,
                            "Fondo insuficiente: vuelto $%.2f, disponible $%.2f.%n",
                            vuelto.doubleValue(), fondoCambio.doubleValue());
                    continue;
                }
                return recibido;
            } catch (NumberFormatException | ArithmeticException e) {
                System.out.println("Ingrese un monto valido con hasta dos decimales.");
            }
        }
        return null;
    }

    private static void informar(boolean resultado) {
        System.out.println(resultado ? "Operacion realizada." : "No se pudo completar la operacion.");
    }
}