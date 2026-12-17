# Spring Boot AI Webhook Automation

A clean, production-oriented **Java 17 / Spring Boot 3** starter architecture for ingesting third-party webhooks (Stripe, Shopify, CRM, Forms), running structured **OpenAI / Claude LLM extraction**, persisting results to PostgreSQL, and dispatching real-time Slack / Telegram alerts.

## Architecture
```text
[Webhook Source: Stripe / Shopify / CRM]
        │  (HMAC signature verification)
        ▼
[Spring Boot REST Controller] ──▶ [Async Event Pipeline + Retry]
                                         │
                    ┌────────────────────┴────────────────────┐
                    ▼                                         ▼
         [LLM Structured Extractor]                [PostgreSQL + Redis]
         (OpenAI / Claude JSON Mode)               (Idempotency & Audit)
                    │
                    ▼
        [Slack / Telegram / Email Alerts]
```

## Key Features
- **Signature Verification & Idempotency:** Rejects tampered webhooks and deduplicates retries via Redis keys.
- **Structured AI Extraction:** Normalizes unstructured customer/lead payloads into typed Java DTOs.
- **Resilient Delivery:** Exponential backoff retry and clean error logging.
- **Container-Ready:** Multi-stage `Dockerfile` for instant cloud deployment.

## Quick Start
```bash
export OPENAI_API_KEY=your_key
export WEBHOOK_SECRET=your_secret
mvn spring-boot:run
```

## Contact
Built by **Shuai Wang** — [Contra Portfolio](https://contra.com/2rl07cm2/services) | [X (@Ws19985)](https://x.com/Ws19985)
