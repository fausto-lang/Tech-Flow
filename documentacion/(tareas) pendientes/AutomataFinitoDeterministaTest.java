package services;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("AutomataFinitoDeterminista")
public class AutomataFinitoDeterministaTest {

    private static final AutomataFinitoDeterminista DFA_AB = crearDfaAb();
    private static final AutomataFinitoDeterminista DFA_DIGITOS = crearDfaDigitos();
    private static final String CADENA_ACEPTADA = "ab";
    private static final String CADENA_RECHAZADA = "aa";
    private static final String CADENA_CON_SIMBOLO_INVALIDO = "a1";
    private static final String CADENA_VACIA = "";
    private static final String DIGITOS_ACEPTADOS = "3000000";
    private static final String DIGITOS_RECHAZADOS = "30A0000";

    private static AutomataFinitoDeterminista crearDfaAb() {
        AutomataFinitoDeterminista dfa = new AutomataFinitoDeterminista(0, Set.of(2));
        dfa.agregarTransicion(0, 'a', 1);
        dfa.agregarTransicion(1, 'b', 2);
        return dfa;
    }

    private static AutomataFinitoDeterminista crearDfaDigitos() {
        AutomataFinitoDeterminista dfa = new AutomataFinitoDeterminista(0, Set.of(1));
        dfa.agregarTransicion(0, '0', 1);
        dfa.agregarTransicion(0, '1', 1);
        dfa.agregarTransicion(0, '2', 1);
        dfa.agregarTransicion(0, '3', 1);
        dfa.agregarTransicion(0, '4', 1);
        dfa.agregarTransicion(0, '5', 1);
        dfa.agregarTransicion(0, '6', 1);
        dfa.agregarTransicion(0, '7', 1);
        dfa.agregarTransicion(0, '8', 1);
        dfa.agregarTransicion(0, '9', 1);
        dfa.agregarTransicion(1, '0', 1);
        dfa.agregarTransicion(1, '1', 1);
        dfa.agregarTransicion(1, '2', 1);
        dfa.agregarTransicion(1, '3', 1);
        dfa.agregarTransicion(1, '4', 1);
        dfa.agregarTransicion(1, '5', 1);
        dfa.agregarTransicion(1, '6', 1);
        dfa.agregarTransicion(1, '7', 1);
        dfa.agregarTransicion(1, '8', 1);
        dfa.agregarTransicion(1, '9', 1);
        return dfa;
    }

    @Test
    @DisplayName("Cadena aceptada devuelve true")
    public void devuelveTrue() {
        assertTrue(DFA_AB.acepta(CADENA_ACEPTADA));
    }

    @Test
    @DisplayName("Cadena rechazada devuelve false")
    public void devuelveError() {
        assertFalse(DFA_AB.acepta(CADENA_RECHAZADA));
    }

    @Test
    @DisplayName("Cadena con simbolo invalido devuelve false")
    public void devuelveErrorConSimboloInvalido() {
        assertFalse(DFA_AB.acepta(CADENA_CON_SIMBOLO_INVALIDO));
    }

    @Test
    @DisplayName("Cadena vacia devuelve false")
    public void devuelveErrorConVacia() {
        assertFalse(DFA_AB.acepta(CADENA_VACIA));
    }

    @Test
    @DisplayName("Entrada null devuelve false")
    public void devuelveErrorConNull() {
        assertFalse(DFA_AB.acepta(null));
    }

    @Test
    @DisplayName("Cadena de solo digitos devuelve true")
    public void devuelveTrueConDigitos() {
        assertTrue(DFA_DIGITOS.acepta(DIGITOS_ACEPTADOS));
    }

    @Test
    @DisplayName("Cadena con letra entre digitos devuelve false")
    public void devuelveErrorConLetraEntreDigitos() {
        assertFalse(DFA_DIGITOS.acepta(DIGITOS_RECHAZADOS));
    }

    @Test
    @DisplayName("Cadena incompleta no alcanza estado de aceptacion")
    public void devuelveErrorConCadenaIncompleta() {
        assertFalse(DFA_AB.acepta("a"));
    }
}
