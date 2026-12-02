package cl.vesper.commerce;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class GuestReceipts {
    private final SecretKeySpec key;

    GuestReceipts(@Value("${app.receipt.secret:}") String receiptSecret,
            @Value("${app.jwt.secret}") String jwtSecret) {
        String secret = receiptSecret.isBlank() ? jwtSecret : receiptSecret;
        if (secret.length() < 32) {
            throw new IllegalArgumentException("Se requiere un secreto de al menos 32 caracteres para comprobantes visitantes.");
        }
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    String token(UUID orderId, UUID idempotencyKey) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            byte[] input = ("vesper:guest-receipt:v1:" + orderId + ":" + idempotencyKey)
                    .getBytes(StandardCharsets.UTF_8);
            return Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(input));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Error al generar el comprobante visitante.", e);
        }
    }

    boolean matches(String token, String storedHash) {
        return token != null && token.length() == 43 && storedHash != null
                && MessageDigest.isEqual(sha256(token.getBytes(StandardCharsets.UTF_8))
                        .getBytes(StandardCharsets.US_ASCII), storedHash.getBytes(StandardCharsets.US_ASCII));
    }

    String hash(String token) {
        return sha256(token.getBytes(StandardCharsets.UTF_8));
    }

    static String sha256(byte[] input) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 no está disponible.", e);
        }
    }
}
