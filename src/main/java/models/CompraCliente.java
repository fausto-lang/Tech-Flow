package models;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Compra o proforma activa asociada a un cliente, agrupada por orden.
 * Incluye la fecha de la operación y si todavía está dentro del plazo de devolución.
 */
public class CompraCliente {

    private final String referencia;
    private final LocalDateTime fecha;
    private final BigDecimal total;
    private final String estado;
    private final int lineas;
    private final String resumenProductos;
    private final long diasTranscurridos;
    private final boolean dentroPlazo;
    private final boolean anulable;

    public CompraCliente(String referencia, LocalDateTime fecha, BigDecimal total,
                         String estado, int lineas, String resumenProductos,
                         long diasTranscurridos, boolean dentroPlazo, boolean anulable) {
        this.referencia = referencia;
        this.fecha = fecha;
        this.total = total;
        this.estado = estado;
        this.lineas = lineas;
        this.resumenProductos = resumenProductos;
        this.diasTranscurridos = diasTranscurridos;
        this.dentroPlazo = dentroPlazo;
        this.anulable = anulable;
    }

    public String getReferencia() { return referencia; }

    public LocalDateTime getFecha() { return fecha; }

    public BigDecimal getTotal() { return total; }

    public String getEstado() { return estado; }

    public int getLineas() { return lineas; }

    public String getResumenProductos() { return resumenProductos; }

    public long getDiasTranscurridos() { return diasTranscurridos; }

    public boolean isDentroPlazo() { return dentroPlazo; }

    public boolean isAnulable() { return anulable; }

    public boolean isConfirmada() { return "CONFIRMADA".equalsIgnoreCase(estado); }
}
