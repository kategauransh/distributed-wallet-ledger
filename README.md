# High-Throughput Distributed Ledger & Wallet System

A production-ready Spring Boot application illustrating a high-throughput, concurrency-safe distributed ledger and wallet system.

---

## 🛠️ Architecture Overview
* **Optimistic Locking**: Utilizes JPA `@Version` locking to protect wallet balances during concurrent debit requests. In case of access collisions, the service backs off randomly and retries.
* **Audit Trail**: Divides mutable state (`Wallet` entity) from append-only records (`Transaction` log) to ensure auditability.

---

## 🚀 How to Run Locally

### Prerequisites
* Java 17+ installed
* Maven installed

### Setup & Run
1. Run application:
   ```bash
   ./mvnw spring-boot:run
   ```
2. Seed the wallets:
   ```bash
   curl -X POST http://localhost:8080/api/ledger/setup
   ```
3. Run the concurrency simulation (triggers 50 concurrent transactions):
   ```bash
   curl -X POST http://localhost:8080/api/ledger/concurrency-test
   ```
   * *Expected output:* Final source balance should be exactly `$9500.00`, final destination balance should be exactly `$500.00`, and `balanceDrift` should be exactly `0`.
