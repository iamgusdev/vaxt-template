<p align="right">
  <strong>English</strong> | <a href="README.zh-CN.md">简体中文</a>
</p>

# Vaxt Template

A standardized **Java 21 + Spring Boot 3.4.3** business application template built on `com.valcub:vaxt:1.0.1`, following **Functional Domain Modeling (Functional DDD)** and **Vertical Slice Architecture (VSA)** with **Zero Lombok**.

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
- Provides `DistributedLockHelper` and `DistributedRateLimiter`.

### 3. Run Tests

```bash
./mvnw clean test
```

The test suite includes:
- `ArchitectureGuardTest` (ArchUnit rules: zero Spring/IO/ORM dependencies in `domain/`, zero direct coupling between modules, controllers must explicitly return `ApiResponse`)
- `MenuDeciderTest`, `OrganizationDeciderTest`, `RoleDeciderTest`, `PositionDeciderTest` (zero-Spring, zero-Mock pure domain unit tests)
- `AuthSliceTest`, `MenuSliceTest`, `OrganizationSliceTest`, `PositionSliceTest`, `RoleSliceTest`, `UserSliceTest` (end-to-end MockMvc slice tests using H2 + `test-schema.sql`)

## Project Structure

- `shared/`: Business-level shared kernel
  - `shared/vo/`: Shared value objects
  - `shared/domain/`: Cross-domain pure policy and tree helpers (`TreeNode`, `DirectoryTree`)
  - `shared/events/`: Cross-module integration events
  - `shared/kernel/`: Project-level shared kernel extensions
  - `shared/port/`: Project-level cross-module ports (`AccessRevisionPort`, `OrganizationReadPort`, `MenuReadPort`, `UserReadPort`, implemented under `integrations/persistence/`)
- `integrations/`: Third-party integrations & custom extensions (add subdirectories as needed)
  - `integrations/log/`: Logging and audit event listeners (`AuthLogListener`)
  - `integrations/persistence/`: MyBatis persistence configuration (`MyBatisConfig` scanning `modules` & `integrations.persistence`, `MyBatisSystemDirectoryAdapter`, `SystemDirectoryMapper` + `SystemDirectoryMapper.xml`)
  - `integrations/security/`: Session version validation interceptor (`SessionVersionInterceptor`, `WebSecurityMvcConfig`); extend with custom auth beans as needed
  - `integrations/mq/`, `integrations/external/`: Optional extension slots for MQ adapters or external SDKs
- `modules/auth/`: Authentication slices (`Login`, `GetCurrentSession` `/auth/me`, and MyBatis-backed `DatabaseUserCredentialsProvider`; `/auth/captcha`, `/auth/refresh`, `/auth/logout` are provided by `vaxt`)
- `modules/menu/`, `modules/organization/`, `modules/role/`, `modules/position/`: Track A core complex domain modules (`Decider` + `DomainEvent` + global `sys_access_revision` optimistic concurrency + `@PreAuthorize` + co-located `*Mapper.xml`)
- `modules/user/`: Track B simple CRUD supporting domain module (exempt from `Decider`, flat `domain/` + `repository/` + `commands/` + `queries/`, `@PreAuthorize`)
- `resources/`: Configuration files only (**never create `db/migration/*.sql`**)

## Agent Skills (Recommended)

Install the official `vaxt` Agent Skill from [vaxt-skills](https://github.com/iamgusdev/vaxt-skills) so your AI coding assistant follows `vaxt` conventions, DDL-First guardrails, MyBatis XML placement, and Dual-Track Routing:

```bash
npx skills add iamgusdev/vaxt-skills
```
