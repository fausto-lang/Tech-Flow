package com.overbyte.controllers;

import config.ArchivosCSV;
import com.overbyte.Navegador;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.FileChooser;
import javafx.stage.Stage;
import models.CompraCliente;
import models.Producto;
import user.Empleado;
import user.Vendedor;
import services.MotorCSV;
import services.ValidadorDatos;

import java.nio.file.Path;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class VendedorController {

    private static final int PRODUCTOS_POR_PAGINA = 50;

    @FXML
    private TextField campoBusqueda;

    @FXML
    private TextField campoCliente;
    @FXML
    private TextField campoCiCliente;
    @FXML
    private TextField campoTelefonoCliente;

    @FXML
    private Label estadoCliente;
    @FXML
    private Label estadoCiCliente;
    @FXML
    private Label estadoTelefonoCliente;

    @FXML
    private Label lblTotalCarrito;

    @FXML
    private Label etiquetaVendedor;

    @FXML
    private Label mensaje;

    @FXML
    private Label lblTituloSeccion;

    @FXML
    private Label lblResumenCaja;

    @FXML
    private VBox vistaNuevaVenta;


    @FXML
    private VBox vistaCarrito;

    @FXML
    private Button navNuevaVenta;

    @FXML
    private Button navCarrito;

    @FXML
    private Button navCerrarSesion;

    @FXML
    private VBox tablaProductos;

    @FXML
    private Label lblPaginacionProductos;

    @FXML
    private Button btnPaginaAnterior;

    @FXML
    private Button btnPaginaSiguiente;

    @FXML
    private VBox tablaCarrito;

    private Empleado empleado;
    private Vendedor vendedor;
    private MotorCSV motorCSV;

    private final Map<String, Integer> carrito = new LinkedHashMap<>();
    private final List<Producto> catalogoProductos = new ArrayList<>();
    private int paginaProductos;

    public void setEmpleado(Empleado empleado) {
        this.empleado = empleado;
        this.vendedor = new Vendedor(
            empleado.getCi(),
            empleado.getNombre(),
            empleado.getContrasena()
        );
        this.motorCSV = new MotorCSV();
        etiquetaVendedor.setText("Cajero: " + empleado.getNombre());
        actualizarResumenCaja();
        recargarCatalogoProductos();
    }

    @FXML
    private void initialize() {
        mostrarMensaje("");
        inicializarValidacionesCliente();
        campoBusqueda.textProperty().addListener((observable, anterior, valor) -> {
            paginaProductos = 0;
            actualizarListaProductos();
        });
        actualizarTotalCarrito();
        AyudasUI.animarNavegacion(navNuevaVenta);
        AyudasUI.animarNavegacion(navCarrito);
        AyudasUI.animarNavegacion(navCerrarSesion);
        mostrarNuevaVenta();
        if (empleado != null) {
            etiquetaVendedor.setText("Cajero: " + empleado.getNombre());
        }
        if (vendedor != null) {
            actualizarResumenCaja();
        }
    }

    @FXML
    private void mostrarNuevaVenta() {
        mostrarSeccion(vistaNuevaVenta, navNuevaVenta, "Nueva venta");
        if (vendedor != null) {
            recargarCatalogoProductos();
        }
    }

    @FXML
    private void mostrarCarrito() {
        mostrarSeccion(vistaCarrito, navCarrito, "Carrito");
    }

    private void mostrarSeccion(VBox vista, Button pestana, String titulo) {
        vistaNuevaVenta.setVisible(vista == vistaNuevaVenta);
        vistaNuevaVenta.setManaged(vista == vistaNuevaVenta);
        vistaCarrito.setVisible(vista == vistaCarrito);
        vistaCarrito.setManaged(vista == vistaCarrito);
        lblTituloSeccion.setText(titulo);
        navNuevaVenta.getStyleClass().remove("nav-button-activo");
        navCarrito.getStyleClass().remove("nav-button-activo");
        if (!pestana.getStyleClass().contains("nav-button-activo")) {
            pestana.getStyleClass().add("nav-button-activo");
        }
    }


    /* ===================== BUSCAR PRODUCTOS ===================== */

    @FXML
    private void buscarProducto() {
        paginaProductos = 0;
        actualizarListaProductos();
    }

    private void recargarCatalogoProductos() {
        catalogoProductos.clear();
        if (vendedor != null) {
            catalogoProductos.addAll(vendedor.listarProductos());
        }
        paginaProductos = 0;
        actualizarListaProductos();
    }

    private void actualizarListaProductos() {
        tablaProductos.getChildren().clear();
        mostrarMensaje("");

        if (vendedor == null) {
            return;
        }

        String termino = campoBusqueda.getText() == null
                ? "" : campoBusqueda.getText().trim().toLowerCase(Locale.ROOT);
        List<Producto> resultados = new ArrayList<>();
        for (Producto producto : catalogoProductos) {
            if (termino.isEmpty()
                    || producto.getIdProducto().toLowerCase(Locale.ROOT).contains(termino)
                    || producto.getNombre().toLowerCase(Locale.ROOT).contains(termino)
                    || producto.getMarca().toLowerCase(Locale.ROOT).contains(termino)) {
                resultados.add(producto);
            }
        }

        GridPane cabecera = crearCuadriculaProductos();
        cabecera.getStyleClass().add("fila-cabecera");
        agregarCelda(cabecera, new Label("ID"), 0);
        agregarCelda(cabecera, new Label("Nombre"), 1);
        agregarCelda(cabecera, new Label("Marca"), 2);
        agregarCelda(cabecera, new Label("Disponible"), 3);
        agregarCelda(cabecera, new Label("Precio"), 4);
        agregarCelda(cabecera, new Label("Cant."), 5);
        agregarCelda(cabecera, new Label(""), 6);
        tablaProductos.getChildren().add(cabecera);

        int paginas = resultados.isEmpty()
                ? 0 : (resultados.size() - 1) / PRODUCTOS_POR_PAGINA + 1;
        paginaProductos = paginas == 0 ? 0 : Math.min(paginaProductos, paginas - 1);
        actualizarPaginacion(resultados.size(), paginas);

        if (resultados.isEmpty()) {
            mostrarMensaje(termino.isEmpty()
                    ? "No hay productos registrados en el inventario."
                    : "No se encontraron productos.");
            return;
        }

        for (Producto producto : obtenerPaginaProductos(resultados, paginaProductos)) {
            agregarFilaProducto(tablaProductos, producto);
        }
    }

    static List<Producto> obtenerPaginaProductos(List<Producto> productos, int pagina) {
        if (productos.isEmpty() || pagina < 0 || pagina > (productos.size() - 1) / PRODUCTOS_POR_PAGINA) {
            return List.of();
        }
        int inicio = pagina * PRODUCTOS_POR_PAGINA;
        int fin = Math.min(inicio + PRODUCTOS_POR_PAGINA, productos.size());
        return productos.subList(inicio, fin);
    }

    private void actualizarPaginacion(int totalProductos, int paginas) {
        if (totalProductos == 0) {
            lblPaginacionProductos.setText("0 productos");
            btnPaginaAnterior.setDisable(true);
            btnPaginaSiguiente.setDisable(true);
            return;
        }
        lblPaginacionProductos.setText(String.format(Locale.ROOT,
                "Página %d de %d · %d productos", paginaProductos + 1, paginas, totalProductos));
        btnPaginaAnterior.setDisable(paginaProductos == 0);
        btnPaginaSiguiente.setDisable(paginaProductos >= paginas - 1);
    }

    @FXML
    private void paginaAnteriorProductos() {
        if (paginaProductos > 0) {
            paginaProductos--;
            actualizarListaProductos();
        }
    }

    @FXML
    private void paginaSiguienteProductos() {
        paginaProductos++;
        actualizarListaProductos();
    }

    private void agregarFilaProducto(VBox contenedor, Producto producto) {
        GridPane fila = crearCuadriculaProductos();
        fila.getStyleClass().addAll("fila-datos", "venta-producto-fila");

        Label id = new Label(producto.getIdProducto());
        id.getStyleClass().add("venta-producto-id");
        Label nombre = new Label(producto.getNombre());
        nombre.setTooltip(new Tooltip(producto.getNombre()));
        nombre.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
        nombre.getStyleClass().add("venta-producto-nombre");
        Label marca = new Label(producto.getMarca());
        marca.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
        marca.getStyleClass().add("venta-producto-marca");
        Label stock = new Label(String.valueOf(
            producto.getStock() - carrito.getOrDefault(producto.getIdProducto(), 0)
        ));
        stock.getStyleClass().add("venta-stock-disponible");
        Label precio = new Label(String.format(Locale.ROOT, "$%.2f", producto.getPrecioVenta()));
        precio.getStyleClass().add("venta-producto-precio");

        TextField campoCantidad = new TextField("1");
        campoCantidad.setPromptText("Cant.");
        campoCantidad.getStyleClass().add("venta-cantidad");

        Button btnAgregar = new Button("+");
        btnAgregar.setTooltip(new Tooltip("Agregar al carrito"));
        btnAgregar.getStyleClass().add("boton-anadir-carrito");
        btnAgregar.setOnAction(e -> {
            try {
                int cant = Integer.parseInt(campoCantidad.getText().trim());
                if (cant <= 0) {
                    mostrarMensaje("La cantidad debe ser mayor a cero.");
                    return;
                }
                int cantidadEnCarrito = carrito.getOrDefault(producto.getIdProducto(), 0);
                int cantidadDisponible = producto.getStock() - cantidadEnCarrito;
                if (cant > cantidadDisponible) {
                    mostrarAlertaStockInsuficiente(producto, cantidadDisponible);
                    return;
                }
                carrito.merge(producto.getIdProducto(), cant, Integer::sum);
                stock.setText(String.valueOf(
                    producto.getStock() - carrito.get(producto.getIdProducto())
                ));
                actualizarCarrito();
                actualizarTotalCarrito();
                mostrarMensajeExito("Agregado al carrito: " + producto.getNombre());
            } catch (NumberFormatException ex) {
                mostrarMensaje("Cantidad inválida.");
            }
        });

        agregarCelda(fila, id, 0);
        agregarCelda(fila, nombre, 1);
        agregarCelda(fila, marca, 2);
        agregarCelda(fila, stock, 3);
        agregarCelda(fila, precio, 4);
        agregarCelda(fila, campoCantidad, 5);
        agregarCelda(fila, btnAgregar, 6);
        contenedor.getChildren().add(fila);
    }

    private GridPane crearCuadriculaProductos() {
        GridPane cuadricula = new GridPane();
        cuadricula.setAlignment(Pos.CENTER_LEFT);
        cuadricula.setMaxWidth(Double.MAX_VALUE);
        cuadricula.setHgap(10);
        double[] anchos = {11, 21, 14, 18, 12, 10, 14};
        for (double ancho : anchos) {
            ColumnConstraints columna = new ColumnConstraints();
            columna.setPercentWidth(ancho);
            columna.setHgrow(Priority.ALWAYS);
            columna.setMinWidth(0);
            cuadricula.getColumnConstraints().add(columna);
        }
        return cuadricula;
    }

    private void agregarCelda(GridPane cuadricula, Region nodo, int columna) {
        nodo.setMaxWidth(Double.MAX_VALUE);
        GridPane.setHgrow(nodo, Priority.ALWAYS);
        GridPane.setFillWidth(nodo, true);
        cuadricula.add(nodo, columna, 0);
    }

    /* ===================== CARRITO ===================== */

    private void actualizarCarrito() {
        tablaCarrito.getChildren().clear();

        // Cabecera
        GridPane cabecera = crearCuadriculaCarrito();
        cabecera.getStyleClass().add("fila-cabecera");
        agregarCelda(cabecera, new Label("ID"), 0);
        agregarCelda(cabecera, new Label("Producto"), 1);
        agregarCelda(cabecera, new Label("Cant."), 2);
        agregarCelda(cabecera, new Label("Subtotal"), 3);
        agregarCelda(cabecera, new Label(""), 4);
        tablaCarrito.getChildren().add(cabecera);

        double total = 0;
        for (Map.Entry<String, Integer> entrada : carrito.entrySet()) {
            String idProd = entrada.getKey();
            int cantidad = entrada.getValue();
            Producto producto = vendedor.buscarEnInventario(idProd);
            if (producto == null) continue;

            double subtotal = producto.getPrecioVenta() * cantidad;
            total += subtotal;

            GridPane fila = crearCuadriculaCarrito();
            fila.getStyleClass().addAll("fila-datos", "carrito-producto-fila");

            Label id = new Label(idProd);
            Label nombre = new Label(producto.getNombre());
            nombre.setTextOverrun(javafx.scene.control.OverrunStyle.ELLIPSIS);
            nombre.setTooltip(new Tooltip(producto.getNombre()));
            Label cant = new Label(String.valueOf(cantidad));
            Label sub = new Label(String.format(Locale.ROOT, "$%.2f", subtotal));

            Button btnQuitar = new Button("Quitar");
            btnQuitar.setTooltip(new Tooltip("Quitar este producto del carrito"));
            btnQuitar.getStyleClass().add("boton-quitar-linea");
            btnQuitar.setOnAction(e -> {
                carrito.remove(idProd);
                actualizarCarrito();
                actualizarTotalCarrito();
                if (!campoBusqueda.getText().isBlank()) {
                    buscarProducto();
                }
                mostrarMensajeExito("Producto retirado del carrito: " + producto.getNombre());
            });

            agregarCelda(fila, id, 0);
            agregarCelda(fila, nombre, 1);
            agregarCelda(fila, cant, 2);
            agregarCelda(fila, sub, 3);
            agregarCelda(fila, btnQuitar, 4);
            tablaCarrito.getChildren().add(fila);
        }
    }

    private GridPane crearCuadriculaCarrito() {
        GridPane cuadricula = new GridPane();
        cuadricula.setAlignment(Pos.CENTER_LEFT);
        cuadricula.setMaxWidth(Double.MAX_VALUE);
        cuadricula.setHgap(10);
        double[] anchos = {18, 38, 13, 19, 12};
        for (double ancho : anchos) {
            ColumnConstraints columna = new ColumnConstraints();
            columna.setPercentWidth(ancho);
            columna.setHgrow(Priority.ALWAYS);
            columna.setMinWidth(0);
            cuadricula.getColumnConstraints().add(columna);
        }
        return cuadricula;
    }

    private void actualizarTotalCarrito() {
        double total = 0;
        for (Map.Entry<String, Integer> entrada : carrito.entrySet()) {
            Producto p = vendedor.buscarEnInventario(entrada.getKey());
            if (p != null) {
                total += p.getPrecioVenta() * entrada.getValue();
            }
        }
        lblTotalCarrito.setText("Total: " + String.format(Locale.ROOT, "$%.2f", total));
    }

    @FXML
    private void vaciarCarrito() {
        carrito.clear();
        actualizarCarrito();
        actualizarTotalCarrito();
        mostrarMensaje("Carrito vaciado.");
    }

    /* ===================== VENDER ===================== */

    @FXML
    private void confirmarVenta() {
        mostrarMensaje("");
        if (carrito.isEmpty()) {
            mostrarMensaje("El carrito está vacío. Agrega productos primero.");
            return;
        }

        String nombreCliente = validarNombreComprador();
        if (nombreCliente == null || !validarStockCarrito()) {
            return;
        }

        BigDecimal total = vendedor.calcularTotalVenta(carrito);
        if (total == null || total.signum() <= 0) {
            mostrarMensaje("No se pudo calcular el total de la venta.");
            return;
        }
        BigDecimal saldoFondo = vendedor.getSaldoFondoCambio();
        String resumenCobro = String.format(Locale.ROOT,
                "Total: $%.2f | Fondo disponible para vueltos: $%.2f",
                total.doubleValue(), saldoFondo.doubleValue());
        Navegador.pedirTexto("Cobro de venta", resumenCobro, "Monto recibido en efectivo",
                entrada -> procesarCobroVenta(nombreCliente, total, saldoFondo, entrada));
    }

    private void procesarCobroVenta(String nombreCliente, BigDecimal total,
                                    BigDecimal saldoFondo, String entrada) {
        BigDecimal recibido;
        try {
            recibido = new BigDecimal(entrada.trim().replace(',', '.'))
                    .setScale(2, RoundingMode.UNNECESSARY);
        } catch (NumberFormatException | ArithmeticException ex) {
            mostrarMensaje("Ingresa un monto válido con hasta dos decimales.");
            return;
        }
        if (recibido.signum() < 0 || recibido.compareTo(total) < 0) {
            mostrarMensaje("El monto recibido debe cubrir el total de la venta.");
            return;
        }
        BigDecimal vuelto = recibido.subtract(total);
        if (vuelto.compareTo(saldoFondo) > 0) {
            mostrarMensaje(String.format(Locale.ROOT,
                    "Fondo insuficiente para el vuelto de $%.2f. Disponible: $%.2f.",
                    vuelto.doubleValue(), saldoFondo.doubleValue()));
            return;
        }

        String idOrden = vendedor.generarOrdenDeVenta(nombreCliente,
                campoCiCliente.getText(), campoTelefonoCliente.getText(), carrito);
        if (idOrden == null) {
            mostrarMensaje("No se pudo preparar la venta. Verifica los datos y que haya stock.");
            return;
        }

        boolean confirmada = vendedor.confirmarVenta(idOrden, recibido);
        if (confirmada) {
            Map<String, Integer> ventaSnapshot = new LinkedHashMap<>(carrito);
            double totalVenta = totalCarritoDesde(ventaSnapshot);
            mostrarMensajeExito("Venta confirmada: " + idOrden);
            carrito.clear();
            actualizarCarrito();
            actualizarTotalCarrito();
            campoCliente.clear();
            campoCiCliente.clear();
            campoTelefonoCliente.clear();
            actualizarResumenCaja();
            mostrarCuadroVentaConfirmada(idOrden, nombreCliente, ventaSnapshot, totalVenta,
                    recibido, vuelto);
        } else {
            mostrarMensaje("La venta no se confirmó. Verifica el stock y el fondo de cambio; la proforma queda pendiente.");
        }
    }

    private void actualizarResumenCaja() {
        lblResumenCaja.setText(String.format(Locale.ROOT,
                "Ventas acumuladas: $%.2f   |   Fondo para vueltos: $%.2f",
                vendedor.getTotalVentasConfirmadas().doubleValue(),
                vendedor.getSaldoFondoCambio().doubleValue()));
    }

    private double totalCarritoDesde(Map<String, Integer> items) {
        double total = 0;
        for (Map.Entry<String, Integer> e : items.entrySet()) {
            Producto p = vendedor.buscarEnInventario(e.getKey());
            if (p != null) total += p.getPrecioVenta() * e.getValue();
        }
        return total;
    }

    /** Cuadro GUI-only de venta confirmada: Guardar .txt / Cerrar / Esc. */
    private void mostrarCuadroVentaConfirmada(String idOrden, String nombreCliente,
                                              Map<String, Integer> items, double total,
                                              BigDecimal recibido, BigDecimal vuelto) {
        VBox lista = new VBox(6);
        for (Map.Entry<String, Integer> e : items.entrySet()) {
            Producto p = vendedor.buscarEnInventario(e.getKey());
            String nombre = p != null ? p.getNombre() : e.getKey();
            double precio = p != null ? p.getPrecioVenta() : 0;
            Label linea = new Label(e.getValue() + " x " + nombre + "  —  "
                    + String.format(Locale.ROOT, "$%.2f", precio * e.getValue()));
            lista.getChildren().add(linea);
        }
        ScrollPane scroll = new ScrollPane(lista);
        scroll.setFitToWidth(true);
        scroll.setPrefHeight(180);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        Label totalLabel = new Label("Total: " + String.format(Locale.ROOT, "$%.2f", total));
        totalLabel.getStyleClass().add("total-grande");
        Label recibidoLabel = new Label(String.format(Locale.ROOT,
                "Recibido: $%.2f  |  Vuelto: $%.2f", recibido.doubleValue(), vuelto.doubleValue()));
        Button guardar = new Button("GUARDAR .TXT");
        guardar.getStyleClass().add("boton-principal");
        Button cerrar = new Button("Cerrar");
        cerrar.getStyleClass().add("boton-rol");
        guardar.setOnAction(e -> guardarVentaConfirmada(idOrden, nombreCliente, items, total,
                recibido, vuelto));
        cerrar.setOnAction(e -> Navegador.cerrarOverlay());
        HBox botones = new HBox(10, guardar, cerrar);
        botones.setAlignment(Pos.CENTER_RIGHT);
        VBox cuerpo = new VBox(10, scroll, totalLabel, recibidoLabel, botones);
        cuerpo.setMaxWidth(Double.MAX_VALUE);
        Navegador.mostrarOverlay(
                Navegador.tarjeta("Venta confirmada: " + idOrden,
                        "Cliente: " + nombreCliente, cuerpo));
    }

    private void guardarVentaConfirmada(String idOrden, String nombreCliente,
                                        Map<String, Integer> items, double total,
                                        BigDecimal recibido, BigDecimal vuelto) {
        Path ruta = AyudasArchivo.elegirRutaTxt(Navegador.ventana(), "Guardar venta", "venta-" + idOrden + ".txt");
        if (ruta == null) {
            return;
        }
        StringBuilder contenido = new StringBuilder()
                .append("TECH-FLOW | VENTA CONFIRMADA\n")
                .append("Venta: ").append(idOrden).append('\n')
                .append("Cliente: ").append(nombreCliente).append('\n')
                .append("Fecha: ").append(LocalDateTime.now().format(
                        DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"))).append("\n\n");
        for (Map.Entry<String, Integer> e : items.entrySet()) {
            Producto p = vendedor.buscarEnInventario(e.getKey());
            String nombre = p != null ? p.getNombre() : e.getKey();
            double precio = p != null ? p.getPrecioVenta() : 0;
            contenido.append(e.getValue()).append(" x ").append(nombre)
                    .append("  —  ").append(String.format(Locale.ROOT, "$%.2f", precio * e.getValue()))
                    .append('\n');
        }
        contenido.append("\nTOTAL: ").append(String.format(Locale.ROOT, "$%.2f", total))
                .append("\nRECIBIDO: ").append(String.format(Locale.ROOT, "$%.2f", recibido.doubleValue()))
                .append("\nVUELTO: ").append(String.format(Locale.ROOT, "$%.2f", vuelto.doubleValue()));
        if (AyudasArchivo.escribirTxt(ruta, contenido.toString())) {
            Navegador.cerrarOverlay();
            mostrarMensajeExito("Venta guardada en: " + ruta);
        } else {
            mostrarMensaje("No se pudo guardar el TXT de la venta.");
        }
    }

    @FXML
    private void hacerProforma() {
        mostrarMensaje("");
        if (carrito.isEmpty()) {
            mostrarMensaje("El carrito está vacío. Agrega productos primero.");
            return;
        }

        String nombreCliente = validarNombreComprador();
        if (nombreCliente == null || !validarStockCarrito()) {
            return;
        }

        Path ruta = AyudasArchivo.elegirRutaTxt(campoBusqueda.getScene().getWindow(), "Guardar proforma",
            "proforma-" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")) + ".txt");
        if (ruta == null) {
            return;
        }

        String idOrden = vendedor.generarOrdenDeVenta(nombreCliente,
                campoCiCliente.getText(), campoTelefonoCliente.getText(), carrito);
        if (idOrden == null) {
            mostrarMensaje("No se pudo generar la proforma. Verifica los datos y el stock.");
            return;
        }

        String contenidoProforma = crearContenidoProforma(idOrden, nombreCliente);
        if (contenidoProforma == null) {
            mostrarMensaje("La proforma se registró, pero no se encontraron sus productos para exportar.");
            return;
        }

        if (AyudasArchivo.escribirTxt(ruta, contenidoProforma)) {
            mostrarMensajeExito("Proforma " + idOrden + " guardada en: " + ruta);
        } else {
            mostrarMensaje("La proforma se registró, pero no se pudo guardar el TXT.");
        }
    }

    private String validarNombreComprador() {
        actualizarEstadoNombreCliente();
        actualizarEstadoCiCliente();
        actualizarEstadoTelefonoCliente();
        if (!estadoCampoValido(estadoCliente)) {
            mostrarMensaje(estadoCliente.getText());
            campoCliente.requestFocus();
            return null;
        }
        if (!estadoCampoValido(estadoCiCliente)) {
            mostrarMensaje(estadoCiCliente.getText());
            campoCiCliente.requestFocus();
            return null;
        }
        if (!estadoCampoValido(estadoTelefonoCliente)) {
            mostrarMensaje(estadoTelefonoCliente.getText());
            campoTelefonoCliente.requestFocus();
            return null;
        }
        return campoCliente.getText().trim();
    }

    private void inicializarValidacionesCliente() {
        actualizarEstadoNombreCliente();
        actualizarEstadoCiCliente();
        actualizarEstadoTelefonoCliente();
        campoCliente.textProperty().addListener((observable, anterior, valor) -> actualizarEstadoNombreCliente());
        campoCiCliente.textProperty().addListener((observable, anterior, valor) -> actualizarEstadoCiCliente());
        campoTelefonoCliente.textProperty().addListener(
                (observable, anterior, valor) -> actualizarEstadoTelefonoCliente());
    }

    private void actualizarEstadoNombreCliente() {
        String valor = campoCliente.getText();
        if (valor == null || valor.isBlank()) {
            actualizarEstadoCampo(campoCliente, estadoCliente, false,
                    "Campo obligatorio", "Campo obligatorio");
        } else if (!ValidadorDatos.nombreCompletoClienteValido(valor)) {
            actualizarEstadoCampo(campoCliente, estadoCliente, false,
                    "Ingresa al menos dos palabras válidas: nombre y apellido.", "");
        } else {
            actualizarEstadoCampo(campoCliente, estadoCliente, true, "", "Nombre y apellido válidos");
        }
    }

    private void actualizarEstadoCiCliente() {
        String valor = campoCiCliente.getText();
        if (valor == null || valor.isBlank()) {
            actualizarEstadoCampo(campoCiCliente, estadoCiCliente, false,
                    "Campo obligatorio", "Campo obligatorio");
        } else if (!ValidadorDatos.ciValida(valor)) {
            actualizarEstadoCampo(campoCiCliente, estadoCiCliente, false,
                    "Ingresa una CI válida de 7 a 9 caracteres (letras, números o guion).", "");
        } else {
            actualizarEstadoCampo(campoCiCliente, estadoCiCliente, true, "", "CI válida");
        }
    }

    private void actualizarEstadoTelefonoCliente() {
        String valor = campoTelefonoCliente.getText();
        if (valor == null || valor.isBlank()) {
            actualizarEstadoCampo(campoTelefonoCliente, estadoTelefonoCliente, false,
                    "Campo obligatorio", "Campo obligatorio");
        } else if (!ValidadorDatos.telefonoValido(valor)) {
            actualizarEstadoCampo(campoTelefonoCliente, estadoTelefonoCliente, false,
                    "Ingresa un teléfono válido de 7 a 15 dígitos.", "");
        } else {
            actualizarEstadoCampo(campoTelefonoCliente, estadoTelefonoCliente, true, "", "Teléfono válido");
        }
    }

    private void actualizarEstadoCampo(Region campo, Label estado, boolean valido,
                                       String error, String pendiente) {
        campo.getStyleClass().removeAll("campo-estado-invalido", "campo-estado-valido");
        estado.getStyleClass().removeAll(
                "estado-campo-error", "estado-campo-valido", "estado-campo-pendiente");
        if (valido) {
            campo.getStyleClass().add("campo-estado-valido");
            estado.getStyleClass().add("estado-campo-valido");
            estado.setText("✓ " + pendiente);
        } else if (error.equals(pendiente)) {
            campo.getStyleClass().add("campo-estado-invalido");
            estado.getStyleClass().add("estado-campo-pendiente");
            estado.setText(pendiente);
        } else {
            campo.getStyleClass().add("campo-estado-invalido");
            estado.getStyleClass().add("estado-campo-error");
            estado.setText(error);
        }
    }

    private boolean estadoCampoValido(Label estado) {
        return estado.getStyleClass().contains("estado-campo-valido");
    }

    private boolean validarStockCarrito() {
        for (Map.Entry<String, Integer> entrada : carrito.entrySet()) {
            Producto producto = vendedor.buscarEnInventario(entrada.getKey());
            if (producto == null || entrada.getValue() > producto.getStock()) {
                mostrarAlertaStockInsuficiente(producto, producto == null ? 0 : producto.getStock());
                return false;
            }
        }
        return true;
    }

    private String crearContenidoProforma(String idOrden, String nombreCliente) {
        List<String[]> ventas = motorCSV.leerCSV(motorCSV.rutaDatos(ArchivosCSV.VENTAS).toString());
        List<String[]> lineas = new ArrayList<>();
        double total = 0;
        for (String[] venta : ventas) {
            if (venta.length > 9 && venta[1].equals(idOrden) && venta[2].equals("PROFORMA")) {
                lineas.add(venta);
                total += Double.parseDouble(venta[9]);
            }
        }

        int[] anchos = {12, 30, 8, 14, 14};
        String[] encabezados = {"ID", "PRODUCTO", "CANT.", "PRECIO UNIT.", "SUBTOTAL"};
        for (String[] venta : lineas) {
            anchos[0] = Math.max(anchos[0], venta[5].length());
            anchos[1] = Math.max(anchos[1], venta[6].length());
        }

        if (lineas.isEmpty()) {
            return null;
        }

        String borde = InformeTexto.borde(anchos);
        StringBuilder contenido = new StringBuilder()
            .append("TECH-FLOW | PROFORMA DE VENTA\n")
            .append("Proforma: ").append(idOrden).append('\n')
            .append("Comprador: ").append(nombreCliente).append('\n')
            .append("Fecha: ").append(LocalDateTime.now().format(
                DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            )).append("\n\n")
            .append(borde).append('\n')
            .append(InformeTexto.fila(encabezados, anchos)).append('\n')
            .append(borde).append('\n');

        for (String[] venta : lineas) {
            String[] columnas = {
                venta[5], venta[6], venta[7],
                String.format(Locale.ROOT, "$%.2f", Double.parseDouble(venta[8])),
                String.format(Locale.ROOT, "$%.2f", Double.parseDouble(venta[9]))
            };
            contenido.append(InformeTexto.fila(columnas, anchos)).append('\n');
        }
        int anchoTabla = java.util.Arrays.stream(anchos).sum() + anchos.length * 4 + 1;
        contenido.append(borde).append('\n')
            .append(String.format(Locale.ROOT, "%" + anchoTabla + "s",
                "TOTAL: " + String.format(Locale.ROOT, "$%.2f", total)))
            .append("\n\nEsta proforma es una cotización y no confirma una venta.");
        return contenido.toString();
    }



    private void mostrarAlertaStockInsuficiente(Producto producto, int cantidadDisponible) {
        String nombreProducto = producto == null ? "El producto seleccionado" : producto.getNombre();
        String mensajeAlerta = nombreProducto + " no tiene suficientes unidades. "
                + "Cantidad disponible para vender: " + cantidadDisponible + ".";
        mostrarMensaje(mensajeAlerta);
        Navegador.avisar("Stock insuficiente", mensajeAlerta);
    }

    /* ===================== OTRAS FUNCIONES ===================== */

    @FXML
    private void eliminarVenta() {
        Navegador.pedirTexto("Anular compra o proforma",
            "Ingresa la CI del cliente para listar sus compras y verificar el plazo de devolución:",
            "Ej. 12345678", ci -> {
            String ciBuscada = ci == null ? "" : ci.trim();
            if (ciBuscada.isEmpty()) {
                mostrarMensaje("Ingresa la CI del cliente.");
                return;
            }
            List<CompraCliente> compras = vendedor.buscarComprasCliente(ciBuscada);
            if (compras.isEmpty()) {
                Navegador.avisar("Sin compras activas",
                    "No se encontraron compras ni proformas activas para la CI " + ciBuscada + ".");
                return;
            }
            mostrarComprasCliente(ciBuscada, compras);
        });
    }

    /** Lista las compras del cliente y permite anular solo las que están dentro del plazo. */
    private void mostrarComprasCliente(String ci, List<CompraCliente> compras) {
        VBox lista = new VBox(8);
        lista.setFillWidth(true);
        for (CompraCliente compra : compras) {
            lista.getChildren().add(crearFilaCompra(compra));
        }

        ScrollPane scroll = new ScrollPane(lista);
        scroll.setFitToWidth(true);
        scroll.setPrefViewportHeight(330);
        scroll.setMaxHeight(350);
        scroll.getStyleClass().add("rejilla");

        Button cancelar = new Button("Cancelar");
        cancelar.getStyleClass().add("boton-rol");
        cancelar.setOnAction(e -> Navegador.cerrarOverlay());
        HBox acciones = new HBox(cancelar);
        acciones.setAlignment(Pos.CENTER_RIGHT);

        VBox tarjeta = Navegador.tarjeta(
            "Compras de CI " + ci,
            "Límite de devolución: " + Vendedor.DIAS_LIMITE_DEVOLUCION
                + " días. Solo se pueden anular compras confirmadas dentro del plazo.",
            scroll, acciones);
        tarjeta.getStyleClass().remove("overlay-tarjeta");
        tarjeta.getStyleClass().add("overlay-tarjeta--ancha");
        double anchoVentana = Navegador.ventana() != null
                ? Navegador.ventana().getWidth() : 1100;
        double ancho = Math.max(880, Math.min(980, anchoVentana * 0.86));
        tarjeta.setMinWidth(ancho);
        tarjeta.setPrefWidth(ancho);
        tarjeta.setMaxWidth(ancho);
        Navegador.mostrarOverlay(tarjeta);
    }

    private HBox crearFilaCompra(CompraCliente compra) {
        HBox fila = new HBox(12);
        fila.setAlignment(Pos.CENTER_LEFT);
        fila.setMaxWidth(Double.MAX_VALUE);
        fila.getStyleClass().add("fila-datos");

        VBox datos = new VBox(3);
        datos.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(datos, Priority.ALWAYS);

        String referencia = compra.getReferencia();
        if (compra.getLineas() > 1) {
            referencia += " · " + compra.getLineas() + " líneas";
        }
        Label lblReferencia = new Label(referencia);
        lblReferencia.getStyleClass().add("venta-producto-id");

        Label lblFecha = new Label("Fecha: " + formatearFechaCompra(compra.getFecha()));
        lblFecha.getStyleClass().add("texto-secundario");

        Label lblProductos = new Label(compra.getResumenProductos()
            + " · Total: " + String.format(Locale.ROOT, "$%.2f", compra.getTotal().doubleValue()));
        lblProductos.getStyleClass().add("texto-secundario");
        lblProductos.setWrapText(true);

        datos.getChildren().addAll(lblReferencia, lblFecha, lblProductos);

        VBox estado = new VBox(3);
        estado.setAlignment(Pos.CENTER_RIGHT);
        Label lblEstado = new Label(compra.isConfirmada() ? "Compra confirmada" : "Proforma");
        lblEstado.getStyleClass().add("etiqueta");

        Label lblPlazo = new Label(textoPlazo(compra));
        if (compra.isConfirmada() && !compra.isDentroPlazo()) {
            lblPlazo.getStyleClass().add("etiqueta-peligro");
        } else if (compra.isConfirmada()) {
            lblPlazo.getStyleClass().add("mensaje-ok");
        } else {
            lblPlazo.getStyleClass().add("texto-secundario");
        }

        estado.getChildren().addAll(lblEstado, lblPlazo);

        Button anular = new Button(compra.isConfirmada() ? "Anular compra" : "Anular proforma");
        anular.getStyleClass().add("boton-peligro");
        anular.setDisable(!compra.isAnulable());
        if (!compra.isAnulable()) {
            anular.setTooltip(new Tooltip("Fuera del plazo de "
                + Vendedor.DIAS_LIMITE_DEVOLUCION + " días."));
        }
        anular.setOnAction(e -> confirmarAnulacionCompra(compra));

        fila.getChildren().addAll(datos, estado, anular);
        return fila;
    }

    private String textoPlazo(CompraCliente compra) {
        if (!compra.isConfirmada()) {
            return "Sin límite de devolución";
        }
        if (compra.getFecha() == null) {
            return "Fecha no verificable";
        }
        String dias = compra.getDiasTranscurridos() == 1 ? "1 día" : compra.getDiasTranscurridos() + " días";
        return compra.isDentroPlazo()
            ? "Dentro del plazo · " + dias
            : "Fuera del plazo · " + dias;
    }

    private String formatearFechaCompra(LocalDateTime fecha) {
        return fecha == null ? "No disponible"
            : fecha.format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
    }

    private void confirmarAnulacionCompra(CompraCliente compra) {
        Navegador.cerrarOverlay();
        String mensaje = compra.isConfirmada()
            ? "¿Anular la compra " + compra.getReferencia() + " del "
                + formatearFechaCompra(compra.getFecha()) + "? Se devolverán "
                + compra.getLineas() + " línea(s) al inventario. Esta acción no se puede deshacer."
            : "¿Anular la proforma " + compra.getReferencia()
                + "? Esta acción no se puede deshacer.";
        Navegador.confirmar("Confirmar anulación", mensaje, () -> {
            if (vendedor.eliminarVenta(compra.getReferencia())) {
                actualizarResumenCaja();
                if (!campoBusqueda.getText().isBlank()) {
                    buscarProducto();
                }
                mostrarMensajeExito("Compra o proforma anulada: " + compra.getReferencia());
            } else {
                mostrarMensaje("No se pudo anular. Verifica el estado o el plazo de devolución.");
            }
        });
    }

    private void mostrarMensaje(String texto) {
        mensaje.getStyleClass().remove("mensaje-ok");
        mensaje.setText(texto);
    }

    private void mostrarMensajeExito(String texto) {
        if (!mensaje.getStyleClass().contains("mensaje-ok")) {
            mensaje.getStyleClass().add("mensaje-ok");
        }
        mensaje.setText(texto);
    }

    @FXML
    private void consultarGarantia() {
        Navegador.pedirTexto("Consultar garantía",
            "Ingresa el código de garantía, venta u orden:",
            "Código:", ref -> {
            List<String> resultado = vendedor.consultarGarantia(ref);
            StringBuilder sb = new StringBuilder();
            for (String linea : resultado) {
                sb.append(linea).append("\n");
            }
            Navegador.avisar("Garantía", sb.toString());
        });
    }

    @FXML
    private void importarOrdenDesdeArchivo() {
        FileChooser selector = new FileChooser();
        selector.setTitle("Seleccionar orden CSV/TXT");
        selector.getExtensionFilters().addAll(
                new FileChooser.ExtensionFilter("Archivos CSV y texto", "*.csv", "*.txt"),
                new FileChooser.ExtensionFilter("Todos los archivos", "*.*"));
        java.io.File archivo = selector.showOpenDialog(Navegador.ventana());
        if (archivo != null) {
            mostrarVistaPreviaOrden(archivo);
        }
    }

    /** Preview GUI-only: muestra las filas antes de confirmar. No escribe nada. */
    private void mostrarVistaPreviaOrden(java.io.File archivo) {
        List<String[]> filas = motorCSV.leerCSV(archivo.getAbsolutePath());
        if (filas.size() < 2) {
            mostrarMensaje("El archivo no tiene datos para importar.");
            return;
        }
        String[] encabezado = filas.get(0);
        int colCliente = indiceColumna(encabezado, "nombreCliente");
        int colProducto = indiceColumna(encabezado, "idProducto");
        int colCantidad = indiceColumna(encabezado, "cantidad");
        TableView<String[]> tabla = new TableView<>();
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabla.setPrefHeight(260);
        int columnas = Math.min(encabezado.length, 6);
        for (int c = 0; c < columnas; c++) {
            final int idx = c;
            TableColumn<String[], String> col = new TableColumn<>(encabezado[c]);
            col.setCellValueFactory(p -> new javafx.beans.property.SimpleStringProperty(
                    idx < p.getValue().length ? p.getValue()[idx] : "—"));
            tabla.getColumns().add(col);
        }
        int invalidas = 0;
        for (int i = 1; i < filas.size(); i++) {
            String[] fila = filas.get(i);
            tabla.getItems().add(fila);
            if (!filaOrdenValida(fila, colCliente, colProducto, colCantidad)) invalidas++;
        }
        Label resumen = new Label((filas.size() - 1) + " filas leídas · " + invalidas + " con formato inválido");
        resumen.getStyleClass().add(invalidas > 0 ? "mensaje" : "mensaje-ok");
        Button confirmar = new Button("CONFIRMAR IMPORTACIÓN");
        confirmar.getStyleClass().add("boton-principal");
        Button cancelar = new Button("Cancelar");
        cancelar.getStyleClass().add("boton-rol");
        confirmar.setOnAction(e -> {
            Navegador.cerrarOverlay();
            boolean ok = vendedor.ingresarOrdenDesdeArchivo(archivo.getAbsolutePath());
            if (ok) {
                mostrarMensajeExito("Órdenes importadas correctamente.");
            } else {
                mostrarMensaje("No se pudo importar el archivo. Verifica el formato.");
            }
        });
        cancelar.setOnAction(e -> Navegador.cerrarOverlay());
        HBox botones = new HBox(10, confirmar, cancelar);
        botones.setAlignment(Pos.CENTER_RIGHT);
        VBox cuerpo = new VBox(10, resumen, tabla, botones);
        cuerpo.setMaxWidth(Double.MAX_VALUE);
        VBox tarjeta = Navegador.tarjeta("Vista previa de importación",
                "Archivo: " + archivo.getName() + ". Revisa si está completo y confirma para guardar.", cuerpo);
        tarjeta.getStyleClass().remove("overlay-tarjeta");
        tarjeta.getStyleClass().add("overlay-tarjeta--ancha");
        double anchoVentana = Navegador.ventana() != null
                ? Navegador.ventana().getWidth() : 1100;
        double ancho = Math.max(880, anchoVentana * 0.92);
        tarjeta.setMinWidth(ancho);
        tarjeta.setPrefWidth(ancho);
        tarjeta.setMaxWidth(ancho);
        Navegador.mostrarOverlay(tarjeta);
    }

    private int indiceColumna(String[] encabezado, String nombre) {
        for (int i = 0; i < encabezado.length; i++) {
            if (encabezado[i].trim().equalsIgnoreCase(nombre)) return i;
        }
        return -1;
    }

    private boolean filaOrdenValida(String[] fila, int colCliente, int colProducto, int colCantidad) {
        if (colCliente < 0 || colProducto < 0 || colCantidad < 0) return false;
        if (Math.max(colCliente, Math.max(colProducto, colCantidad)) >= fila.length) return false;
        if (fila[colCliente].isBlank() || fila[colProducto].isBlank()) return false;
        try {
            int cantidad = Integer.parseInt(fila[colCantidad].trim());
            if (cantidad <= 0) return false;
            Producto producto = vendedor.buscarEnInventario(fila[colProducto].trim());
            return producto != null && producto.getStock() >= cantidad;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    /* ===================== CERRAR SESIÓN ===================== */

    @FXML
    private void cerrarSesion() {
        Navegador.irAlLogin();
    }
}
