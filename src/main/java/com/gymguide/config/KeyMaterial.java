package com.gymguide.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Properties;

/**
 * Resolves the JWT signing secret and the field-encryption key.
 * Production: supplied through environment variables (APP_JWT_SECRET / APP_ENCRYPTION_KEY).
 * Local dev: generated once into data/secrets.properties, which is git-ignored.
 */
@Component
public class KeyMaterial {

    private static final Logger log = LoggerFactory.getLogger(KeyMaterial.class);
    private static final int KEY_BYTES = 32;

    private final byte[] jwtKey;
    private final byte[] encryptionKey;

    public KeyMaterial(AppProperties props) {
        AppProperties.Security sec = props.security();
        boolean explicit = notBlank(sec.jwtSecret()) && notBlank(sec.encryptionKey());
        if (!explicit && sec.requireExplicitKeys()) {
            throw new IllegalStateException(
                    "APP_JWT_SECRET and APP_ENCRYPTION_KEY must be set (base64, 32+ bytes) when APP_REQUIRE_KEYS=true");
        }
        Properties local = explicit ? new Properties() : loadOrCreateLocal(Path.of(props.dataDir(), "secrets.properties"));
        this.jwtKey = decode(notBlank(sec.jwtSecret()) ? sec.jwtSecret() : local.getProperty("jwt"), "JWT secret");
        this.encryptionKey = decode(notBlank(sec.encryptionKey()) ? sec.encryptionKey() : local.getProperty("enc"), "encryption key");
    }

    public byte[] jwtKey() {
        return jwtKey.clone();
    }

    public byte[] encryptionKey() {
        return encryptionKey.clone();
    }

    private static byte[] decode(String b64, String what) {
        byte[] raw = Base64.getDecoder().decode(b64.trim());
        if (raw.length < KEY_BYTES) {
            throw new IllegalStateException(what + " must decode to at least " + KEY_BYTES + " bytes");
        }
        return raw.length == KEY_BYTES ? raw : java.util.Arrays.copyOf(raw, KEY_BYTES);
    }

    private static Properties loadOrCreateLocal(Path file) {
        Properties p = new Properties();
        try {
            if (Files.exists(file)) {
                try (Reader r = Files.newBufferedReader(file)) {
                    p.load(r);
                }
            }
            if (p.getProperty("jwt") == null || p.getProperty("enc") == null) {
                SecureRandom rnd = new SecureRandom();
                p.setProperty("jwt", randomKey(rnd));
                p.setProperty("enc", randomKey(rnd));
                Files.createDirectories(file.getParent());
                try (Writer w = Files.newBufferedWriter(file)) {
                    p.store(w, "Local development keys - do not commit");
                }
                log.warn("Generated local development keys at {}. Set APP_JWT_SECRET and APP_ENCRYPTION_KEY in production.", file);
            }
            return p;
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read/write " + file, e);
        }
    }

    private static String randomKey(SecureRandom rnd) {
        byte[] b = new byte[KEY_BYTES];
        rnd.nextBytes(b);
        return Base64.getEncoder().encodeToString(b);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
