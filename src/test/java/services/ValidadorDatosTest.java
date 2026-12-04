package services;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("ValidadorDatos")
public class ValidadorDatosTest {

    private static final String CI_MINIMA = "3000000";
    private static final String CI_MAXIMA = "25000000";
    private static final String CI_MEDIA = "7654321";
    private static final String CI_MENOR_AL_MINIMO = "2999999";
    private static final String CI_MAYOR_AL_MAXIMO = "25000001";
    private static final String CI_CON_LETRAS = "3000ABC";
    private static final String CI_CON_GUION = "3000-001";
    private static final String CI_CON_ESPACIOS = "300 0000";
    private static final String CI_VACIA = "";
    private static final String CI_CON_DECIMAL = "3000000.0";
    private static final String CI_NEGATIVA = "-3000000";

    @Test
    @DisplayName("CI valida con el minimo permitido devuelve true")
    public void devuelveTrue() {
        assertTrue(ValidadorDatos.ciValida(CI_MINIMA));
    }

    @Test
    @DisplayName("CI valida con el maximo permitido devuelve true")
    public void devuelveTrueConMaximo() {
        assertTrue(ValidadorDatos.ciValida(CI_MAXIMA));
    }

    @Test
    @DisplayName("CI valida con valor medio devuelve true")
    public void devuelveTrueConValorMedio() {
        assertTrue(ValidadorDatos.ciValida(CI_MEDIA));
    }

    @Test
    @DisplayName("CI menor al minimo devuelve false")
    public void devuelveError() {
        assertFalse(ValidadorDatos.ciValida(CI_MENOR_AL_MINIMO));
    }

    @Test
    @DisplayName("CI mayor al maximo devuelve false")
    public void devuelveErrorConMayorAlMaximo() {
        assertFalse(ValidadorDatos.ciValida(CI_MAYOR_AL_MAXIMO));
    }

    @Test
    @DisplayName("CI con letras devuelve false")
    public void devuelveErrorConLetras() {
        assertFalse(ValidadorDatos.ciValida(CI_CON_LETRAS));
    }

    @Test
    @DisplayName("CI con guion devuelve false")
    public void devuelveErrorConGuion() {
        assertFalse(ValidadorDatos.ciValida(CI_CON_GUION));
    }

    @Test
    @DisplayName("CI con espacios devuelve false")
    public void devuelveErrorConEspacios() {
        assertFalse(ValidadorDatos.ciValida(CI_CON_ESPACIOS));
    }

    @Test
    @DisplayName("CI vacia devuelve false")
    public void devuelveErrorConVacia() {
        assertFalse(ValidadorDatos.ciValida(CI_VACIA));
    }

    @Test
    @DisplayName("CI null devuelve false")
    public void devuelveErrorConNull() {
        assertFalse(ValidadorDatos.ciValida(null));
    }

    @Test
    @DisplayName("CI con decimal devuelve false")
    public void devuelveErrorConDecimal() {
        assertFalse(ValidadorDatos.ciValida(CI_CON_DECIMAL));
    }

    @Test
    @DisplayName("CI negativa devuelve false")
    public void devuelveErrorConNegativa() {
        assertFalse(ValidadorDatos.ciValida(CI_NEGATIVA));
    }

    @Test
    @DisplayName("CI con formato ADM-001 devuelve false")
    public void devuelveErrorConCodigoAdm() {
        assertFalse(ValidadorDatos.ciValida("ADM-001"));
    }
}
