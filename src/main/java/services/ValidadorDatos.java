package services;

public final class ValidadorDatos {
    private ValidadorDatos() {}

    public static boolean textoValido(String texto) {
        if (texto == null) return false;
        String valor = texto.trim();
        return !valor.isEmpty()
                && valor.matches("[\\p{L}\\p{N}][\\p{L}\\p{N} '\\-.]*")
                && valor.matches(".*\\p{L}.*");
    }

    public static boolean nombreEmpleadoValido(String nombre) {
        return nombreConMinimoTresLetras(nombre);
    }

    public static boolean nombreProveedorValido(String nombre) {
        return nombreConMinimoTresLetras(nombre);
    }

    private static boolean nombreConMinimoTresLetras(String nombre) {
        return textoValido(nombre)
                && nombre.codePoints().filter(Character::isLetter).count() >= 3;
    }

    public static boolean nombreCompletoClienteValido(String nombre) {
        if (!textoValido(nombre)) {
            return false;
        }
        String[] palabras = nombre.trim().split("\\s+");
        if (palabras.length < 2) {
            return false;
        }
        for (String palabra : palabras) {
            if (!palabra.matches("[\\p{L}\\p{M}]+(?:['.-][\\p{L}\\p{M}]+)*\\.?")) {
                return false;
            }
        }
        return true;
    }

    public static boolean identificadorValido(String identificador) {
        if (identificador == null) return false;
        String valor = identificador.trim();
        return valor.matches("[A-Za-z0-9-]{7,9}");
    }

    public static boolean codigoProveedorValido(String codigo) {
        if (codigo == null) return false;
        String valor = codigo.trim();
        return identificadorValido(valor) || valor.matches("PROV-[A-Za-z0-9]{1,8}");
    }

    public static boolean ciEmpleadoValida(String ci) {
        return ci != null && ci.trim().matches("\\d{8,9}");
    }

    public static boolean ciValida(String ci) {
        if (ci == null) return false;
        String valor = ci.trim();
        return valor.matches("[A-Za-z0-9-]{7,9}");
    }

    public static boolean telefonoValido(String telefono) {
        if (telefono == null) return false;
        String valor = telefono.trim();
        if (valor.startsWith("+")) valor = valor.substring(1).trim();
        if (!valor.matches("[0-9\\s()./-]+")) return false;
        String digitos = valor.replaceAll("[^0-9]", "");
        return digitos.length() >= 7 && digitos.length() <= 15;
    }

    public static boolean telefonoValido(int telefono) {
        return telefono >= 1_000_000 && telefono <= 9_999_999_999L;
    }

    public static boolean contrasenaValida(String contrasena) {
        return contrasena != null && contrasena.length() >= 6;
    }
}
