package com.smartshipment.security;

import java.io.Console;
import java.nio.CharBuffer;
import java.util.Arrays;
import java.util.regex.Pattern;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;

public final class AdminPasswords {
    private static final int MEMORY_KIB = 19 * 1024;
    private static final int ITERATIONS = 2;
    private static final int PARALLELISM = 1;

    private static final Pattern HASH_FORMAT = Pattern.compile(
            "\\$argon2id\\$v=19\\$m=" + MEMORY_KIB + ",t=" + ITERATIONS + ",p=" + PARALLELISM
                    + "\\$[A-Za-z0-9+/]{21}[AQgw]\\$[A-Za-z0-9+/]{42}[AEIMQUYcgkosw048]");

    private AdminPasswords() {
    }

    static Argon2PasswordEncoder encoder() {
        return new Argon2PasswordEncoder(16, 32, PARALLELISM, MEMORY_KIB, ITERATIONS);
    }

    static boolean isValidHash(String hash) {
        return hash != null && HASH_FORMAT.matcher(hash).matches();
    }

    public static boolean printHash() {
        Console console = System.console();
        if (console == null) {
            System.err.println("Run the password generator in an interactive terminal.");
            return false;
        }
        char[] password = console.readPassword("New admin password: ");
        char[] confirmation = null;
        try {
            if (password == null || Character.codePointCount(password, 0, password.length) < 8
                    || CharBuffer.wrap(password).chars().allMatch(Character::isWhitespace)) {
                System.err.println("Enter a non-blank password with at least 8 characters.");
                return false;
            }
            confirmation = console.readPassword("Confirm admin password: ");
            if (!Arrays.equals(password, confirmation)) {
                System.err.println("Passwords do not match.");
                return false;
            }
            console.printf("%s%n", encoder().encode(CharBuffer.wrap(password)));
            return true;
        } finally {
            if (password != null) Arrays.fill(password, '\0');
            if (confirmation != null) Arrays.fill(confirmation, '\0');
        }
    }
}
