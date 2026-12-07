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

    @Test
    @DisplayName("CI de empleado requiere ocho o nueve dígitos")
    public void ciEmpleadoRequiereOchoONueveDigitos() {
        assertTrue(ValidadorDatos.ciEmpleadoValida("12345678"));
        assertTrue(ValidadorDatos.ciEmpleadoValida("123456789"));
        assertFalse(ValidadorDatos.ciEmpleadoValida("1234567"));
        assertFalse(ValidadorDatos.ciEmpleadoValida("1234567890"));
        assertFalse(ValidadorDatos.ciEmpleadoValida("ABC12345"));
    }

    @Test
    @DisplayName("El nombre de empleado requiere al menos tres letras")
    public void nombreEmpleadoRequiereTresLetras() {
        assertFalse(ValidadorDatos.nombreEmpleadoValido("A"));
        assertFalse(ValidadorDatos.nombreEmpleadoValido("Al"));
        assertTrue(ValidadorDatos.nombreEmpleadoValido("Ana"));
        assertTrue(ValidadorDatos.nombreEmpleadoValido("José Núñez"));
        assertFalse(ValidadorDatos.nombreEmpleadoValido("A 2"));
    }

    @Test
    @DisplayName("El nombre del proveedor requiere al menos tres letras")
    public void nombreProveedorRequiereTresLetras() {
        assertFalse(ValidadorDatos.nombreProveedorValido("AB"));
        assertTrue(ValidadorDatos.nombreProveedorValido("ACME"));
        assertFalse(ValidadorDatos.nombreProveedorValido("@@@"));
    }

    @Test
    @DisplayName("El código generado de proveedor es válido aunque supere nueve caracteres")
    public void codigoProveedorGeneradoEsValido() {
        assertTrue(ValidadorDatos.codigoProveedorValido("PROV-A1B2C3D4"));
        assertTrue(ValidadorDatos.codigoProveedorValido("PROV-X"));
        assertFalse(ValidadorDatos.codigoProveedorValido("PROV-ESPACIO INVALIDO"));
    }

    @Test
    @DisplayName("El nombre del cliente requiere al menos nombre y apellido")
    public void nombreCompletoClienteRequiereDosPalabrasValidas() {
        assertTrue(ValidadorDatos.nombreCompletoClienteValido("Ana María Núñez"));
        assertTrue(ValidadorDatos.nombreCompletoClienteValido("Jean-Luc O'Connor"));
        assertFalse(ValidadorDatos.nombreCompletoClienteValido("Ana"));
        assertFalse(ValidadorDatos.nombreCompletoClienteValido("Ana 123"));
        assertFalse(ValidadorDatos.nombreCompletoClienteValido("   "));
    }

    @Test
    @DisplayName("Telefono valido de 7 digitos devuelve true")
    public void devuelveTrueTelefonoValido() {
        assertTrue(ValidadorDatos.telefonoValido("7123456"));
    }

    @Test
    @DisplayName("Telefono valido con prefijo + devuelve true")
    public void devuelveTrueTelefonoConPrefijo() {
        assertTrue(ValidadorDatos.telefonoValido("+59171234567"));
    }

    @Test
    @DisplayName("Telefono con letras devuelve false")
    public void devuelveErrorTelefonoConLetras() {
        assertFalse(ValidadorDatos.telefonoValido("71ABC56"));
        assertFalse(ValidadorDatos.telefonoValido("abc70123456"));
    }

    @Test
    @DisplayName("Telefono corto devuelve false")
    public void devuelveErrorTelefonoCorto() {
        assertFalse(ValidadorDatos.telefonoValido("123"));
    }

    @Test
    @DisplayName("Telefono vacio devuelve false")
    public void devuelveErrorTelefonoVacio() {
        assertFalse(ValidadorDatos.telefonoValido(""));
    }

    @Test
    @DisplayName("Telefono null devuelve false")
    public void devuelveErrorTelefonoNull() {
        assertFalse(ValidadorDatos.telefonoValido(null));
    }

    @Test
    @DisplayName("Identificador valido devuelve true")
    public void devuelveTrueIdentificadorValido() {
        assertTrue(ValidadorDatos.identificadorValido("PROD-001"));
    }

    @Test
    @DisplayName("Identificador con simbolos invalidos devuelve false")
    public void devuelveErrorIdentificadorConSimbolos() {
        assertFalse(ValidadorDatos.identificadorValido("@@@"));
    }

    @Test
    @DisplayName("Identificador vacio devuelve false")
    public void devuelveErrorIdentificadorVacio() {
        assertFalse(ValidadorDatos.identificadorValido(""));
    }

    @Test
    @DisplayName("Texto valido con nombre devuelve true")
    public void devuelveTrueTextoValido() {
        assertTrue(ValidadorDatos.textoValido("Beatriz"));
    }

    @Test
    @DisplayName("Texto con solo numeros devuelve false")
    public void devuelveErrorTextoSoloNumeros() {
        assertFalse(ValidadorDatos.textoValido("12345"));
    }

    @Test
    @DisplayName("Texto con simbolos devuelve false")
    public void devuelveErrorTextoConSimbolos() {
        assertFalse(ValidadorDatos.textoValido("@@@"));
    }

    @Test
    @DisplayName("Texto vacio devuelve false")
    public void devuelveErrorTextoVacio() {
        assertFalse(ValidadorDatos.textoValido(""));
    }

    @Test
    @DisplayName("Texto null devuelve false")
    public void devuelveErrorTextoNull() {
        assertFalse(ValidadorDatos.textoValido(null));
    }

    @Test
    @DisplayName("Contrasena valida de 6 caracteres devuelve true")
    public void devuelveTrueContrasenaValida() {
        assertTrue(ValidadorDatos.contrasenaValida("pw1234"));
    }

    @Test
    @DisplayName("Contrasena corta devuelve false")
    public void devuelveErrorContrasenaCorta() {
        assertFalse(ValidadorDatos.contrasenaValida("123"));
    }

    @Test
    @DisplayName("Contrasena null devuelve false")
    public void devuelveErrorContrasenaNull() {
        assertFalse(ValidadorDatos.contrasenaValida(null));
    }
}
