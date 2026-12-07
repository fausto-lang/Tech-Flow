package services;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

@DisplayName("PasswordHasher")
class PasswordHasherTest {

    @Test
    @DisplayName("Genera hashes salados y verifica solo la contraseña correcta")
    void generaHashesSaladosYVerifica() {
        String primero = PasswordHasher.hash("claveSegura");
        String segundo = PasswordHasher.hash("claveSegura");

        assertTrue(PasswordHasher.isHashed(primero));
        assertNotEquals(primero, segundo);
        assertTrue(PasswordHasher.matches("claveSegura", primero));
        assertFalse(PasswordHasher.matches("otraClave", primero));
    }

    @Test
    @DisplayName("Un hash malformado no valida ninguna contraseña")
    void hashMalformadoNoValida() {
        assertFalse(PasswordHasher.matches("claveSegura", "pbkdf2-sha256$incorrecto"));
    }
}
