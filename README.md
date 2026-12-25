# DPDP Act Automated Consent & Right-to-Erasure Orchestrator

A Java Spring Boot backend application that manages user consent, maintains tamper-evident audit records, and automates personal data deletion requests.

## Overview

This project demonstrates key data privacy workflows inspired by India's Digital Personal Data Protection (DPDP) Act, 2023.

It allows users to grant or withdraw consent, verifies consent before data processing, maintains a SHA-256 hash-chained audit history, and processes right-to-erasure requests while preserving consent records.

## Tech Stack

- Java 21
- Spring Boot 4.2.0
- Spring Data JPA
- Spring Security
- MySQL
- Maven
- SHA-256
- JUnit 5 and Mockito
- Postman

## Key Features

### 1. Consent Management
- Grant and withdraw user consent.
- Supports MARKETING and ANALYTICS purposes.
- Maintains an append-only consent history.
- Preserves previous consent events.

### 2. Consent Verification
- Verifies the latest consent status before data processing.
- Returns consent status based on the latest record.
- Follows a fail-closed approach when consent is unavailable.

### 3. Tamper-Evident Audit Trail
- Implements SHA-256 hash chaining.
- Each audit record contains its previous record's hash.
- Provides an API to verify audit-chain integrity.
- Helps detect unauthorized changes to consent records.

### 4. Automated Right-to-Erasure
- Accepts personal data deletion requests.
- Processes requests through scheduled background execution.
- Tracks request status: PENDING, IN_PROGRESS, COMPLETED, REJECTED.
- Deletes personal data while preserving consent audit history.

### 5. Security
- Uses Spring Security HTTP Basic Authentication.
- Protects REST API endpoints.

## Architecture

```text
Client (Postman)
      |
      v
Controller Layer
      |
      v
Service Layer
      |
      v
Repository Layer
      |
      v
    MySQL
```

Scheduled background processing handles pending erasure requests.

## Database Tables

| Table | Purpose |
|---|---|
| consent_records | Stores consent history and audit hashes |
| user_personal_data | Stores user personal information |
| erasure_request | Tracks deletion requests and status |

## API Endpoints

| Method | Endpoint | Purpose |
|---|---|---|
| POST | `/api/v1/consents/grant` | Grant consent |
| POST | `/api/v1/consents/withdraw` | Withdraw consent |
| GET | `/api/v1/consents/{userId}/history` | View consent history |
| GET | `/api/v1/consent/check` | Verify consent |
| GET | `/api/v1/consents/{userId}/audit/verify` | Verify audit chain |
| POST | `/api/v1/erasures/requests` | Submit erasure request |
| GET | `/api/v1/erasures/requests` | View user erasure requests |
| GET | `/api/v1/erasures/requests/{id}` | View request status |

All endpoints require HTTP Basic Authentication.

## Setup and Run

### Prerequisites

- Java 21
- MySQL
- Git

### 1. Clone the repository

```bash
git clone https://github.com/vijay19627-sketch/dpdp-consent-orchestrator.git
cd dpdp-consent-orchestrator
```

### 2. Create the database

```sql
CREATE DATABASE consent_orchestrator;
```

### 3. Configure environment variables

Configure these environment variables before running the application:

```text
DB_USERNAME=your_mysql_username
DB_PASSWORD=your_mysql_password
API_PASSWORD=your_api_password
```

The application uses `application.properties` to read these values.

### 4. Run the application

Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

### 5. Run tests

Windows:

```powershell
.\mvnw.cmd test
```

## Testing

- Unit testing using JUnit 5 and Mockito.
- REST API workflow testing using Postman.
- Database verification using MySQL Workbench.

## Important Design Decisions

- Consent history is append-only.
- SHA-256 hash chaining makes audit records tamper-evident, not tamper-proof.
- Personal data deletion does not delete consent audit history.
- Erasure requests are processed asynchronously using scheduled execution.

## Future Improvements

- Implement user-level authentication and authorization.
- Add stronger production-ready security.
- Add integration tests for database concurrency.
- Improve API documentation and monitoring.

## Disclaimer

This is an educational backend project demonstrating consent management, audit integrity, and right-to-erasure workflows. It does not claim full legal compliance with the DPDP Act, 2023.
