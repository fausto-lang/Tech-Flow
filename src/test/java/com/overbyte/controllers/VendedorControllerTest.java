package com.overbyte.controllers;

import java.util.ArrayList;
import java.util.List;

import models.Producto;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DisplayName("Paginación del catálogo de ventas")
class VendedorControllerTest {

    @Test
    @DisplayName("Muestra como máximo cincuenta productos en cada página")
    void paginaCatalogoLimitaProductosACincuenta() {
        List<Producto> productos = new ArrayList<>();
        for (int indice = 0; indice < 51; indice++) {
            productos.add(new Producto("P" + indice, "Producto " + indice,
                    10.0, 15.0, "desc", 2, "Marca", "Cat"));
        }

        assertEquals(50, VendedorController.obtenerPaginaProductos(productos, 0).size());
        assertEquals(1, VendedorController.obtenerPaginaProductos(productos, 1).size());
    }
}
