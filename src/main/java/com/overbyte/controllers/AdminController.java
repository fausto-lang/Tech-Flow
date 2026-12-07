package com.overbyte.controllers;

import config.ArchivosCSV;
import com.overbyte.Navegador;
import javafx.animation.FadeTransition;
import javafx.animation.KeyFrame;
import javafx.animation.Timeline;
import javafx.application.Platform;
import javafx.fxml.FXML;
import javafx.fxml.FXMLLoader;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.shape.Circle;
import javafx.stage.Stage;
import javafx.util.Duration;
import javafx.util.StringConverter;
import user.Empleado;
import user.Administrador;
import user.Rol;
import models.Producto;
import models.Proveedor;
import services.MotorCSV;
import services.CajaVendedor;
import services.ResumenFinanciero;
import services.ValidadorDatos;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class AdminController {

    private static final DateTimeFormatter HORA_ACTUALIZACION =
            DateTimeFormatter.ofPattern("HH:mm:ss");

    @FXML
    private VBox contenidoCentro;


    @FXML
    private Label lblTituloSeccion;

    @FXML
    private Button navCaja;

    @FXML
    private Button navInventario;

    @FXML
    private Button navVentas;

    @FXML
    private Button navEntradas;

    @FXML
    private Button navEmpleados;

    @FXML
    private Button navProductos;

    @FXML
    private Button navProveedores;

    @FXML
    private Button navCerrarSesion;

    private Empleado empleado;
    private Administrador gestor;
    private MotorCSV motorCSV;
    private boolean dialogoCajaMostrado;

    /* Indicadores del panel: se actualizan en el hilo de JavaFX. */
    private ResumenFinanciero resumenFinanciero;
    private Timeline refrescoDashboard;
    private boolean dashboardVisible;
    private LocalDate ultimoDiaCalculado;
    private Map<Path, FileTime> marcasArchivos = new HashMap<>();
    private TableView<String[]> tablaVentasDashboard;
    private Label lblCajaDisponible;
    private Label lblCajaDetalle;
    private Label lblCajaSaldoInicial;
    private Label lblEstadoCajaBadge;
    private Label lblBarraDisponible;
    private Label lblUltimaActualizacion;
    private Circle indicadorActividad;

    public void setEmpleado(Empleado empleado) {
        this.empleado = empleado;
        this.gestor = new Administrador(
            empleado.getCi(),
            empleado.getNombre(),
            empleado.getContrasena()
        );
        this.motorCSV = new MotorCSV();
        this.resumenFinanciero = new ResumenFinanciero(this.motorCSV);
        mostrarVentas();
        if (!dialogoCajaMostrado) {
            dialogoCajaMostrado = true;
            Platform.runLater(this::mostrarDialogoCaja);
        }
    }

    @FXML
    private void initialize() {
        motorCSV = new MotorCSV();
        resumenFinanciero = new ResumenFinanciero(motorCSV);
        lblTituloSeccion.setText("Caja");
        AyudasUI.animarNavegacion(navCaja);
        AyudasUI.animarNavegacion(navInventario);
        AyudasUI.animarNavegacion(navVentas);
        AyudasUI.animarNavegacion(navEntradas);
        AyudasUI.animarNavegacion(navEmpleados);
        AyudasUI.animarNavegacion(navProductos);
        AyudasUI.animarNavegacion(navProveedores);
        AyudasUI.animarNavegacion(navCerrarSesion);
        seleccionarPestana(navVentas);
    }

    /* ===================== SECCIONES ===================== */

    @FXML
    private void mostrarCaja() {
        seleccionarPestana(navCaja);
        mostrarDialogoCaja();
    }

    private void mostrarDialogoCaja() {
        List<String[]> filasCaja = motorCSV.leerCSV(
            motorCSV.rutaDatos(ArchivosCSV.CAJA).toString()
        );
        boolean abierta = filasCaja.size() > 1
                && filasCaja.get(1).length > 0
                && filasCaja.get(1)[0].equalsIgnoreCase("ABIERTA");
        VBox contenido = new VBox(12);
        contenido.setAlignment(Pos.CENTER);
        contenido.getStyleClass().add("caja-dialog-content");

        Label icono = new Label(abierta ? "✓" : "$");
        icono.getStyleClass().addAll(
            "caja-dialog-icon",
            abierta ? "caja-dialog-icon-abierta" : "caja-dialog-icon-cerrada"
        );
        Label titulo = new Label(abierta ? "La caja está abierta" : "¿Abrimos la caja?");
        titulo.getStyleClass().add("caja-dialog-title");
        Label descripcion = new Label(abierta
            ? "El punto de venta ya puede registrar operaciones."
            : "Confirma para habilitar las operaciones de venta.");
        descripcion.getStyleClass().add("caja-dialog-description");
        descripcion.setWrapText(true);

        Label estado = new Label(abierta ? "ESTADO ACTUAL · ABIERTA" : "ESTADO ACTUAL · CERRADA");
        estado.getStyleClass().addAll(
            "caja-dialog-status",
            abierta ? "caja-dialog-status-abierta" : "caja-dialog-status-cerrada"
        );

        BigDecimal disponible = obtenerDisponibleSeguro();
        String textoDisponible = disponible == null
                ? (abierta
                    ? "Saldo inicial no registrado. Cierra y vuelve a abrir la caja con el efectivo contado."
                    : "Saldo anterior no registrado. Cuenta el efectivo físico antes de abrir.")
                : (abierta
                    ? "Efectivo disponible actual: " + formatearMoneda(disponible)
                    : "Último saldo registrado: " + formatearMoneda(disponible));
        Label lblDisponible = new Label(textoDisponible);
        lblDisponible.getStyleClass().add("indicador-detalle-fuerte");

        contenido.getChildren().addAll(icono, titulo, descripcion, estado, lblDisponible);

        TextField campoSaldo = null;
        if (!abierta) {
            Label lblSaldo = new Label("Saldo inicial en caja");
            lblSaldo.getStyleClass().add("etiqueta");
            campoSaldo = new TextField(disponible == null
                    ? "" : String.format(Locale.ROOT, "%.2f", disponible));
            campoSaldo.setPromptText("Importe con el que se abre la caja");
            campoSaldo.setMaxWidth(Double.MAX_VALUE);
            Label ayuda = new Label(
                "Efectivo que ya está en caja al iniciar la jornada. No es el total vendido del día.");
            ayuda.getStyleClass().add("indicador-nota");
            ayuda.setWrapText(true);
            ayuda.setMaxWidth(Double.MAX_VALUE);
            contenido.getChildren().addAll(lblSaldo, campoSaldo, ayuda);
        }

        Label error = new Label();
        error.getStyleClass().add("mensaje");
        error.setWrapText(true);
        error.setVisible(false);
        error.setManaged(false);

        Button botonAccion = new Button(abierta ? "Cerrar caja" : "Abrir caja");
        botonAccion.getStyleClass().add(abierta ? "boton-peligro" : "boton-mas");
        Button botonCancelar = new Button(abierta ? "Volver al panel" : "Ahora no");
        botonCancelar.getStyleClass().add("caja-dialog-cancelar");
        contenido.getChildren().addAll(error, botonAccion, botonCancelar);

        TextField campoSaldoFinal = campoSaldo;
        botonCancelar.setOnAction(e -> Navegador.cerrarOverlay());
        botonAccion.setOnAction(e -> {
            boolean actualizado;
            if (abierta) {
                actualizado = gestor.cerrarCaja();
            } else {
                BigDecimal monto = parsearMonto(campoSaldoFinal.getText());
                if (monto == null) {
                    error.setText("Ingresa un saldo válido, mayor o igual a cero y con hasta dos decimales.");
                    error.setVisible(true);
                    error.setManaged(true);
                    campoSaldoFinal.requestFocus();
                    return;
                }
                actualizado = gestor.abrirCaja(monto);
            }
            if (!actualizado) {
                error.setText("No se pudo actualizar el estado de la caja. Inténtalo de nuevo.");
                error.setVisible(true);
                error.setManaged(true);
                return;
            }
            Navegador.cerrarOverlay();
            refrescarDashboardAhora();
        });
        Navegador.mostrarOverlay(
            Navegador.tarjetaCompacta("Gestión de caja", "", contenido));
    }

    /* ----------- INVENTARIO ----------- */

    @FXML
    private void mostrarInventario() {
        seleccionarPestana(navInventario);
        lblTituloSeccion.setText("Inventario");
        contenidoCentro.getChildren().clear();

        VBox seccion = new VBox(15);
        seccion.setAlignment(Pos.TOP_LEFT);

        // Tabla de inventario
        List<String[]> filas = motorCSV.leerCSV(motorCSV.rutaDatos(ArchivosCSV.INVENTARIO).toString());
        List<String[]> filasValidas = new ArrayList<>();
        for (int i = 1; i < filas.size(); i++) {
            String[] fila = filas.get(i);
            if (fila.length < 8 || fila[0].equalsIgnoreCase("idProducto")) {
                continue;
            }
            filasValidas.add(fila);
        }

        TableView<String[]> tabla = new TableView<>();
        configurarTablaAdmin(tabla);
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        TableColumn<String[], String> colId = new TableColumn<>("ID Producto");
        colId.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[0]));

        TableColumn<String[], String> colNombre = new TableColumn<>("Nombre");
        colNombre.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[1]));

        TableColumn<String[], String> colMarca = new TableColumn<>("Marca");
        colMarca.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[2]));

        TableColumn<String[], String> colCategoria = new TableColumn<>("Categoria");
        colCategoria.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[3]));

        TableColumn<String[], String> colStock = new TableColumn<>("Stock");
        colStock.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[7]));

        TableColumn<String[], String> colPrecioVenta = new TableColumn<>("Precio Venta");
        colPrecioVenta.setCellValueFactory(param -> {
            try {
                double p = Double.parseDouble(param.getValue()[6]);
                return new javafx.beans.property.SimpleStringProperty(String.format(Locale.ROOT, "$%.2f", p));
            } catch (NumberFormatException e) {
                return new javafx.beans.property.SimpleStringProperty("$0.00");
            }
        });

        tabla.getColumns().addAll(colId, colNombre, colMarca, colCategoria, colStock, colPrecioVenta);

        tabla.getItems().addAll(filasValidas);

        tabla.setPrefHeight(400);
        VBox inventarioCompleto = new VBox(12);
        inventarioCompleto.getStyleClass().add("inventario-apartado");
        Label tituloInventario = new Label("Inventario completo");
        tituloInventario.getStyleClass().add("inventario-titulo");
        Label descripcionInventario = new Label(
            "Todos los productos registrados en el sistema."
        );
        descripcionInventario.getStyleClass().add("inventario-descripcion");
        ComboBox<String> filtroCategoria = FiltrosCategoria.crear();
        filtroCategoria.setOnAction(event -> tabla.getItems().setAll(
            filasValidas.stream()
                .filter(fila -> FiltrosCategoria.coincide(fila[3], filtroCategoria.getValue()))
                .toList()));
        Label etiquetaFiltro = new Label("Categoría");
        etiquetaFiltro.getStyleClass().add("etiqueta");
        HBox filaFiltro = new HBox(10, etiquetaFiltro, filtroCategoria);
        filaFiltro.setAlignment(Pos.CENTER_LEFT);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        inventarioCompleto.getChildren().addAll(
            tituloInventario, descripcionInventario, filaFiltro, tabla
        );

        List<Producto> bajos = gestor.listarProductosProximosAAgotarse();
        VBox listaBajoStock = new VBox(8);
        listaBajoStock.setAlignment(Pos.TOP_LEFT);
        if (bajos.isEmpty()) {
            Label sinCriticos = new Label("No hay productos con stock crítico.");
            sinCriticos.getStyleClass().add("inventario-vacio");
            listaBajoStock.getChildren().add(sinCriticos);
        } else {
            for (Producto p : bajos) {
                Label nombre = new Label(p.getNombre());
                nombre.getStyleClass().add("critico-producto-nombre");
                Label codigo = new Label(p.getIdProducto() + " · " + p.getCategoria());
                codigo.getStyleClass().add("critico-producto-detalle");
                VBox detalles = new VBox(4, nombre, codigo);
                HBox.setHgrow(detalles, Priority.ALWAYS);

                Label stock = new Label(p.getStock() + " uds.");
                stock.getStyleClass().add("critico-stock");
                HBox filaCritica = new HBox(10, detalles, stock);
                filaCritica.setAlignment(Pos.CENTER_LEFT);
                filaCritica.getStyleClass().add("critico-producto");
                listaBajoStock.getChildren().add(filaCritica);
            }
        }

        VBox inventarioCritico = new VBox(12);
        inventarioCritico.getStyleClass().add("inventario-apartado");
        Label tituloCritico = new Label("Productos por agotarse");
        tituloCritico.getStyleClass().add("inventario-titulo");
        Label descripcionCritico = new Label(
            "Stock crítico: 5 unidades o menos."
        );
        descripcionCritico.getStyleClass().add("inventario-descripcion");
        Label cantidadCritica = new Label(String.valueOf(bajos.size()));
        cantidadCritica.getStyleClass().add("critico-contador");
        HBox encabezadoCritico = new HBox(10, tituloCritico, cantidadCritica);
        encabezadoCritico.setAlignment(Pos.CENTER_LEFT);

        ScrollPane scrollCritico = new ScrollPane(listaBajoStock);
        scrollCritico.setFitToWidth(true);
        scrollCritico.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scrollCritico.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        VBox.setVgrow(scrollCritico, Priority.ALWAYS);
        inventarioCritico.getChildren().addAll(
            encabezadoCritico, descripcionCritico, scrollCritico
        );

        Button selectorCompleto = crearSelectorInventario(
            "Inventario completo", filasProductosValidas(filas) + " productos", "▦"
        );
        Button selectorCritico = crearSelectorInventario(
            "Productos por agotarse", bajos.size() + " productos", "!"
        );
        HBox selectores = new HBox(12, selectorCompleto, selectorCritico);
        selectorCompleto.setMaxWidth(Double.MAX_VALUE);
        selectorCritico.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(selectorCompleto, Priority.ALWAYS);
        HBox.setHgrow(selectorCritico, Priority.ALWAYS);

        VBox contenidoApartado = new VBox(inventarioCompleto, inventarioCritico);
        VBox.setVgrow(contenidoApartado, Priority.ALWAYS);
        VBox.setVgrow(inventarioCompleto, Priority.ALWAYS);
        VBox.setVgrow(inventarioCritico, Priority.ALWAYS);
        inventarioCompleto.setMaxHeight(Double.MAX_VALUE);
        inventarioCritico.setMaxHeight(Double.MAX_VALUE);
        inventarioCritico.setVisible(false);
        inventarioCritico.setManaged(false);
        selectorCompleto.getStyleClass().add("selector-inventario-activo");
        selectorCompleto.setOnAction(event -> seleccionarApartadoInventario(
            selectorCompleto, inventarioCompleto, selectorCritico, inventarioCritico
        ));
        selectorCritico.setOnAction(event -> seleccionarApartadoInventario(
            selectorCritico, inventarioCritico, selectorCompleto, inventarioCompleto
        ));

        seccion.getChildren().addAll(selectores, contenidoApartado);
        VBox.setVgrow(seccion, Priority.ALWAYS);
        seccion.setFillWidth(true);

        ScrollPane scroll = new ScrollPane(seccion);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);

        contenidoCentro.getChildren().add(scroll);
    }

    private void gestionarFondoVendedor(String[] filaEmpleado) {
        if (filaEmpleado == null || filaEmpleado.length < 3
                || !filaEmpleado[2].equalsIgnoreCase(Rol.CAJERO.name())) {
            Navegador.avisar("Fondo de cambio", "Selecciona un empleado con rol de cajero.");
            return;
        }
        String ciVendedor = filaEmpleado[0];
        BigDecimal saldo = gestor.consultarSaldoFondoCambio(ciVendedor);
        if (saldo == null) {
            Navegador.avisar("Fondo de cambio", "No se pudo consultar el fondo del cajero seleccionado.");
            return;
        }

        boolean asignado = gestor.tieneAsignacionFondoCambio(ciVendedor);
        ComboBox<String> tipo = new ComboBox<>();
        if (asignado) {
            tipo.getItems().setAll("Reponer fondo", "Retirar y conciliar");
            tipo.setValue("Reponer fondo");
        } else {
            tipo.getItems().add("Asignar fondo inicial");
            tipo.setValue("Asignar fondo inicial");
        }
        tipo.setMaxWidth(Double.MAX_VALUE);
        TextField monto = new TextField();
        monto.setPromptText("Importe en moneda (ej. 100.00)");
        monto.getStyleClass().add("campo");
        Label etiquetaTipo = new Label("Tipo de movimiento");
        etiquetaTipo.getStyleClass().add("etiqueta");
        Label etiquetaMonto = new Label("Importe");
        etiquetaMonto.getStyleClass().add("etiqueta");
        Label etiquetaSaldo = new Label(String.format(Locale.ROOT, "Disponible para vueltos: $%.2f",
                saldo.doubleValue()));
        etiquetaSaldo.getStyleClass().add("total-grande");
        ListView<String> historial = new ListView<>();
        historial.setPrefHeight(115);
        historial.getStyleClass().add("fondo-cambio-historial");
        for (String[] movimiento : gestor.consultarMovimientosFondoCambio(ciVendedor)) {
            String detalle = movimiento[2].equals("VENTA")
                    ? "VENTA " + movimiento[3] + " | Total: $" + movimiento[4]
                        + " | Recibido: $" + movimiento[5] + " | Vuelto: $" + movimiento[6]
                        + " | Fondo: $" + movimiento[7] + " | " + movimiento[9]
                    : movimiento[2] + " | Variación del fondo: $" + movimiento[7]
                        + " | Admin: " + movimiento[8] + " | " + movimiento[9];
            historial.getItems().add(detalle);
        }
        if (historial.getItems().isEmpty()) {
            historial.getItems().add("Sin movimientos registrados.");
        }
        Label error = new Label();
        error.getStyleClass().add("mensaje");
        error.setWrapText(true);
        error.setVisible(false);
        error.setManaged(false);
        Label cajero = new Label("Cajero: " + filaEmpleado[1] + " (" + ciVendedor + ")");
        cajero.getStyleClass().add("texto-secundario");
        Label etiquetaHistorial = new Label("Movimientos registrados");
        etiquetaHistorial.getStyleClass().add("etiqueta");

        Button botonGuardar = new Button("Registrar movimiento");
        botonGuardar.getStyleClass().add("boton-principal");
        Button botonCancelar = new Button("Cancelar");
        botonCancelar.getStyleClass().add("boton-rol");
        HBox botones = new HBox(10, botonGuardar, botonCancelar);
        botones.setAlignment(Pos.CENTER_RIGHT);

        VBox contenido = new VBox(8,
                cajero, etiquetaSaldo, etiquetaTipo, tipo, etiquetaMonto, monto,
                etiquetaHistorial, historial, error, botones);
        contenido.getStyleClass().add("empleado-dialog-content");
        contenido.setMaxWidth(Double.MAX_VALUE);

        Runnable limpiarError = () -> {
            error.setText("");
            error.setVisible(false);
            error.setManaged(false);
        };
        tipo.valueProperty().addListener((observable, anterior, nuevo) -> limpiarError.run());
        monto.textProperty().addListener((observable, anterior, nuevo) -> limpiarError.run());

        botonCancelar.setOnAction(evento -> Navegador.cerrarOverlay());
        botonGuardar.setOnAction(evento -> {
            BigDecimal importe;
            try {
                importe = CajaVendedor.normalizarMonto(
                        new BigDecimal(monto.getText().trim().replace(',', '.')));
            } catch (NumberFormatException ex) {
                importe = null;
            }
            if (importe == null || importe.signum() <= 0) {
                error.setText("Ingresa un importe válido con hasta dos decimales.");
                error.setVisible(true);
                error.setManaged(true);
                monto.requestFocus();
                return;
            }
            String movimiento = tipo.getValue();
            if (movimiento == null) {
                error.setText("Selecciona el tipo de movimiento.");
                error.setVisible(true);
                error.setManaged(true);
                tipo.requestFocus();
                return;
            }
            boolean actualizado = switch (movimiento) {
                case "Asignar fondo inicial" -> gestor.asignarFondoCambio(ciVendedor, importe);
                case "Reponer fondo" -> gestor.reponerFondoCambio(ciVendedor, importe);
                case "Retirar y conciliar" -> gestor.retirarFondoCambio(ciVendedor, importe);
                default -> false;
            };
            if (!actualizado) {
                error.setText("No se pudo registrar: revisa el saldo disponible y el historial del cajero.");
                error.setVisible(true);
                error.setManaged(true);
            } else {
                refrescarDashboardAhora();
                Navegador.cerrarOverlay();
                Navegador.avisar("Fondo de cambio", "Movimiento registrado correctamente.");
            }
        });
        monto.setOnAction(evento -> botonGuardar.fire());
        Navegador.mostrarOverlay(Navegador.tarjeta(
                "Fondo de cambio",
                "Administra el fondo asignado al cajero y consulta sus movimientos.",
                contenido));
    }

    /* ----------- VENTAS ----------- */

    @FXML
    private void mostrarVentas() {
        detenerRefrescoDashboard();
        seleccionarPestana(navVentas);
        lblTituloSeccion.setText("Ventas");
        contenidoCentro.getChildren().clear();

        ResumenFinanciero.VentasDelDia resumenVentas;
        ResumenFinanciero.CajaDisponible resumenCaja;
        try {
            resumenVentas = resumenFinanciero.ventasDelDia(LocalDate.now());
            resumenCaja = resumenFinanciero.cajaDisponible();
        } catch (RuntimeException e) {
            resumenVentas = ResumenFinanciero.VentasDelDia.vacio(LocalDate.now());
            resumenCaja = null;
        }

        VBox seccion = new VBox(10);
        seccion.setAlignment(Pos.TOP_LEFT);
        seccion.setMaxWidth(Double.MAX_VALUE);

        HBox indicadores = new HBox(12);
        indicadores.getStyleClass().add("dashboard-indicadores");
        indicadores.setMaxWidth(Double.MAX_VALUE);
        indicadores.getChildren().add(crearTarjetaCaja());

        HBox barraEstado = crearBarraEstado();
        aplicarResumenVentas(resumenVentas);
        aplicarResumenCaja(resumenCaja);

        TableView<String[]> tabla = new TableView<>();
        tablaVentasDashboard = tabla;
        configurarTablaAdmin(tabla);
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        TableColumn<String[], String> colFolio = new TableColumn<>("Folio");
        colFolio.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[0]));
        colFolio.setPrefWidth(110);

        TableColumn<String[], String> colCliente = new TableColumn<>("Cliente");
        colCliente.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[4]));
        colCliente.setPrefWidth(120);

        TableColumn<String[], String> colProducto = new TableColumn<>("Producto");
        colProducto.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[6]));
        colProducto.setPrefWidth(160);

        TableColumn<String[], String> colFecha = new TableColumn<>("Fecha y hora");
        colFecha.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(
                formatearFechaVenta(param.getValue()[10])));
        colFecha.setPrefWidth(125);

        TableColumn<String[], String> colCantidad = new TableColumn<>("Unidades");
        colCantidad.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[7]));
        colCantidad.setPrefWidth(75);

        TableColumn<String[], String> colTotal = new TableColumn<>("Total");
        colTotal.setCellValueFactory(param -> {
            try {
                double t = Double.parseDouble(param.getValue()[9]);
                return new javafx.beans.property.SimpleStringProperty(String.format(Locale.ROOT, "$%.2f", t));
            } catch (NumberFormatException e) {
                return new javafx.beans.property.SimpleStringProperty("—");
            }
        });
        colTotal.setPrefWidth(85);

        tabla.getColumns().addAll(colFolio, colCliente, colProducto, colFecha, colCantidad, colTotal);
        tabla.getItems().addAll(resumenVentas.filas());

        Button btnExportar = new Button("Exportar informe");
        btnExportar.getStyleClass().add("boton-exportar");
        btnExportar.setOnAction(event -> {
            ResumenFinanciero.VentasDelDia actual = resumenFinanciero.ventasDelDia(LocalDate.now());
            exportarInformeVentas(tabla, actual.total().doubleValue(), actual.cantidadVentas());
        });

        HBox encabezadoSeccion = new HBox(12);
        encabezadoSeccion.setAlignment(Pos.CENTER_LEFT);
        Label tituloVentas = new Label("Detalle de ventas");
        tituloVentas.getStyleClass().add("ventas-titulo");
        Label subtituloVentas = new Label("Operaciones confirmadas registradas hoy");
        subtituloVentas.getStyleClass().add("ventas-subtitulo");
        VBox textoEncabezado = new VBox(4, tituloVentas, subtituloVentas);
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        encabezadoSeccion.getChildren().addAll(textoEncabezado, espacio, btnExportar);

        VBox contenedorTabla = new VBox(10, tabla);
        contenedorTabla.getStyleClass().add("ventas-tabla-card");
        contenedorTabla.setMaxWidth(Double.MAX_VALUE);
        tabla.setMaxWidth(Double.MAX_VALUE);
        tabla.setPrefHeight(250);
        tabla.setMinHeight(140);
        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox.setVgrow(contenedorTabla, Priority.NEVER);
        seccion.getChildren().addAll(indicadores, barraEstado, encabezadoSeccion, contenedorTabla);
        seccion.setFillWidth(true);
        seccion.setMaxWidth(Double.MAX_VALUE);
        ScrollPane scroll = new ScrollPane(seccion);
        scroll.setFitToWidth(true);
        scroll.setFitToHeight(false);
        scroll.setMaxWidth(Double.MAX_VALUE);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        contenidoCentro.getChildren().add(scroll);
        iniciarRefrescoDashboard();
    }

    @FXML
    private void mostrarEntradas() {
        seleccionarPestana(navEntradas);
        lblTituloSeccion.setText("Entradas de productos");
        contenidoCentro.getChildren().clear();

        VBox seccion = new VBox(15);
        seccion.setAlignment(Pos.TOP_LEFT);
        List<String[]> entradas = motorCSV.leerCSV(motorCSV.rutaDatos(ArchivosCSV.ENTRADAS).toString());
        List<String[]> proveedores = motorCSV.leerCSV(motorCSV.rutaDatos(ArchivosCSV.PROVEEDORES).toString());
        TableView<String[]> tabla = new TableView<>();
        configurarTablaAdmin(tabla);
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);

        agregarColumnaEntrada(tabla, "ID de entrada", 0, 130);
        agregarColumnaEntrada(tabla, "Proveedor", 1, 150);
        agregarColumnaEntrada(tabla, "ID producto", 2, 110);
        agregarColumnaEntrada(tabla, "Producto", 3, 210);
        agregarColumnaEntrada(tabla, "Fecha", 4, 110);
        agregarColumnaEntrada(tabla, "Unidades", 5, 90);
        agregarColumnaEntrada(tabla, "Precio unitario", 6, 120);
        agregarColumnaEntrada(tabla, "Total de entrada", 7, 130);
        agregarColumnaEntrada(tabla, "Registrado por", 8, 120);

        int cantidadEntradas = 0;
        int unidadesTotales = 0;
        double costoTotal = 0;
        for (int i = 1; i < entradas.size(); i++) {
            String[] fila = entradas.get(i);
            if (fila.length < 8 || fila[0].equalsIgnoreCase("idEntrada")) {
                continue;
            }

            String proveedorId = valorVenta(fila, 1);
            String proveedorNombre = buscarNombreProveedor(proveedores, proveedorId);
            String unidadesTexto = valorVenta(fila, 4);
            String precioTexto = formatearTotalVenta(valorVenta(fila, 5));
            String totalTexto = "—";
            try {
                int unidades = Integer.parseInt(fila[4]);
                double precio = Double.parseDouble(fila[5]);
                double total = unidades * precio;
                unidadesTotales += unidades;
                costoTotal += total;
                totalTexto = String.format(Locale.ROOT, "$%.2f", total);
            } catch (NumberFormatException ignored) {
                // Mantiene la entrada visible aunque sus datos numéricos estén dañados.
            }

            tabla.getItems().add(new String[]{
                valorVenta(fila, 0), proveedorNombre, valorVenta(fila, 2),
                valorVenta(fila, 3), formatearFechaEntrada(fila[6]),
                unidadesTexto, precioTexto, totalTexto, valorVenta(fila, 7)
            });
            cantidadEntradas++;
        }

        Label etiquetaResumen = new Label("ENTRADAS REGISTRADAS");
        etiquetaResumen.getStyleClass().add("ventas-total-etiqueta");
        Label valorResumen = new Label(cantidadEntradas + " registros · " + unidadesTotales + " unidades");
        valorResumen.getStyleClass().add("ventas-total-valor");
        Label detalleResumen = new Label(
            "Costo de compra acumulado: " + String.format(Locale.ROOT, "$%.2f", costoTotal)
        );
        detalleResumen.getStyleClass().add("ventas-total-detalle");
        VBox resumen = new VBox(5, etiquetaResumen, valorResumen, detalleResumen);
        resumen.getStyleClass().add("ventas-resumen");

        Button btnExportar = new Button("Exportar informe");
        btnExportar.getStyleClass().add("boton-exportar");
        double costoInforme = costoTotal;
        int registrosInforme = cantidadEntradas;
        int unidadesInforme = unidadesTotales;
        btnExportar.setOnAction(event ->
            exportarInformeEntradas(tabla, costoInforme, registrosInforme, unidadesInforme)
        );

        Label titulo = new Label("Historial de entradas");
        titulo.getStyleClass().add("ventas-titulo");
        Label subtitulo = new Label("Productos recibidos e ingresados al inventario");
        subtitulo.getStyleClass().add("ventas-subtitulo");
        VBox textoEncabezado = new VBox(4, titulo, subtitulo);
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox encabezado = new HBox(12, textoEncabezado, espacio, btnExportar);
        encabezado.setAlignment(Pos.CENTER_LEFT);

        VBox tarjeta = new VBox(14, resumen, tabla);
        tarjeta.getStyleClass().add("ventas-tabla-card");
        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox.setVgrow(tarjeta, Priority.ALWAYS);
        seccion.getChildren().addAll(encabezado, tarjeta);

        ScrollPane scroll = new ScrollPane(seccion);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        VBox.setVgrow(scroll, Priority.ALWAYS);
        contenidoCentro.getChildren().add(scroll);
    }

    private void agregarColumnaEntrada(
            TableView<String[]> tabla, String titulo, int indice, double ancho) {
        TableColumn<String[], String> columna = new TableColumn<>(titulo);
        columna.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(
            valorVenta(param.getValue(), indice)
        ));
        columna.setPrefWidth(ancho);
        tabla.getColumns().add(columna);
    }

    private String buscarNombreProveedor(List<String[]> proveedores, String idProveedor) {
        if (idProveedor.equals("—")) {
            return "Ingreso manual";
        }
        for (int i = 1; i < proveedores.size(); i++) {
            String[] proveedor = proveedores.get(i);
            if (proveedor.length > 1 && proveedor[0].equalsIgnoreCase(idProveedor)) {
                return proveedor[1];
            }
        }
        return idProveedor;
    }

    private String formatearFechaEntrada(String fecha) {
        try {
            return LocalDate.parse(fecha).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        } catch (DateTimeParseException e) {
            return fecha;
        }
    }

    private void exportarInformeEntradas(
            TableView<String[]> tabla, double costoTotal, int registros, int unidades) {
        Path ruta = AyudasArchivo.elegirRutaTxt(contenidoCentro.getScene().getWindow(),
            "Guardar informe de entradas", "informe-entradas-" + LocalDate.now() + ".txt");
        if (ruta == null) {
            return;
        }
        if (AyudasArchivo.escribirTxt(ruta,
                crearContenidoInformeEntradas(tabla.getItems(), costoTotal, registros, unidades))) {
            Navegador.avisar("Informe exportado", "El informe se guardó correctamente en:\n" + ruta);
        } else {
            Navegador.avisar("Error al exportar", "No se pudo guardar el informe.");
        }
    }

    private String crearContenidoInformeEntradas(
            List<String[]> entradas, double costoTotal, int registros, int unidades) {
        int[] anchos = {14, 22, 14, 28, 12, 9, 15, 16, 16};
        String[] encabezados = {
            "ID ENTRADA", "PROVEEDOR", "ID PRODUCTO", "PRODUCTO",
            "FECHA", "UNIDADES", "PRECIO UNIT.", "TOTAL", "REGISTRADO POR"
        };
        String borde = InformeTexto.borde(anchos);
        StringBuilder informe = new StringBuilder()
            .append("TECH-FLOW | INFORME DE ENTRADAS DE PRODUCTOS\n")
            .append("Fecha del informe: ").append(LocalDate.now()).append('\n')
            .append("Generado: ").append(LocalDateTime.now().format(
                DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
            )).append('\n')
            .append("Registros: ").append(registros)
            .append("    Unidades recibidas: ").append(unidades)
            .append("    Costo acumulado: ")
            .append(String.format(Locale.ROOT, "$%.2f", costoTotal)).append("\n\n")
            .append(borde).append('\n')
            .append(InformeTexto.fila(encabezados, anchos)).append('\n')
            .append(borde).append('\n');
        for (String[] entrada : entradas) {
            informe.append(InformeTexto.fila(entrada, anchos)).append('\n');
        }
        return informe.append(borde).append('\n').append("Fin del informe").toString();
    }

    private void exportarInformeVentas(TableView<String[]> tabla, double totalDia, int cantidadVentas) {
        Path ruta = AyudasArchivo.elegirRutaTxt(contenidoCentro.getScene().getWindow(),
            "Guardar informe de ventas", "informe-ventas-" + LocalDate.now() + ".txt");
        if (ruta == null) {
            return;
        }
        if (AyudasArchivo.escribirTxt(ruta, crearContenidoInforme(tabla.getItems(), totalDia, cantidadVentas))) {
            Navegador.avisar("Informe exportado", "El informe se guardó correctamente en:\n" + ruta);
        } else {
            Navegador.avisar("Error al exportar", "No se pudo guardar el informe.");
        }
    }

    private String crearContenidoInforme(List<String[]> ventas, double totalDia, int cantidadVentas) {
        int[] anchos = {14, 20, 26, 16, 8, 12};
        String[] encabezados = {"FOLIO", "CLIENTE", "PRODUCTO", "FECHA Y HORA", "UNIDADES", "TOTAL"};
        String borde = InformeTexto.borde(anchos);
        StringBuilder informe = new StringBuilder();
        String titulo = "TECH-FLOW | INFORME DE VENTAS";
        informe.append(titulo).append('\n');
        informe.append("Fecha del informe: ").append(LocalDate.now()).append('\n');
        informe.append("Generado: ").append(LocalDateTime.now().format(
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")
        )).append('\n');
        informe.append("Ventas confirmadas: ").append(cantidadVentas)
                .append("    Total del día: ")
                .append(String.format(Locale.ROOT, "$%.2f", totalDia)).append("\n\n");
        informe.append(borde).append('\n');
        informe.append(InformeTexto.fila(encabezados, anchos)).append('\n');
        informe.append(borde).append('\n');
        for (String[] venta : ventas) {
            String[] columnas = {
                valorVenta(venta, 0),
                valorVenta(venta, 4),
                valorVenta(venta, 6),
                formatearFechaVenta(valorVenta(venta, 10)),
                valorVenta(venta, 7),
                formatearTotalVenta(valorVenta(venta, 9))
            };
            informe.append(InformeTexto.fila(columnas, anchos)).append('\n');
        }
        informe.append(borde).append('\n');
        informe.append("Fin del informe");
        return informe.toString();
    }

    private String valorVenta(String[] fila, int indice) {
        return indice < fila.length && !fila[indice].isBlank() ? fila[indice].trim() : "—";
    }

    private String formatearFechaVenta(String fecha) {
        try {
            return LocalDateTime.parse(fecha).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm"));
        } catch (DateTimeParseException e) {
            return fecha.length() > 16 ? fecha.substring(0, 16) : fecha;
        }
    }

    private String formatearTotalVenta(String total) {
        try {
            return String.format(Locale.ROOT, "$%.2f", Double.parseDouble(total));
        } catch (NumberFormatException e) {
            return "—";
        }
    }

    /* ----------- EMPLEADOS ----------- */

    @FXML
    private void mostrarEmpleados() {
        seleccionarPestana(navEmpleados);
        lblTituloSeccion.setText("Empleados");
        contenidoCentro.getChildren().clear();

        VBox seccion = new VBox(15);
        seccion.setAlignment(Pos.TOP_LEFT);
        List<String[]> filas = motorCSV.leerCSV(motorCSV.rutaDatos(ArchivosCSV.EMPLEADOS).toString());

        TableView<String[]> tabla = new TableView<>();
        configurarTablaAdmin(tabla);
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabla.getSelectionModel().setSelectionMode(SelectionMode.SINGLE);

        TableColumn<String[], String> colCi = new TableColumn<>("CI");
        colCi.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[0]));
        colCi.setPrefWidth(180);

        TableColumn<String[], String> colNombre = new TableColumn<>("Nombre");
        colNombre.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[1]));
        colNombre.setPrefWidth(260);

        TableColumn<String[], String> colRol = new TableColumn<>("Rol");
        colRol.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[2]));
        colRol.setPrefWidth(180);

        tabla.getColumns().addAll(colCi, colNombre, colRol);

        for (int i = 1; i < filas.size(); i++) {
            String[] fila = filas.get(i);
            if (fila.length < 4 || fila[0].equalsIgnoreCase("ci")) {
                continue;
            }
            tabla.getItems().add(fila);
        }

        Label titulo = new Label("Equipo de trabajo");
        titulo.getStyleClass().add("ventas-titulo");
        Label subtitulo = new Label("Consulta y administra los usuarios del sistema.");
        subtitulo.getStyleClass().add("ventas-subtitulo");
        Label cantidadEmpleados = new Label(tabla.getItems().size() + " empleados");
        cantidadEmpleados.getStyleClass().add("critico-contador");

        Button btnAnadir = new Button("Añadir empleado");
        btnAnadir.getStyleClass().add("boton-exportar");
        btnAnadir.setOnAction(event -> mostrarDialogoAnadirEmpleado());

        Button btnEditar = new Button("Editar datos");
        btnEditar.getStyleClass().add("boton-mas");
        btnEditar.disableProperty().bind(tabla.getSelectionModel().selectedItemProperty().isNull());
        btnEditar.setOnAction(event ->
                mostrarDialogoEditarEmpleado(tabla.getSelectionModel().getSelectedItem()));

        Button btnRestablecerContrasena = new Button("Restablecer contraseña");
        btnRestablecerContrasena.getStyleClass().add("boton-rol");
        btnRestablecerContrasena.disableProperty().bind(
                tabla.getSelectionModel().selectedItemProperty().isNull());
        btnRestablecerContrasena.setOnAction(event ->
                mostrarDialogoRestablecerContrasena(tabla.getSelectionModel().getSelectedItem()));

        Button btnEliminar = new Button("Eliminar seleccionado");
        btnEliminar.getStyleClass().add("boton-eliminar-empleado");
        btnEliminar.disableProperty().bind(tabla.getSelectionModel().selectedItemProperty().isNull());
        btnEliminar.setOnAction(event -> eliminarEmpleadoSeleccionado(tabla));

        Button btnFondoCambio = new Button("Fondo de cambio");
        btnFondoCambio.getStyleClass().add("boton-rol");
        btnFondoCambio.disableProperty().bind(tabla.getSelectionModel().selectedItemProperty().isNull());
        btnFondoCambio.setOnAction(event -> gestionarFondoVendedor(tabla.getSelectionModel().getSelectedItem()));

        FlowPane acciones = new FlowPane(8, 8,
                btnAnadir, btnEditar, btnRestablecerContrasena, btnFondoCambio, btnEliminar);
        acciones.setAlignment(Pos.CENTER_RIGHT);
        VBox encabezado = new VBox(5, titulo, subtitulo);
        HBox.setHgrow(encabezado, Priority.ALWAYS);
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox cabecera = new HBox(12, encabezado, cantidadEmpleados, espacio, acciones);
        cabecera.setAlignment(Pos.CENTER_LEFT);

        VBox tarjeta = new VBox(12, tabla);
        tarjeta.getStyleClass().add("ventas-tabla-card");
        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox.setVgrow(tarjeta, Priority.ALWAYS);
        seccion.getChildren().addAll(cabecera, tarjeta);
        VBox.setVgrow(seccion, Priority.ALWAYS);
        seccion.setFillWidth(true);

        ScrollPane scroll = new ScrollPane(seccion);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        contenidoCentro.getChildren().add(scroll);
    }

    private void mostrarDialogoAnadirEmpleado() {
        TextField ci = new TextField();
        ci.setPromptText("8 o 9 dígitos");
        TextField nombre = new TextField();
        nombre.setPromptText("Nombre completo");
        ComboBox<Rol> rol = crearSelectorRol();
        PasswordField contrasena = new PasswordField();
        contrasena.setPromptText("Contraseña");

        Label estadoCi = crearEstadoCampo();
        Label estadoNombre = crearEstadoCampo();
        Label estadoRol = crearEstadoCampo();
        Label estadoContrasena = crearEstadoCampo();
        Label errorFormulario = new Label();
        errorFormulario.getStyleClass().add("mensaje");
        errorFormulario.setWrapText(true);
        errorFormulario.setVisible(false);
        errorFormulario.setManaged(false);

        actualizarEstadoCampo(ci, estadoCi, false, "Campo obligatorio", "Campo obligatorio");
        actualizarEstadoCampo(nombre, estadoNombre, false, "Campo obligatorio", "Campo obligatorio");
        actualizarEstadoCampo(rol, estadoRol, false, "Selecciona un rol", "Campo obligatorio");
        actualizarEstadoCampo(contrasena, estadoContrasena, false,
            "Campo obligatorio · mínimo 6 caracteres", "Campo obligatorio · mínimo 6 caracteres");

        ci.textProperty().addListener((observable, anterior, valor) -> {
            actualizarEstadoCi(ci, estadoCi, valor);
            limpiarErrorFormulario(errorFormulario);
        });
        nombre.textProperty().addListener((observable, anterior, valor) -> {
            actualizarEstadoNombre(nombre, estadoNombre, valor);
            limpiarErrorFormulario(errorFormulario);
        });
        contrasena.textProperty().addListener((observable, anterior, valor) -> {
            actualizarEstadoContrasena(contrasena, estadoContrasena, valor);
            limpiarErrorFormulario(errorFormulario);
        });
        rol.valueProperty().addListener((observable, anterior, valor) ->
        {
            actualizarEstadoCampo(rol, estadoRol, valor != null,
                "Selecciona un rol", "Rol seleccionado correctamente");
            limpiarErrorFormulario(errorFormulario);
        });

        VBox formulario = new VBox(8,
            campoEmpleado("CI (8 o 9 dígitos)", ci, estadoCi),
            campoEmpleado("Nombre completo", nombre, estadoNombre),
            campoEmpleado("Rol", rol, estadoRol),
            campoEmpleado("Contraseña", contrasena, estadoContrasena),
            errorFormulario
        );
        formulario.getStyleClass().add("producto-dialog-content");
        Button botonGuardar = new Button("Guardar empleado");
        botonGuardar.getStyleClass().add("boton-mas");
        Button botonCancelar = new Button("Cancelar");
        botonCancelar.getStyleClass().add("boton-rol");
        HBox botones = new HBox(10, botonGuardar, botonCancelar);
        botones.setAlignment(Pos.CENTER_RIGHT);
        formulario.getChildren().add(botones);
        botonCancelar.setOnAction(e -> Navegador.cerrarOverlay());
        botonGuardar.setOnAction(e -> {
            errorFormulario.setVisible(false);
            errorFormulario.setManaged(false);
            try {
                validarDatosEmpleado(ci.getText(), nombre.getText(), contrasena.getText(), rol.getValue(), true);
                validarEmpleadoDuplicado(ci.getText().trim(), nombre.getText().trim());
            } catch (ErrorValidacionEmpleado ex) {
                errorFormulario.setText(ex.getMessage());
                errorFormulario.setVisible(true);
                errorFormulario.setManaged(true);
                switch (ex.getCampo()) {
                    case "ci" -> {
                        marcarCampoInvalido(ci, estadoCi, ex.getMessage());
                        ci.requestFocus();
                    }
                    case "nombre" -> {
                        marcarCampoInvalido(nombre, estadoNombre, ex.getMessage());
                        nombre.requestFocus();
                    }
                    case "contrasena" -> {
                        marcarCampoInvalido(contrasena, estadoContrasena, ex.getMessage());
                        contrasena.requestFocus();
                    }
                    case "rol" -> {
                        marcarCampoInvalido(rol, estadoRol, ex.getMessage());
                        rol.requestFocus();
                    }
                    default -> { }
                }
                return;
            }
            Empleado nuevo = new Empleado(ci.getText().trim(), nombre.getText().trim(), contrasena.getText(), rol.getValue());
            if (gestor.anadirEmpleado(nuevo)) {
                Navegador.cerrarOverlay();
                mostrarEmpleados();
                Navegador.avisar("Empleado añadido", "El empleado se registró correctamente.");
            } else {
                errorFormulario.setText("No se pudo guardar el empleado. Revisa los datos e inténtalo nuevamente.");
                errorFormulario.setVisible(true);
                errorFormulario.setManaged(true);
            }
        });
        Navegador.mostrarOverlay(
            Navegador.tarjeta("Añadir empleado", "Los campos marcados con * son obligatorios.", formulario));
    }

    private ComboBox<Rol> crearSelectorRol() {
        ComboBox<Rol> rol = new ComboBox<>();
        rol.getItems().setAll(Rol.values());
        rol.setPromptText("Selecciona un rol");
        rol.setMaxWidth(Double.MAX_VALUE);
        rol.setConverter(new StringConverter<>() {
            @Override
            public String toString(Rol valor) {
                if (valor == null) {
                    return "";
                }
                return switch (valor) {
                    case ADMINISTRADOR -> "Administrador";
                    case CAJERO -> "Cajero";
                    case ALMACENERO -> "Almacenero";
                };
            }

            @Override
            public Rol fromString(String valor) {
                return null;
            }
        });
        return rol;
    }

    private void mostrarDialogoEditarEmpleado(String[] seleccionado) {
        if (seleccionado == null || seleccionado.length < 4) {
            return;
        }

        String ciOriginal = seleccionado[0];
        TextField ci = new TextField(ciOriginal);
        ci.setPromptText("8 o 9 dígitos");
        TextField nombre = new TextField(seleccionado[1]);
        nombre.setPromptText("Nombre completo");
        ComboBox<Rol> rol = crearSelectorRol();
        try {
            rol.setValue(Rol.valueOf(seleccionado[2].trim().toUpperCase(Locale.ROOT)));
        } catch (IllegalArgumentException ex) {
            rol.setValue(null);
        }

        Label estadoCi = crearEstadoCampo();
        Label estadoNombre = crearEstadoCampo();
        Label estadoRol = crearEstadoCampo();
        Label errorFormulario = new Label();
        errorFormulario.getStyleClass().add("mensaje");
        errorFormulario.setWrapText(true);
        errorFormulario.setVisible(false);
        errorFormulario.setManaged(false);

        actualizarEstadoCi(ci, estadoCi, ci.getText());
        actualizarEstadoNombre(nombre, estadoNombre, nombre.getText());
        actualizarEstadoCampo(rol, estadoRol, rol.getValue() != null,
                "Selecciona un rol", "Rol seleccionado correctamente");

        ci.textProperty().addListener((observable, anterior, valor) -> {
            actualizarEstadoCi(ci, estadoCi, valor);
            limpiarErrorFormulario(errorFormulario);
        });
        nombre.textProperty().addListener((observable, anterior, valor) -> {
            actualizarEstadoNombre(nombre, estadoNombre, valor);
            limpiarErrorFormulario(errorFormulario);
        });
        rol.valueProperty().addListener((observable, anterior, valor) -> {
            actualizarEstadoCampo(rol, estadoRol, valor != null,
                    "Selecciona un rol", "Rol seleccionado correctamente");
            limpiarErrorFormulario(errorFormulario);
        });

        VBox formulario = new VBox(8,
                campoEmpleado("CI (8 o 9 dígitos)", ci, estadoCi),
                campoEmpleado("Nombre completo", nombre, estadoNombre),
                campoEmpleado("Rol", rol, estadoRol),
                errorFormulario);
        formulario.getStyleClass().add("producto-dialog-content");
        Button botonGuardar = new Button("Guardar cambios");
        botonGuardar.getStyleClass().add("boton-mas");
        Button botonCancelar = new Button("Cancelar");
        botonCancelar.getStyleClass().add("boton-rol");
        HBox botones = new HBox(10, botonGuardar, botonCancelar);
        botones.setAlignment(Pos.CENTER_RIGHT);
        formulario.getChildren().add(botones);
        botonCancelar.setOnAction(event -> Navegador.cerrarOverlay());
        botonGuardar.setOnAction(event -> {
            errorFormulario.setVisible(false);
            errorFormulario.setManaged(false);
            try {
                validarDatosEmpleado(ci.getText(), nombre.getText(), "", rol.getValue(), false);
                validarEmpleadoDuplicado(ci.getText().trim(), nombre.getText().trim(), ciOriginal);
            } catch (ErrorValidacionEmpleado ex) {
                errorFormulario.setText(ex.getMessage());
                errorFormulario.setVisible(true);
                errorFormulario.setManaged(true);
                switch (ex.getCampo()) {
                    case "ci" -> {
                        marcarCampoInvalido(ci, estadoCi, ex.getMessage());
                        ci.requestFocus();
                    }
                    case "nombre" -> {
                        marcarCampoInvalido(nombre, estadoNombre, ex.getMessage());
                        nombre.requestFocus();
                    }
                    case "rol" -> {
                        marcarCampoInvalido(rol, estadoRol, ex.getMessage());
                        rol.requestFocus();
                    }
                    default -> { }
                }
                return;
            }

            Empleado actualizado = new Empleado(
                    ci.getText().trim(), nombre.getText().trim(), "", rol.getValue());
            if (gestor.actualizarEmpleado(ciOriginal, actualizado)) {
                Navegador.cerrarOverlay();
                mostrarEmpleados();
                Navegador.avisar("Empleado actualizado", "Los datos se guardaron correctamente.");
            } else {
                errorFormulario.setText("No se pudieron guardar los cambios. Revisa los datos e inténtalo nuevamente.");
                errorFormulario.setVisible(true);
                errorFormulario.setManaged(true);
            }
        });
        Navegador.mostrarOverlay(
                Navegador.tarjeta("Editar empleado", "Las validaciones se aplican antes de guardar.", formulario));
    }

    private void mostrarDialogoRestablecerContrasena(String[] seleccionado) {
        if (seleccionado == null || seleccionado.length < 2) {
            return;
        }

        PasswordField nuevaContrasena = new PasswordField();
        nuevaContrasena.setPromptText("Mínimo 6 caracteres");
        nuevaContrasena.getStyleClass().add("campo");
        TextField nuevaContrasenaVisible = new TextField();
        nuevaContrasenaVisible.setPromptText(nuevaContrasena.getPromptText());
        nuevaContrasenaVisible.getStyleClass().add("campo");
        nuevaContrasenaVisible.textProperty().bindBidirectional(nuevaContrasena.textProperty());
        nuevaContrasenaVisible.setVisible(false);
        nuevaContrasenaVisible.setManaged(false);
        ToggleButton alternarVisibilidad = new ToggleButton("◉");
        alternarVisibilidad.getStyleClass().add("boton-ver-contrasena");
        alternarVisibilidad.setAccessibleText("Mostrar nueva contraseña");
        alternarVisibilidad.selectedProperty().addListener((observable, anterior, visible) -> {
            nuevaContrasena.setVisible(!visible);
            nuevaContrasena.setManaged(!visible);
            nuevaContrasenaVisible.setVisible(visible);
            nuevaContrasenaVisible.setManaged(visible);
            alternarVisibilidad.setAccessibleText(
                    visible ? "Ocultar nueva contraseña" : "Mostrar nueva contraseña");
        });
        StackPane campoContrasena = new StackPane(nuevaContrasena, nuevaContrasenaVisible);
        campoContrasena.setMaxWidth(Double.MAX_VALUE);
        HBox.setHgrow(campoContrasena, Priority.ALWAYS);
        HBox filaContrasena = new HBox(6, campoContrasena, alternarVisibilidad);
        filaContrasena.setAlignment(Pos.CENTER_LEFT);

        Label estadoContrasena = crearEstadoCampo();
        Label errorFormulario = new Label();
        errorFormulario.getStyleClass().add("mensaje");
        errorFormulario.setWrapText(true);
        errorFormulario.setVisible(false);
        errorFormulario.setManaged(false);
        actualizarEstadoContrasena(nuevaContrasena, estadoContrasena, "");
        nuevaContrasena.textProperty().addListener((observable, anterior, valor) -> {
            actualizarEstadoContrasena(nuevaContrasena, estadoContrasena, valor);
            limpiarErrorFormulario(errorFormulario);
        });

        Label empleado = new Label("Empleado: " + seleccionado[1]);
        empleado.getStyleClass().add("texto-secundario");
        VBox formulario = new VBox(8,
                empleado,
                campoEmpleado("Nueva contraseña", filaContrasena, estadoContrasena),
                errorFormulario);
        formulario.getStyleClass().add("producto-dialog-content");
        Button botonGuardar = new Button("Guardar contraseña");
        botonGuardar.getStyleClass().add("boton-mas");
        Button botonCancelar = new Button("Cancelar");
        botonCancelar.getStyleClass().add("boton-rol");
        HBox botones = new HBox(10, botonGuardar, botonCancelar);
        botones.setAlignment(Pos.CENTER_RIGHT);
        formulario.getChildren().add(botones);
        botonCancelar.setOnAction(event -> Navegador.cerrarOverlay());
        botonGuardar.setOnAction(event -> {
            errorFormulario.setVisible(false);
            errorFormulario.setManaged(false);
            String nueva = nuevaContrasena.getText();
            if (!ValidadorDatos.contrasenaValida(nueva)) {
                String detalle = nueva == null || nueva.isEmpty()
                        ? "La nueva contraseña es obligatoria."
                        : "La nueva contraseña debe tener al menos 6 caracteres.";
                marcarCampoInvalido(nuevaContrasena, estadoContrasena, detalle);
                marcarCampoInvalido(nuevaContrasenaVisible, estadoContrasena, detalle);
                errorFormulario.setText(detalle);
                errorFormulario.setVisible(true);
                errorFormulario.setManaged(true);
                nuevaContrasena.requestFocus();
                return;
            }
            if (gestor.restablecerContrasenaEmpleado(seleccionado[0], nueva)) {
                Navegador.cerrarOverlay();
                mostrarEmpleados();
                Navegador.avisar(
                        "Contraseña restablecida",
                        "La contraseña nueva se guardó protegida; la anterior no se puede recuperar.");
            } else {
                errorFormulario.setText("No se pudo restablecer la contraseña. Inténtalo nuevamente.");
                errorFormulario.setVisible(true);
                errorFormulario.setManaged(true);
            }
        });
        Navegador.mostrarOverlay(Navegador.tarjeta(
                "Restablecer contraseña",
                "La contraseña actual no se muestra y no se puede recuperar.",
                formulario));
    }

    private VBox campoEmpleado(String titulo, Region campo, Label estado) {
        return campoEmpleado(titulo, campo, estado, true);
    }

    private VBox campoEmpleado(String titulo, Region campo, Label estado, boolean obligatorio) {
        Label etiqueta = etiquetaCampo(titulo + (obligatorio ? " *" : ""));
        VBox contenedor = new VBox(4, etiqueta, campo, estado);
        contenedor.setMaxWidth(Double.MAX_VALUE);
        return contenedor;
    }

    private Label crearEstadoCampo() {
        Label estado = new Label();
        estado.setWrapText(true);
        return estado;
    }

    private void actualizarEstadoCi(TextField campo, Label estado, String valor) {
        String texto = valor == null ? "" : valor.trim();
        if (texto.isEmpty()) {
            actualizarEstadoCampo(campo, estado, false, "Campo obligatorio", "Campo obligatorio");
        } else if (!ValidadorDatos.ciEmpleadoValida(texto)) {
            actualizarEstadoCampo(campo, estado, false,
                "La CI debe contener entre 8 y 9 dígitos numéricos.", "");
        } else {
            actualizarEstadoCampo(campo, estado, true, "", "Identificador válido");
        }
    }

    private void actualizarEstadoNombre(TextField campo, Label estado, String valor) {
        String texto = valor == null ? "" : valor.trim();
        if (texto.isEmpty()) {
            actualizarEstadoCampo(campo, estado, false, "Campo obligatorio", "Campo obligatorio");
        } else if (!ValidadorDatos.nombreEmpleadoValido(texto)) {
            actualizarEstadoCampo(campo, estado, false,
                "Escribe un nombre válido con al menos 3 letras.", "");
        } else {
            actualizarEstadoCampo(campo, estado, true, "", "Nombre válido");
        }
    }

    private void actualizarEstadoContrasena(PasswordField campo, Label estado, String valor) {
        if (valor == null || valor.isEmpty()) {
            actualizarEstadoCampo(campo, estado, false,
                "Campo obligatorio · mínimo 6 caracteres", "Campo obligatorio · mínimo 6 caracteres");
        } else if (!ValidadorDatos.contrasenaValida(valor)) {
            int faltantes = 6 - valor.length();
            actualizarEstadoCampo(campo, estado, false,
                "Mínimo 6 caracteres · faltan " + faltantes + ".", "");
        } else {
            actualizarEstadoCampo(campo, estado, true, "", "Contraseña válida · 6 caracteres o más");
        }
    }

    private void actualizarEstadoCampo(Region campo, Label estado, boolean valido,
                                       String error, String pendiente) {
        campo.getStyleClass().removeAll("campo-estado-invalido", "campo-estado-valido");
        estado.getStyleClass().removeAll("estado-campo-error", "estado-campo-valido", "estado-campo-pendiente");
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

    private void marcarCampoInvalido(Region campo, Label estado, String mensaje) {
        campo.getStyleClass().remove("campo-estado-valido");
        if (!campo.getStyleClass().contains("campo-estado-invalido")) {
            campo.getStyleClass().add("campo-estado-invalido");
        }
        estado.getStyleClass().removeAll("estado-campo-valido", "estado-campo-pendiente");
        if (!estado.getStyleClass().contains("estado-campo-error")) {
            estado.getStyleClass().add("estado-campo-error");
        }
        estado.setText(mensaje);
    }

    private void limpiarErrorFormulario(Label errorFormulario) {
        errorFormulario.setText("");
        errorFormulario.setVisible(false);
        errorFormulario.setManaged(false);
    }

    private void validarDatosEmpleado(String ci, String nombre, String contrasena, Rol rol,
                                      boolean contrasenaObligatoria)
            throws ErrorValidacionEmpleado {
        if (ci == null || ci.isBlank()) {
            throw new ErrorValidacionEmpleado("ci", "Cédula / identificador: este campo es obligatorio.");
        }
        if (!ValidadorDatos.ciEmpleadoValida(ci)) {
            throw new ErrorValidacionEmpleado("ci",
                "CI inválida: debe contener entre 8 y 9 dígitos numéricos.");
        }
        if (nombre == null || nombre.isBlank()) {
            throw new ErrorValidacionEmpleado("nombre", "Nombre completo: este campo es obligatorio.");
        }
        if (!ValidadorDatos.nombreEmpleadoValido(nombre)) {
            throw new ErrorValidacionEmpleado("nombre",
                "Nombre completo inválido: debe incluir al menos 3 letras y no contener símbolos no permitidos.");
        }
        if (rol == null) {
            throw new ErrorValidacionEmpleado("rol", "Rol: selecciona una opción para continuar.");
        }
        if (contrasenaObligatoria && (contrasena == null || contrasena.isEmpty())) {
            throw new ErrorValidacionEmpleado("contrasena", "Contraseña: este campo es obligatorio.");
        }
        if (contrasena != null && !contrasena.isEmpty()
                && !ValidadorDatos.contrasenaValida(contrasena)) {
            throw new ErrorValidacionEmpleado("contrasena",
                "Contraseña inválida: debe tener al menos 6 caracteres.");
        }
    }

    private void validarEmpleadoDuplicado(String ci, String nombre) throws ErrorValidacionEmpleado {
        validarEmpleadoDuplicado(ci, nombre, null);
    }

    private void validarEmpleadoDuplicado(String ci, String nombre, String ciExcluida)
            throws ErrorValidacionEmpleado {
        List<String[]> empleados = motorCSV.leerCSV(
            motorCSV.rutaDatos(ArchivosCSV.EMPLEADOS).toString());
        for (int i = 1; i < empleados.size(); i++) {
            String[] fila = empleados.get(i);
            if (ciExcluida != null && fila.length > 0
                    && fila[0].equalsIgnoreCase(ciExcluida)) {
                continue;
            }
            if (fila.length > 1 && fila[0].equalsIgnoreCase(ci)) {
                throw new ErrorValidacionEmpleado("ci",
                    "Cédula / identificador duplicado: ya existe un empleado con ese identificador.");
            }
            if (fila.length > 1 && fila[1].equalsIgnoreCase(nombre)) {
                throw new ErrorValidacionEmpleado("nombre",
                    "Nombre duplicado: ya existe un empleado con ese nombre.");
            }
        }
    }

    private static final class ErrorValidacionEmpleado extends Exception {
        private final String campo;

        private ErrorValidacionEmpleado(String campo, String mensaje) {
            super(mensaje);
            this.campo = campo;
        }

        private String getCampo() {
            return campo;
        }
    }

    private Label etiquetaCampo(String texto) {
        Label etiqueta = new Label(texto);
        etiqueta.getStyleClass().add("etiqueta");
        return etiqueta;
    }

    private void eliminarEmpleadoSeleccionado(TableView<String[]> tabla) {
        String[] seleccionado = tabla.getSelectionModel().getSelectedItem();
        if (seleccionado == null || seleccionado.length == 0) {
            return;
        }
        Navegador.confirmar("Eliminar empleado",
            "¿Eliminar a " + seleccionado[1] + "? Se quitará el acceso de este empleado al sistema. Esta acción no se puede deshacer.",
            () -> {
                if (gestor.eliminarEmpleado(seleccionado[0])) {
                    mostrarEmpleados();
                } else {
                    Navegador.avisar(
                        "No se pudo eliminar",
                        "No se puede eliminar el último administrador o el registro cambió."
                    );
                }
            });
    }

    /* ----------- PRODUCTOS ----------- */

    @FXML
    private void mostrarProductos() {
        seleccionarPestana(navProductos);
        lblTituloSeccion.setText("Productos");
        contenidoCentro.getChildren().clear();

        VBox seccion = new VBox(15);
        seccion.setAlignment(Pos.TOP_LEFT);
        List<String[]> filas = motorCSV.leerCSV(motorCSV.rutaDatos(ArchivosCSV.INVENTARIO).toString());

        TableView<String[]> tabla = new TableView<>();
        configurarTablaAdmin(tabla);
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabla.getSelectionModel().setSelectionMode(SelectionMode.SINGLE);

        TableColumn<String[], String> colId = new TableColumn<>("ID");
        colId.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[0]));
        colId.setPrefWidth(140);

        TableColumn<String[], String> colNombre = new TableColumn<>("Nombre");
        colNombre.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[1]));
        colNombre.setPrefWidth(220);

        TableColumn<String[], String> colMarca = new TableColumn<>("Marca");
        colMarca.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[2]));
        colMarca.setPrefWidth(130);

        TableColumn<String[], String> colCategoria = new TableColumn<>("Categoría");
        colCategoria.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[3]));
        colCategoria.setPrefWidth(130);

        TableColumn<String[], String> colPrecioEntrada = new TableColumn<>("Precio compra");
        colPrecioEntrada.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(
                formatearTotalVenta(param.getValue()[5])));
        colPrecioEntrada.setPrefWidth(120);

        TableColumn<String[], String> colPrecioVenta = new TableColumn<>("Precio Venta");
        colPrecioVenta.setCellValueFactory(param -> {
            return new javafx.beans.property.SimpleStringProperty(formatearTotalVenta(param.getValue()[6]));
        });
        colPrecioVenta.setPrefWidth(120);

        TableColumn<String[], String> colStock = new TableColumn<>("Stock");
        colStock.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[7]));
        colStock.setPrefWidth(90);

        tabla.getColumns().addAll(
            colId, colNombre, colMarca, colCategoria,
            colPrecioEntrada, colPrecioVenta, colStock
        );

        for (int i = 1; i < filas.size(); i++) {
            String[] fila = filas.get(i);
            if (fila.length < 8 || fila[0].equalsIgnoreCase("idProducto")) {
                continue;
            }
            tabla.getItems().add(fila);
        }

        Label titulo = new Label("Catálogo de productos");
        titulo.getStyleClass().add("ventas-titulo");
        Label subtitulo = new Label("Consulta, edita y elimina productos registrados en el inventario.");
        subtitulo.getStyleClass().add("ventas-subtitulo");
        VBox encabezado = new VBox(5, titulo, subtitulo);

        Label cantidadProductos = new Label(tabla.getItems().size() + " productos");
        cantidadProductos.getStyleClass().add("critico-contador");

        Button btnEditar = new Button("Editar seleccionado");
        btnEditar.getStyleClass().add("boton-exportar");
        btnEditar.disableProperty().bind(tabla.getSelectionModel().selectedItemProperty().isNull());
        btnEditar.setOnAction(event -> editarProductoSeleccionado(tabla));

        Button btnEliminar = new Button("Eliminar seleccionado");
        btnEliminar.getStyleClass().add("boton-eliminar-empleado");
        btnEliminar.disableProperty().bind(tabla.getSelectionModel().selectedItemProperty().isNull());
        btnEliminar.setOnAction(event -> eliminarProductoSeleccionado(tabla));

        HBox acciones = new HBox(10, btnEditar, btnEliminar);
        acciones.setAlignment(Pos.CENTER_RIGHT);
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox cabecera = new HBox(12, encabezado, cantidadProductos, espacio, acciones);
        cabecera.setAlignment(Pos.CENTER_LEFT);

        VBox tarjeta = new VBox(12, tabla);
        tarjeta.getStyleClass().add("ventas-tabla-card");
        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox.setVgrow(tarjeta, Priority.ALWAYS);
        seccion.getChildren().addAll(cabecera, tarjeta);
        VBox.setVgrow(seccion, Priority.ALWAYS);
        seccion.setFillWidth(true);

        ScrollPane scroll = new ScrollPane(seccion);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        contenidoCentro.getChildren().add(scroll);
    }

    private VBox campoEnDialogo(String titulo, Region campo) {
        VBox contenedor = new VBox(5, etiquetaCampo(titulo), campo);
        HBox.setHgrow(contenedor, Priority.ALWAYS);
        return contenedor;
    }

    private VBox campoEnDialogo(String titulo, Region campo, Label estado) {
        VBox contenedor = campoEnDialogo(titulo, campo);
        contenedor.getChildren().add(estado);
        return contenedor;
    }

    private void editarProductoSeleccionado(TableView<String[]> tabla) {
        String[] seleccionado = tabla.getSelectionModel().getSelectedItem();
        if (seleccionado == null || seleccionado.length < 8) {
            return;
        }

        TextField nombre = new TextField(seleccionado[1]);
        TextField marca = new TextField(seleccionado[2]);
        TextField categoria = new TextField(seleccionado[3]);
        TextField descripcion = new TextField(seleccionado[4]);
        TextField precioEntrada = new TextField(seleccionado[5]);
        TextField precioVenta = new TextField(seleccionado[6]);
        Label errorFormulario = new Label();
        errorFormulario.getStyleClass().add("mensaje");
        errorFormulario.setWrapText(true);
        errorFormulario.setVisible(false);
        errorFormulario.setManaged(false);

        VBox formulario = new VBox(8,
            campoEnDialogo("ID (no editable)", new Label(seleccionado[0])),
            campoEnDialogo("Nombre", nombre),
            campoEnDialogo("Marca", marca),
            campoEnDialogo("Categoría", categoria),
            campoEnDialogo("Descripción", descripcion),
            new HBox(10,
                campoEnDialogo("Precio de compra", precioEntrada),
                campoEnDialogo("Precio de venta", precioVenta)),
            new Label("Stock actual: " + seleccionado[7] + " (se modifica desde Almacén)"),
            errorFormulario);

        Button guardar = new Button("Guardar cambios");
        guardar.getStyleClass().add("boton-mas");
        Button cancelar = new Button("Cancelar");
        cancelar.getStyleClass().add("boton-rol");
        HBox botones = new HBox(10, guardar, cancelar);
        botones.setAlignment(Pos.CENTER_RIGHT);
        formulario.getChildren().add(botones);
        cancelar.setOnAction(event -> Navegador.cerrarOverlay());
        guardar.setOnAction(event -> {
            errorFormulario.setText("");
            errorFormulario.setVisible(false);
            errorFormulario.setManaged(false);

            String nombreProducto = nombre.getText().trim();
            String marcaProducto = marca.getText().trim();
            String categoriaProducto = categoria.getText().trim();
            String descripcionProducto = descripcion.getText().trim();
            if (!ValidadorDatos.textoValido(nombreProducto)) {
                mostrarErrorProducto(errorFormulario, "Ingresa un nombre válido para el producto.");
                nombre.requestFocus();
                return;
            }
            if (!ValidadorDatos.textoValido(marcaProducto)
                    || !ValidadorDatos.textoValido(categoriaProducto)
                    || !ValidadorDatos.textoValido(descripcionProducto)) {
                mostrarErrorProducto(errorFormulario, "Marca, categoría y descripción deben contener texto válido.");
                return;
            }

            try {
                double compra = Double.parseDouble(precioEntrada.getText().trim().replace(',', '.'));
                double venta = Double.parseDouble(precioVenta.getText().trim().replace(',', '.'));
                int stock = Integer.parseInt(seleccionado[7]);
                if (!Double.isFinite(compra) || !Double.isFinite(venta) || compra <= 0) {
                    mostrarErrorProducto(errorFormulario, "Ingresa precios válidos y un precio de compra mayor que cero.");
                    return;
                }
                if (venta <= compra) {
                    mostrarErrorProducto(errorFormulario,
                            "El precio de venta debe ser mayor que el precio de compra.");
                    precioVenta.requestFocus();
                    return;
                }

                Producto actualizado = new Producto(seleccionado[0], nombreProducto, compra, venta,
                        descripcionProducto, stock, marcaProducto, categoriaProducto);
                if (!gestor.actualizarProducto(actualizado)) {
                    mostrarErrorProducto(errorFormulario,
                            "No se pudo actualizar el producto. Verifica los datos e inténtalo nuevamente.");
                    return;
                }

                Navegador.cerrarOverlay();
                mostrarProductos();
                Navegador.avisar("Producto actualizado", "Los cambios se guardaron correctamente.");
            } catch (NumberFormatException ex) {
                mostrarErrorProducto(errorFormulario, "Los precios del producto no tienen un formato válido.");
            }
        });

        Navegador.mostrarOverlay(
            Navegador.tarjeta("Editar producto", "Actualiza sus datos. El ID y el stock no se pueden editar aquí.",
                    formulario));
    }

    private void mostrarErrorProducto(Label errorFormulario, String mensaje) {
        errorFormulario.setText(mensaje);
        errorFormulario.setVisible(true);
        errorFormulario.setManaged(true);
    }

    private void eliminarProductoSeleccionado(TableView<String[]> tabla) {
        String[] seleccionado = tabla.getSelectionModel().getSelectedItem();
        if (seleccionado == null || seleccionado.length == 0) {
            return;
        }
        Navegador.confirmar("Eliminar producto",
            "¿Eliminar " + seleccionado[1] + "? Se quitará este producto del inventario. Esta acción no se puede deshacer.",
            () -> {
                if (gestor.eliminarProducto(seleccionado[0])) {
                    mostrarProductos();
                } else {
                    Navegador.avisar("No se pudo eliminar", "El producto ya no existe en el inventario.");
                }
            });
    }

    /* ----------- PROVEEDORES ----------- */

    @FXML
    private void mostrarProveedores() {
        seleccionarPestana(navProveedores);
        lblTituloSeccion.setText("Proveedores");
        contenidoCentro.getChildren().clear();

        VBox seccion = new VBox(15);
        seccion.setAlignment(Pos.TOP_LEFT);
        List<String[]> filas = motorCSV.leerCSV(motorCSV.rutaDatos(ArchivosCSV.PROVEEDORES).toString());

        TableView<String[]> tabla = new TableView<>();
        configurarTablaAdmin(tabla);
        tabla.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        tabla.getSelectionModel().setSelectionMode(SelectionMode.SINGLE);

        TableColumn<String[], String> colId = new TableColumn<>("ID Proveedor");
        colId.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[0]));
        colId.setPrefWidth(190);

        TableColumn<String[], String> colNombre = new TableColumn<>("Nombre");
        colNombre.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[1]));
        colNombre.setPrefWidth(320);

        TableColumn<String[], String> colContacto = new TableColumn<>("Contacto");
        colContacto.setCellValueFactory(param -> new javafx.beans.property.SimpleStringProperty(param.getValue()[2]));
        colContacto.setPrefWidth(200);

        tabla.getColumns().addAll(colId, colNombre, colContacto);

        for (int i = 1; i < filas.size(); i++) {
            String[] fila = filas.get(i);
            if (fila.length < 3 || fila[0].equalsIgnoreCase("idProveedor")) {
                continue;
            }
            tabla.getItems().add(fila);
        }

        Label titulo = new Label("Directorio de proveedores");
        titulo.getStyleClass().add("ventas-titulo");
        Label subtitulo = new Label("Consulta y administra tus proveedores.");
        subtitulo.getStyleClass().add("ventas-subtitulo");
        VBox encabezado = new VBox(5, titulo, subtitulo);

        Label cantidadProveedores = new Label(tabla.getItems().size() + " proveedores");
        cantidadProveedores.getStyleClass().add("critico-contador");

        Button btnAnadir = new Button("Añadir proveedor");
        btnAnadir.getStyleClass().add("boton-exportar");
        btnAnadir.setOnAction(event -> mostrarDialogoAnadirProveedor());

        Button btnEliminar = new Button("Eliminar seleccionado");
        btnEliminar.getStyleClass().add("boton-eliminar-empleado");
        btnEliminar.disableProperty().bind(tabla.getSelectionModel().selectedItemProperty().isNull());
        btnEliminar.setOnAction(event -> eliminarProveedorSeleccionado(tabla));

        HBox acciones = new HBox(10, btnAnadir, btnEliminar);
        acciones.setAlignment(Pos.CENTER_RIGHT);
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox cabecera = new HBox(12, encabezado, cantidadProveedores, espacio, acciones);
        cabecera.setAlignment(Pos.CENTER_LEFT);

        VBox tarjeta = new VBox(12, tabla);
        tarjeta.getStyleClass().add("ventas-tabla-card");
        VBox.setVgrow(tabla, Priority.ALWAYS);
        VBox.setVgrow(tarjeta, Priority.ALWAYS);
        seccion.getChildren().addAll(cabecera, tarjeta);
        VBox.setVgrow(seccion, Priority.ALWAYS);
        seccion.setFillWidth(true);

        ScrollPane scroll = new ScrollPane(seccion);
        scroll.setFitToWidth(true);
        scroll.setHbarPolicy(ScrollPane.ScrollBarPolicy.NEVER);
        scroll.setVbarPolicy(ScrollPane.ScrollBarPolicy.AS_NEEDED);
        VBox.setVgrow(scroll, Priority.ALWAYS);

        contenidoCentro.getChildren().add(scroll);
    }

    private void mostrarDialogoAnadirProveedor() {
        TextField codigo = new TextField();
        codigo.setText(gestor.generarIdProveedor());
        codigo.setEditable(false);
        codigo.getStyleClass().add("identificador-generado");
        TextField nombre = new TextField();
        nombre.setPromptText("Nombre o razón social");
        TextField contacto = new TextField();
        contacto.setPromptText("Teléfono de contacto");

        Label estadoCodigo = new Label();
        Label estadoNombre = new Label();
        Label estadoContacto = new Label();
        actualizarEstadoCodigoProveedor(codigo, estadoCodigo);
        actualizarEstadoNombreProveedor(nombre, estadoNombre);
        actualizarEstadoContactoProveedor(contacto, estadoContacto);

        Label errorFormulario = new Label();
        errorFormulario.getStyleClass().add("mensaje");
        errorFormulario.setWrapText(true);
        errorFormulario.setVisible(false);
        errorFormulario.setManaged(false);

        VBox formulario = new VBox(8,
            campoEnDialogo("ID generado automáticamente", codigo, estadoCodigo),
            campoEnDialogo("Nombre o razón social", nombre, estadoNombre),
            campoEnDialogo("Teléfono de contacto", contacto, estadoContacto),
            errorFormulario
        );
        formulario.getStyleClass().add("empleado-dialog-content");
        Button botonGuardar = new Button("Guardar proveedor");
        botonGuardar.getStyleClass().add("boton-mas");
        Button botonCancelarPr = new Button("Cancelar");
        botonCancelarPr.getStyleClass().add("boton-rol");
        HBox botonesPr = new HBox(10, botonGuardar, botonCancelarPr);
        botonesPr.setAlignment(Pos.CENTER_RIGHT);
        formulario.getChildren().add(botonesPr);

        nombre.textProperty().addListener((obs, anterior, actual) -> {
            actualizarEstadoNombreProveedor(nombre, estadoNombre);
            limpiarErrorFormulario(errorFormulario);
        });
        contacto.textProperty().addListener((obs, anterior, actual) -> {
            actualizarEstadoContactoProveedor(contacto, estadoContacto);
            limpiarErrorFormulario(errorFormulario);
        });

        botonCancelarPr.setOnAction(e -> Navegador.cerrarOverlay());
        botonGuardar.setOnAction(e -> {
            actualizarEstadoCodigoProveedor(codigo, estadoCodigo);
            actualizarEstadoNombreProveedor(nombre, estadoNombre);
            actualizarEstadoContactoProveedor(contacto, estadoContacto);
            limpiarErrorFormulario(errorFormulario);
            if (!validarCampoProveedor(codigo, estadoCodigo, errorFormulario)
                    || !validarCampoProveedor(nombre, estadoNombre, errorFormulario)
                    || !validarCampoProveedor(contacto, estadoContacto, errorFormulario)) {
                return;
            }

            int telefono;
            try {
                telefono = Integer.parseInt(contacto.getText().trim());
            } catch (NumberFormatException ex) {
                actualizarEstadoCampo(contacto, estadoContacto, false,
                    "El teléfono excede el máximo numérico que admite el sistema.",
                    "Teléfono válido");
                validarCampoProveedor(contacto, estadoContacto, errorFormulario);
                return;
            }

            Proveedor proveedor = new Proveedor(
                nombre.getText().trim(), codigo.getText().trim(), telefono);
            if (gestor.anadirProveedor(proveedor)) {
                Navegador.cerrarOverlay();
                mostrarProveedores();
                Navegador.avisar("Proveedor añadido", "El proveedor se registró correctamente.");
            } else {
                errorFormulario.setText(
                    "No se pudo guardar el proveedor. El código puede estar duplicado o hubo un error al guardar.");
                errorFormulario.setVisible(true);
                errorFormulario.setManaged(true);
            }
        });
        Navegador.mostrarOverlay(
            Navegador.tarjeta("Añadir proveedor", "Completa los datos del proveedor.", formulario));
    }

    private void actualizarEstadoCodigoProveedor(TextField codigo, Label estado) {
        String valor = codigo.getText() == null ? "" : codigo.getText().trim();
        if (valor.isEmpty()) {
            actualizarEstadoCampo(codigo, estado, false,
                "No se pudo generar el código del proveedor.", "Código generado");
        } else if (!ValidadorDatos.codigoProveedorValido(valor)) {
            actualizarEstadoCampo(codigo, estado, false,
                "El código generado no tiene un formato válido.", "Código generado");
        } else {
            actualizarEstadoCampo(codigo, estado, true, "", "Código válido");
        }
    }

    private void actualizarEstadoNombreProveedor(TextField campo, Label estado) {
        String valor = campo.getText() == null ? "" : campo.getText().trim();
        if (valor.isEmpty()) {
            actualizarEstadoCampo(campo, estado, false,
                "El nombre del proveedor es obligatorio.", "Campo obligatorio");
        } else if (!ValidadorDatos.textoValido(valor)) {
            actualizarEstadoCampo(campo, estado, false,
                "Usa letras y espacios; no incluyas símbolos no permitidos.", "Nombre válido");
        } else if (!ValidadorDatos.nombreProveedorValido(valor)) {
            actualizarEstadoCampo(campo, estado, false,
                "El nombre debe contener al menos tres letras.", "Nombre válido");
        } else {
            actualizarEstadoCampo(campo, estado, true, "", "Nombre válido");
        }
    }

    private void actualizarEstadoContactoProveedor(TextField campo, Label estado) {
        String valor = campo.getText() == null ? "" : campo.getText().trim();
        if (valor.isEmpty()) {
            actualizarEstadoCampo(campo, estado, false,
                "El teléfono de contacto es obligatorio.", "Campo obligatorio");
        } else if (!valor.matches("\\d+")) {
            actualizarEstadoCampo(campo, estado, false,
                "El teléfono solo debe contener números.", "Teléfono válido");
        } else if (valor.length() < 7) {
            actualizarEstadoCampo(campo, estado, false,
                "El teléfono debe tener al menos siete dígitos.", "Teléfono válido");
        } else if (valor.length() > 10) {
            actualizarEstadoCampo(campo, estado, false,
                "El teléfono no debe superar diez dígitos.", "Teléfono válido");
        } else {
            try {
                int numero = Integer.parseInt(valor);
                if (!ValidadorDatos.telefonoValido(numero)) {
                    actualizarEstadoCampo(campo, estado, false,
                        "El teléfono debe ser un número positivo válido.", "Teléfono válido");
                } else {
                    actualizarEstadoCampo(campo, estado, true, "", "Teléfono válido");
                }
            } catch (NumberFormatException ex) {
                actualizarEstadoCampo(campo, estado, false,
                    "El teléfono excede el máximo numérico que admite el sistema.",
                    "Teléfono válido");
            }
        }
    }

    private boolean validarCampoProveedor(Region campo, Label estado, Label errorFormulario) {
        if (estado.getStyleClass().contains("estado-campo-valido")) {
            return true;
        }
        errorFormulario.setText(estado.getText());
        errorFormulario.setVisible(true);
        errorFormulario.setManaged(true);
        campo.requestFocus();
        return false;
    }

    private void eliminarProveedorSeleccionado(TableView<String[]> tabla) {
        String[] seleccionado = tabla.getSelectionModel().getSelectedItem();
        if (seleccionado == null || seleccionado.length == 0) {
            return;
        }
        Navegador.confirmar("Eliminar proveedor",
            "¿Eliminar a " + seleccionado[1] + "? Se quitará este proveedor del directorio. Esta acción no se puede deshacer.",
            () -> {
                if (gestor.eliminarProveedor(seleccionado[0])) {
                    mostrarProveedores();
                } else {
                    Navegador.avisar("No se pudo eliminar", "El proveedor ya no existe en el directorio.");
                }
            });
    }

    /* ===================== CERRAR SESIÓN ===================== */

    @FXML
    private void cerrarSesion() {
        detenerRefrescoDashboard();
        Navegador.irAlLogin();
    }

    /* ===================== UTILIDADES ===================== */

    private void configurarTablaAdmin(TableView<String[]> tabla) {
        tabla.getStyleClass().add("tabla-admin");
        tabla.setFixedCellSize(42);
        tabla.setPlaceholder(new Label("No hay registros para mostrar."));
    }

    private Button crearSelectorInventario(String titulo, String detalle, String icono) {
        Label iconoSelector = new Label(icono);
        iconoSelector.getStyleClass().add("selector-inventario-icono");
        Label tituloSelector = new Label(titulo);
        tituloSelector.getStyleClass().add("selector-inventario-titulo");
        Label detalleSelector = new Label(detalle);
        detalleSelector.getStyleClass().add("selector-inventario-detalle");

        VBox contenidoSelector = new VBox(4, iconoSelector, tituloSelector, detalleSelector);
        contenidoSelector.setAlignment(Pos.CENTER_LEFT);

        Button selector = new Button();
        selector.setGraphic(contenidoSelector);
        selector.setMaxWidth(Double.MAX_VALUE);
        selector.setMinHeight(96);
        selector.getStyleClass().add("selector-inventario");
        return selector;
    }

    private void seleccionarApartadoInventario(
            Button seleccionado, VBox vistaSeleccionada,
            Button alternativo, VBox vistaAlternativa) {
        vistaSeleccionada.setVisible(true);
        vistaSeleccionada.setManaged(true);
        vistaAlternativa.setVisible(false);
        vistaAlternativa.setManaged(false);
        seleccionado.getStyleClass().add("selector-inventario-activo");
        alternativo.getStyleClass().remove("selector-inventario-activo");
    }

    private int filasProductosValidas(List<String[]> filas) {
        int cantidad = 0;
        for (int i = 1; i < filas.size(); i++) {
            if (filas.get(i).length >= 8
                    && !filas.get(i)[0].equalsIgnoreCase("idProducto")) {
                cantidad++;
            }
        }
        return cantidad;
    }

    /* ----------- INDICADORES DEL PANEL ----------- */

    private VBox crearTarjetaCaja() {
        Label icono = new Label("💵");
        icono.getStyleClass().addAll("dashboard-tarjeta-icono", "dashboard-tarjeta-icono-caja");
        Label titulo = new Label("Dinero en caja");
        titulo.getStyleClass().add("dashboard-tarjeta-titulo");
        lblEstadoCajaBadge = new Label("SIN DATOS");
        lblEstadoCajaBadge.getStyleClass().addAll("dashboard-badge", "dashboard-badge-cerrada");
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);
        HBox cabecera = new HBox(10, icono, titulo, espacio, lblEstadoCajaBadge);
        cabecera.setAlignment(Pos.CENTER_LEFT);

        lblCajaDisponible = new Label("No disponible");
        lblCajaDisponible.getStyleClass().add("dashboard-tarjeta-valor");
        lblCajaDetalle = new Label("El importe se mostrará cuando exista un saldo inicial registrado.");
        lblCajaDetalle.getStyleClass().add("dashboard-tarjeta-detalle");
        lblCajaDetalle.setWrapText(true);
        lblCajaSaldoInicial = new Label("Cuenta el efectivo físico al abrir la caja.");
        lblCajaSaldoInicial.getStyleClass().add("dashboard-tarjeta-pie");
        lblCajaSaldoInicial.setWrapText(true);

        VBox tarjeta = new VBox(8, cabecera, lblCajaDisponible, lblCajaDetalle, lblCajaSaldoInicial);
        tarjeta.getStyleClass().addAll("dashboard-tarjeta", "dashboard-tarjeta-caja");
        tarjeta.setMaxWidth(Double.MAX_VALUE);
        tarjeta.setMinWidth(240);
        HBox.setHgrow(tarjeta, Priority.ALWAYS);
        return tarjeta;
    }

    private HBox crearBarraEstado() {
        indicadorActividad = new Circle(4);
        indicadorActividad.getStyleClass().add("dashboard-actividad-punto");

        Label etiqueta = new Label("PANEL EN VIVO");
        etiqueta.getStyleClass().add("dashboard-barra-etiqueta");
        lblBarraDisponible = new Label("Caja · saldo no disponible");
        lblBarraDisponible.getStyleClass().add("dashboard-barra-valor");
        lblUltimaActualizacion = new Label("Actualizado ahora");
        lblUltimaActualizacion.getStyleClass().add("dashboard-barra-fecha");

        HBox izquierda = new HBox(8, indicadorActividad, etiqueta, lblBarraDisponible);
        izquierda.setAlignment(Pos.CENTER_LEFT);
        Region espacio = new Region();
        HBox.setHgrow(espacio, Priority.ALWAYS);

        HBox barra = new HBox(12, izquierda, espacio, lblUltimaActualizacion);
        barra.setAlignment(Pos.CENTER_LEFT);
        barra.getStyleClass().add("dashboard-barra-estado");
        barra.setMaxWidth(Double.MAX_VALUE);
        return barra;
    }

    private void aplicarResumenVentas(ResumenFinanciero.VentasDelDia resumen) {
        if (resumen == null) {
            return;
        }
        if (tablaVentasDashboard != null) {
            tablaVentasDashboard.getItems().setAll(resumen.filas());
        }
        ultimoDiaCalculado = resumen.fecha();
    }

    private void aplicarResumenCaja(ResumenFinanciero.CajaDisponible resumen) {
        if (resumen == null) {
            return;
        }
        if (lblCajaDisponible != null) {
            lblCajaDisponible.setText(resumen.disponible() == null
                    ? "Sin registrar" : formatearMoneda(resumen.disponible()));
        }
        if (lblEstadoCajaBadge != null) {
            lblEstadoCajaBadge.setText(resumen.abierta() ? "ABIERTA" : "CERRADA");
            lblEstadoCajaBadge.getStyleClass().removeAll(
                    "dashboard-badge-abierta", "dashboard-badge-cerrada");
            lblEstadoCajaBadge.getStyleClass().add(
                    resumen.abierta() ? "dashboard-badge-abierta" : "dashboard-badge-cerrada");
        }
        if (lblCajaDetalle != null) {
            lblCajaDetalle.setText(resumen.disponible() == null
                    ? "No se puede confirmar el efectivo sin un saldo inicial registrado."
                    : "Inicial " + formatearMoneda(resumen.saldoInicial())
                            + " + ventas " + formatearMoneda(resumen.ventasEfectivo())
                            + " + ingresos " + formatearMoneda(resumen.otrosIngresos())
                            + " − egresos " + formatearMoneda(resumen.egresos()));
        }
        if (lblCajaSaldoInicial != null) {
            lblCajaSaldoInicial.setText(resumen.saldoInicialRegistrado()
                    ? "Saldo inicial registrado al abrir la caja."
                    : "Sin estimaciones: realiza un conteo físico al abrir la caja.");
        }
        actualizarBarraEstado(resumen);
    }

    private void actualizarBarraEstado(ResumenFinanciero.CajaDisponible resumen) {
        if (lblBarraDisponible != null && resumen != null) {
            lblBarraDisponible.setText("Caja "
                    + (resumen.abierta() ? "abierta" : "cerrada")
                    + (resumen.disponible() == null
                            ? " · saldo no registrado"
                            : " · " + formatearMoneda(resumen.disponible()) + " disponibles"));
        }
        if (lblUltimaActualizacion != null) {
            lblUltimaActualizacion.setText("Actualizado "
                    + LocalDateTime.now().format(HORA_ACTUALIZACION));
        }
    }

    private void animarActividad() {
        if (indicadorActividad == null) {
            return;
        }
        FadeTransition fade = new FadeTransition(Duration.millis(320), indicadorActividad);
        fade.setFromValue(1.0);
        fade.setToValue(0.25);
        fade.setCycleCount(2);
        fade.setAutoReverse(true);
        fade.play();
    }

    private void iniciarRefrescoDashboard() {
        detenerRefrescoDashboard();
        dashboardVisible = true;
        marcasArchivos = leerMarcasArchivos();
        refrescoDashboard = new Timeline(
                new KeyFrame(Duration.seconds(2), evento -> comprobarCambiosDashboard()));
        refrescoDashboard.setCycleCount(Timeline.INDEFINITE);
        refrescoDashboard.play();
        if (lblUltimaActualizacion != null) {
            lblUltimaActualizacion.setText("Actualizado "
                    + LocalDateTime.now().format(HORA_ACTUALIZACION));
        }
    }

    private void detenerRefrescoDashboard() {
        dashboardVisible = false;
        if (refrescoDashboard != null) {
            refrescoDashboard.stop();
            refrescoDashboard = null;
        }
    }

    private void comprobarCambiosDashboard() {
        if (!dashboardVisible) {
            detenerRefrescoDashboard();
            return;
        }
        Map<Path, FileTime> actuales = leerMarcasArchivos();
        boolean cambioArchivos = !actuales.equals(marcasArchivos);
        boolean cambioDia = !LocalDate.now().equals(ultimoDiaCalculado);
        if (cambioArchivos || cambioDia) {
            marcasArchivos = actuales;
            actualizarIndicadoresDashboard();
        }
    }

    private void actualizarIndicadoresDashboard() {
        if (resumenFinanciero == null) {
            return;
        }
        try {
            aplicarResumenVentas(resumenFinanciero.ventasDelDia(LocalDate.now()));
            aplicarResumenCaja(resumenFinanciero.cajaDisponible());
            animarActividad();
        } catch (RuntimeException e) {
            // Conserva la última lectura visible si un CSV está siendo escrito.
        }
    }

    private void refrescarDashboardAhora() {
        if (resumenFinanciero == null) {
            return;
        }
        if (lblCajaDisponible != null) {
            actualizarIndicadoresDashboard();
        }
        marcasArchivos = leerMarcasArchivos();
    }

    private Map<Path, FileTime> leerMarcasArchivos() {
        Map<Path, FileTime> marcas = new HashMap<>();
        if (motorCSV == null) {
            return marcas;
        }
        for (String archivo : List.of(
                ArchivosCSV.VENTAS, ArchivosCSV.CAJA, ArchivosCSV.MOVIMIENTOS_CAJA)) {
            Path ruta = motorCSV.rutaDatos(archivo);
            try {
                if (Files.exists(ruta)) {
                    marcas.put(ruta, Files.getLastModifiedTime(ruta));
                }
            } catch (IOException ignored) {
                // Se reintenta en el siguiente ciclo de actualización.
            }
        }
        return marcas;
    }

    private BigDecimal obtenerDisponibleSeguro() {
        if (resumenFinanciero == null) {
            return null;
        }
        try {
            ResumenFinanciero.CajaDisponible caja = resumenFinanciero.cajaDisponible();
            return caja.saldoInicialRegistrado() ? caja.disponible() : null;
        } catch (RuntimeException e) {
            return null;
        }
    }

    private BigDecimal parsearMonto(String texto) {
        if (texto == null || texto.isBlank()) {
            return null;
        }
        String limpio = texto.trim().replace("$", "").replace(" ", "");
        if (limpio.isEmpty()) {
            return null;
        }
        if (limpio.contains(",") && !limpio.contains(".")) {
            limpio = limpio.replace(',', '.');
        }
        try {
            return CajaVendedor.normalizarMonto(new BigDecimal(limpio));
        } catch (NumberFormatException | ArithmeticException e) {
            return null;
        }
    }

    private String formatearMoneda(BigDecimal monto) {
        BigDecimal valor = monto == null ? BigDecimal.ZERO : monto;
        return String.format(Locale.ROOT, "$%.2f", valor);
    }

    private void seleccionarPestana(Button seleccionada) {
        if (seleccionada != navVentas && seleccionada != navCaja) {
            detenerRefrescoDashboard();
        }
        for (Button pestana : List.of(
                navCaja, navInventario, navVentas, navEntradas,
                navEmpleados, navProductos, navProveedores)) {
            pestana.getStyleClass().remove("nav-button-activo");
        }
        if (!seleccionada.getStyleClass().contains("nav-button-activo")) {
            seleccionada.getStyleClass().add("nav-button-activo");
        }
    }


}
