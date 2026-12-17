package com.shuai.automation;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@RestController
@RequestMapping("/api/v1/webhooks")
public class WebhookAutomationController {

    private final StringRedisTemplate redisTemplate;
    private final String webhookSecret;

    public WebhookAutomationController(
            StringRedisTemplate redisTemplate,
            @Value("${app.webhook.secret:dev-secret}") String webhookSecret) {
        this.redisTemplate = redisTemplate;
        this.webhookSecret = webhookSecret;
    }

    @PostMapping("/{source}")
    public ResponseEntity<Map<String, Object>> ingestWebhook(
            @PathVariable String source,
            @RequestHeader(value = "X-Webhook-Signature", required = false) String signature,
            @RequestHeader(value = "X-Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody String rawPayload) {

        if (!isValidHmac(rawPayload, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .body(Map.of("status", "rejected", "reason", "invalid_signature"));
        }

        String eventKey = (idempotencyKey != null && !idempotencyKey.isBlank())
                ? idempotencyKey
                : UUID.nameUUIDFromBytes(rawPayload.getBytes(StandardCharsets.UTF_8)).toString();

        Boolean firstSeen = redisTemplate.opsForValue()
                .setIfAbsent("webhook:seen:" + eventKey, Instant.now().toString(), Duration.ofHours(24));
        if (Boolean.FALSE.equals(firstSeen)) {
            return ResponseEntity.ok(Map.of(
                    "status", "duplicate_ignored",
                    "eventId", eventKey
            ));
        }

        CompletableFuture.runAsync(() -> processWithAiAndNotify(source, eventKey, rawPayload));

        return ResponseEntity.accepted().body(Map.of(
                "status", "queued",
                "source", source,
                "eventId", eventKey,
                "receivedAt", Instant.now().toString()
        ));
    }

    private void processWithAiAndNotify(String source, String eventId, String payload) {
        // 1. Call OpenAI / Claude structured JSON extraction
        // 2. Persist extracted lead/order entity to PostgreSQL
        // 3. Dispatch formatted Slack / Telegram alert with exponential backoff retry
    }

    private boolean isValidHmac(String payload, String headerSignature) {
        if (headerSignature == null || headerSignature.isBlank()) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    headerSignature.toLowerCase().getBytes(StandardCharsets.UTF_8)
            );
        } catch (Exception ex) {
            return false;
        }
    }
}
