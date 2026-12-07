package services;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** Hashes employee passwords with PBKDF2-HMAC-SHA256 and per-password random salts. */
public final class PasswordHasher {

    private static final String FORMAT = "pbkdf2-sha256";
    private static final int ITERATIONS = 600_000;
    private static final int MIN_ITERATIONS = 100_000;
    private static final int MAX_ITERATIONS = 1_000_000;
    private static final int SALT_BYTES = 16;
    private static final int HASH_BYTES = 32;
    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordHasher() {
    }

    public static String hash(String password) {
        if (password == null) {
            throw new IllegalArgumentException("La contraseña no puede ser nula.");
        }
        byte[] salt = new byte[SALT_BYTES];
        RANDOM.nextBytes(salt);
        byte[] derived = derive(password.toCharArray(), salt, ITERATIONS);
        return FORMAT + "$" + ITERATIONS + "$"
                + Base64.getEncoder().withoutPadding().encodeToString(salt) + "$"
                + Base64.getEncoder().withoutPadding().encodeToString(derived);
    }

    public static boolean matches(String candidate, String stored) {
        if (candidate == null || stored == null) {
            return false;
        }
        HashData hashData = parse(stored);
        if (hashData == null) {
            return MessageDigest.isEqual(
                    candidate.getBytes(StandardCharsets.UTF_8),
                    stored.getBytes(StandardCharsets.UTF_8));
        }
        byte[] actual = derive(candidate.toCharArray(), hashData.salt(), hashData.iterations());
        return MessageDigest.isEqual(hashData.expected(), actual);
    }

    public static boolean isHashed(String stored) {
        return parse(stored) != null;
    }

    public static String hashIfNeeded(String stored) {
        return isHashed(stored) ? stored : hash(stored);
    }

    private static byte[] derive(char[] password, byte[] salt, int iterations) {
        PBEKeySpec spec = new PBEKeySpec(password, salt, iterations, HASH_BYTES * 8);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                    .generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("No se pudo calcular el hash de contraseña.", ex);
        } finally {
            spec.clearPassword();
            Arrays.fill(password, '\0');
        }
    }

    private static HashData parse(String stored) {
        if (stored == null) {
            return null;
        }
        String[] parts = stored.split("\\$", -1);
        if (parts.length != 4 || !FORMAT.equals(parts[0])) {
            return null;
        }
        try {
            int iterations = Integer.parseInt(parts[1]);
            byte[] salt = Base64.getDecoder().decode(parts[2]);
            byte[] expected = Base64.getDecoder().decode(parts[3]);
            if (iterations < MIN_ITERATIONS || iterations > MAX_ITERATIONS
                    || salt.length != SALT_BYTES || expected.length != HASH_BYTES) {
                return null;
            }
            return new HashData(iterations, salt, expected);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private record HashData(int iterations, byte[] salt, byte[] expected) {
    }
}
