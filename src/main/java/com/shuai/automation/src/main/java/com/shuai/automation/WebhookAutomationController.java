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
            @Value("${automation.webhook.secret:changeme}") String webhookSecret) {
        this.redisTemplate = redisTemplate;
        this.webhookSecret = webhookSecret;
    }

    @PostMapping("/ingest")
    public ResponseEntity<Map<String, Object>> ingestWebhook(
            @RequestHeader(value = "X-Webhook-Signature", required = false) String signature,
            @RequestHeader(value = "X-Idempotency-Key", required = false) String idempotencyKey,
            @RequestBody String rawPayload) {

        if (signature == null || !verifyHmacSha256(rawPayload, signature)) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of(
                    "status", "rejected",
                    "reason", "Invalid HMAC-SHA256 signature"
            ));
        }

        String eventId = (idempotencyKey != null && !idempotencyKey.isBlank())
                ? idempotencyKey
                : UUID.randomUUID().toString();

        String redisKey = "webhook:processed:" + eventId;
        Boolean isNew = redisTemplate.opsForValue().setIfAbsent(redisKey, "1", Duration.ofHours(24));
        if (Boolean.FALSE.equals(isNew)) {
            return ResponseEntity.ok(Map.of(
                    "status", "duplicate_ignored",
                    "eventId", eventId
            ));
        }

        CompletableFuture.runAsync(() -> processWithLlmAndAlert(eventId, rawPayload));

        return ResponseEntity.accepted().body(Map.of(
                "status", "queued",
                "eventId", eventId,
                "receivedAt", Instant.now().toString()
        ));
    }

    private void processWithLlmAndAlert(String eventId, String rawPayload) {
        // 1. Call OpenAI / Claude JSON-mode extractor to map payload into structured lead/order DTO
        // 2. Persist extracted record to PostgreSQL audit table
        // 3. Dispatch formatted alert to Slack / Telegram with exponential backoff retry
    }

    private boolean verifyHmacSha256(String payload, String expectedHex) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(webhookSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
            String computed = HexFormat.of().formatHex(digest);
            return MessageDigest.isEqual(
                    computed.getBytes(StandardCharsets.UTF_8),
                    expectedHex.trim().toLowerCase().getBytes(StandardCharsets.UTF_8)
            );
        } catch (Exception e) {
            return false;
        }
    }
}
