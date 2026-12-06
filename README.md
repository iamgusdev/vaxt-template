<p align="right">
  <strong>English</strong> | <a href="README.zh-CN.md">简体中文</a>
</p>

# Vaxt Template

A business application template for Vaxt.

## Quick Start

### 1. Environment Setup

Copy the environment template and fill in your local settings.

```bash
cp .env.example .env
```

### 2. Start the application

Use JDK 21 and configure MySQL and Redis before starting the application.

```bash
./mvnw spring-boot:run
```

### 3. Run Tests

```bash
./mvnw clean test
```
