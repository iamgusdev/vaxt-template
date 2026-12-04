<p align="right">
  <strong>English</strong> | <a href="README.zh-CN.md">简体中文</a>
</p>

# Vaxt Template

A standardized **Java 21 + Spring Boot 3.4.3** business application template built on `com.valcub:vaxt:1.0.0`, following **Functional Domain Modeling (Functional DDD)** and **Vertical Slice Architecture (VSA)** with **Zero Lombok**.

## Quick Start

### 1. Environment Setup

Copy the environment template and adjust as needed (`.env` is in `.gitignore` and must never be committed):

```bash
cp .env.example .env
```

`src/main/resources/application.yml` loads `.env` automatically via `spring.config.import: optional:file:.env[.properties]`, injecting secrets such as `vaxt.security.jwt-secret: "${VAXT_JWT_SECRET:}"`.

### 2. Application Startup & Built-in Capabilities

`VaxtTemplateApplication` is annotated with `@EnableVaxtRedisson`:
- Automatically switches `CaptchaStore` and `TokenRevocationStore` to Redis (backed by Redisson `JsonJacksonCodec` and JSON-serialized `RedisTemplate`).
- Provides `DistributedLockHelper` and `DistributedRateLimiter` (demonstrated in the `PayOrder` slice).

### 3. Run Tests

```bash
./mvnw clean test
```

The test suite includes:
- `ArchitectureGuardTest` (ArchUnit rules: zero Spring/IO/ORM dependencies in `domain/`, zero direct coupling between modules, controllers must explicitly return `ApiResponse`)
- `OrderDeciderTest` (zero-Spring, zero-Mock pure domain unit tests)
- `AuthSliceTest`, `CreateOrderSliceTest`, `CreateTagSliceTest` (end-to-end MockMvc slice tests using H2 + `test-schema.sql`)

## Project Structure

- `shared/`: Business-level shared kernel
  - `shared/vo/`: Shared value objects (e.g., `Money`, `Email`)
  - `shared/domain/`: Cross-domain pure policy functions (e.g., `TaxCalculationPolicy`)
  - `shared/events/`: Cross-module integration events (e.g., `OrderPaidIntegrationEvent`)
  - `shared/kernel/`: Project-level shared kernel extensions (`SharedKernelMarker`, custom contracts beyond `vaxt`)
  - `shared/port/`: Project-level business ports (e.g., `FileStoragePort`, implemented under `integrations/`)
- `integrations/`: Third-party integrations & custom extensions (add subdirectories as needed)
  - `integrations/log/`: Logging and audit event listeners (e.g., `AuthLogListener`)
  - `integrations/persistence/`: MyBatis persistence configuration (`MyBatisConfig`, using `mybatis-spring-boot-starter:3.0.4`)
  - `integrations/security/`, `integrations/mq/`, `integrations/external/`: Optional extension slots for custom auth beans, MQ adapters, or external SDKs
- `modules/auth/`: Authentication example slices (`Login`, `GetProfile`, and demo `InMemoryDemoUserCredentialsProvider`; `/auth/captcha`, `/auth/refresh`, `/auth/logout` are provided by `vaxt`)
- `modules/order/`: Core complex domain example
  - `Sealed Interface` state machine (`Order`) + `VersionedAggregate` + pure `OrderDecider` + `OrderPricingPolicy`
  - Slices: `CreateOrder`, `PayOrder` (`DistributedLockHelper` + `OrderPaidIntegrationEvent`), `CancelOrder`, `GetOrderDetail`, `ListOrders`
  - `subscribers/`: Reserved directory for cross-module event subscribers
- `modules/tag/`: Simple CRUD supporting domain example (exempt from `Decider`)
  - `Tag`, `TagError`, MyBatis `TagMapper` (`@Mapper` with SQL `LIMIT/OFFSET` pagination), `TagRepository`
  - Slices: `CreateTag`, `UpdateTag`, `DeleteTag`, `GetTagDetail`, `ListTags` (paginated via `PageQuery` / `PageResult`)
- `resources/`: Configuration files only (**never create `db/migration/*.sql`**)

## Agent Skills (Recommended)

Install the official `vaxt` and `vaxt-template` Agent Skills from [vaxt-skills](https://github.com/iamgusdev/vaxt-skills) so your AI coding assistant follows `vaxt` conventions, DDL-First guardrails, and Dual-Track Routing:

```bash
npx skills add iamgusdev/vaxt-skills
```
