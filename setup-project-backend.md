# Eventsky Service Core — Spring Boot Backend Agent Guide (v2.11)

เอกสารฉบับนี้ใช้เป็น **System Prompt Instruction & Architecture Specification** สำหรับ AI Developer Agent ในการสร้างและพัฒนาโปรเจกต์ Spring Boot (Java 17 / 21) ร่วมกับ PostgreSQL และ Docker Containerization สำหรับระบบ **Eventsky Service Core**

## 1. Context & Core Technology Stack

* **Domain**: Eventsky Service Core (ระบบจัดงานอีเวนต์ Event Management System)
* **Tech Stack**:
  * **Language**: Java 21 (Eclipse Temurin JDK)
  * **Framework**: Spring Boot 3.x (Spring Web, Spring Data JPA, Spring Security, Spring Validation)
  * **Database**: PostgreSQL 16
  * **Migration Tool**: Flyway / Liquibase
  * **Containerization**: Docker & Docker Compose
  * **Documentation**: Springdoc OpenAPI / Swagger 3
* **Architectural Pattern**: Modular Architecture (Feature-based Package Structure)

---

## 2. Directory & Package Structure (Modular Standard)

Agent ต้องสร้างและวางไฟล์โดยอ้างอิงโครงสร้างแบบ **Feature-based / Modular Packaging** ดังนี้เท่านั้น:

```
eventsky-backend/
├── Dockerfile                           <-- Multi-stage Docker Build
├── docker-compose.yml                   <-- Orchestration (App + PostgreSQL)
├── pom.xml / build.gradle               <-- Build configuration
├── src/
│   ├── main/
│   │   ├── java/com/eventsky/app/
│   │   │   ├── common/                  <-- Cross-cutting concerns สำหรับทั้งระบบ
│   │   │   │   ├── config/              <-- Security (JWT), CORS, Swagger, JPA Audit, Async/Scheduler
│   │   │   │   ├── constants/           <-- Global Enums & Constants (Currency, SystemRole ฯลฯ)
│   │   │   │   ├── exception/           <-- Global Exception Handler & Base Exception
│   │   │   │   ├── response/            <-- Standardized API Response Wrapper
│   │   │   │   ├── security/            <-- JWT Filter, RBAC, ตรวจสิทธิ์ระดับ Organization / Event
│   │   │   │   ├── scheduler/           <-- งานตามเวลา: Order หมดอายุ, เตือนก่อนงาน, สร้าง Payout
│   │   │   │   └── utils/               <-- Money (หน่วยสตางค์), QR Signer, Slug/Code Generator
│   │   │   └── modules/                 <-- Feature Domain Modules
│   │   │       ├── auth/                <-- สมัครสมาชิก ล็อกอิน ยืนยันอีเมล รีเซ็ตรหัสผ่าน Token
│   │   │       ├── user/                <-- โปรไฟล์ผู้ใช้ และการจัดการผู้ใช้โดยแอดมิน
│   │   │       ├── organization/        <-- องค์กรผู้จัด ทีมงาน คำเชิญ บัญชีรับเงิน
│   │   │       ├── event/               <-- งาน, หมวดหมู่, สถานที่, Agenda (session), วิทยากร, การอนุมัติงาน
│   │   │       ├── ticketing/           <-- ประเภทตั๋ว, โควตา, โค้ดส่วนลด, Order, Ticket (QR), Waitlist, โอนตั๋ว
│   │   │       ├── payment/             <-- Payment, Webhook, Refund, Payout, Ledger, Gateway Adapter
│   │   │       ├── checkin/             <-- สแกน QR, เช็คอินด้วยมือ, ซิงค์ออฟไลน์
│   │   │       ├── notification/        <-- Template, คิวส่ง Email/SMS/Push, ประกาศถึงผู้เข้าร่วม
│   │   │       ├── report/              <-- Dashboard, สถิติ, Export CSV
│   │   │       └── admin/               <-- อนุมัติ/ระงับงาน, ระงับผู้ใช้, Audit Log, System Setting
│   │   └── resources/
│   │       ├── application.yml          <-- Global Configuration
│   │       ├── application-dev.yml      <-- Dev Profile Configuration
│   │       └── db/migration/            <-- Flyway SQL Migration scripts
│   └── test/                            <-- Unit / Integration Test (Testcontainers + PostgreSQL)
```

### โครงสร้างภายในแต่ละโมดูล

ทุกโมดูลใช้รูปแบบเดียวกัน ตัวอย่างโมดูล `ticketing`:

```
modules/ticketing/
├── controller/    <-- REST Controller (รับ/ส่ง DTO เท่านั้น)
├── service/       <-- Business Logic และ Transaction Boundary
├── repository/    <-- Spring Data JPA Repository
├── entity/        <-- JPA Entity ที่ map กับตารางในหัวข้อ 5
├── dto/           <-- Request / Response DTO
├── mapper/        <-- Entity <-> DTO
└── event/         <-- Domain Event เช่น OrderPaidEvent, OrderExpiredEvent
```

### กฎการเรียกข้ามโมดูล

* โมดูลหนึ่งเรียกอีกโมดูลผ่าน `service` (Public API ของโมดูล) เท่านั้น ห้ามเรียก `repository` หรือ `entity` ข้ามโมดูล
* ผลลัพธ์ที่ต้องแจ้งโมดูลอื่น (เช่น ชำระเงินสำเร็จแล้วต้องออกตั๋วและส่งอีเมล) ให้ส่งผ่าน Domain Event ของ Spring เพื่อให้โมดูลต้นทางไม่ผูกกับโมดูลปลายทาง
* การจองโควตาตั๋วทำใน `ticketing` ด้วยคำสั่ง `UPDATE` แบบ atomic ภายใน Transaction เดียว ห้ามอ่านค่าแล้วนำไปคำนวณในโค้ด
* การรับ Webhook ของ Payment Gateway อยู่ใน `payment` เท่านั้น และต้องตรวจลายเซ็นกับ `provider_event_id` ซ้ำก่อนประมวลผลทุกครั้ง

---

## 3. PostgreSQL Configuration & Application Properties

### `application.yml`
```yaml
spring:
  application:
    name: eventsky-service-core
  profiles:
    active: ${SPRING_PROFILES_ACTIVE:dev}

  datasource:
    url: jdbc:postgresql://${DB_HOST:localhost}:${DB_PORT:5432}/${DB_NAME:eventsky_db}
    username: ${DB_USER:eventsky_admin}
    password: ${DB_PASSWORD:eventsky_secret_123}
    driver-class-name: org.postgresql.Driver
    hikari:
      maximum-pool-size: 10
      minimum-idle: 5
      idle-timeout: 300000
      connection-timeout: 20000

  jpa:
    database-platform: org.hibernate.dialect.PostgreSQLDialect
    hibernate:
      ddl-auto: validate # Use Flyway for schema management in prod
    show-sql: false
    properties:
      hibernate:
        format_sql: true
        jdbc:
          lob:
            non_contextual_creation: true

  flyway:
    enabled: true
    baseline-on-migrate: true
    locations: classpath:db/migration

server:
  port: 8080
```

---

## 4. Docker Environment Setup

### 4.1 Multi-Stage `Dockerfile`
```dockerfile
# Stage 1: Build Phase
FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /app

# Copy Maven/Gradle wrapper and dependency definition files
COPY gradle gradle
COPY gradlew build.gradle settings.gradle ./
RUN ./gradlew dependencies --no-daemon

# Copy source code and build runnable JAR
COPY src src
RUN ./gradlew bootJar --no-daemon -x test

# Stage 2: Production Runtime Phase
FROM eclipse-temurin:21-jre-alpine AS runner
WORKDIR /app

# Create non-root user for security
RUN addgroup -S eventsky && adduser -S eventsky -G eventsky
USER eventsky:eventsky

# Copy compiled JAR from builder stage
COPY --from=builder /app/build/libs/*.jar app.jar

EXPOSE 8080

HEALTHCHECK --interval=30s --timeout=3s --retries=3 \
  CMD wget --quiet --tries=1 --spider http://localhost:8080/actuator/health || exit 1

ENTRYPOINT ["java", "-jar", "-Dspring.profiles.active=prod", "app.jar"]
```

### 4.2 `docker-compose.yml`
```yaml
version: '3.8'

services:
  # 1. PostgreSQL Database Service
  postgres:
    image: postgres:16-alpine
    container_name: eventsky-postgres
    restart: always
    environment:
      POSTGRES_DB: eventsky_db
      POSTGRES_USER: eventsky_admin
      POSTGRES_PASSWORD: eventsky_secret_123
      TZ: Asia/Bangkok
    ports:
      - "5432:5432"
    volumes:
      - postgres_data:/var/lib/postgresql/data
    healthcheck:
      test: ["CMD-SHELL", "pg_isready -U eventsky_admin -d eventsky_db"]
      interval: 5s
      timeout: 5s
      retries: 5
    networks:
      - eventsky-network

  # 2. Spring Boot Backend Service
  backend:
    build:
      context: .
      dockerfile: Dockerfile
    container_name: eventsky-backend
    restart: always
    ports:
      - "8080:8080"
    environment:
      SPRING_PROFILES_ACTIVE: dev
      DB_HOST: postgres
      DB_PORT: 5432
      DB_NAME: eventsky_db
      DB_USER: eventsky_admin
      DB_PASSWORD: eventsky_secret_123
    depends_on:
      postgres:
        condition: service_healthy
    networks:
      - eventsky-network

volumes:
  postgres_data:
    driver: local

networks:
  eventsky-network:
    driver: bridge
```

---

## 5. PostgreSQL Schema Definition (Flyway Migration Script `V1__init_schema.sql`)

รูปแบบด้านล่างเป็น **DBML** ใช้เป็นต้นแบบเขียน `V1__init_schema.sql` (แปลงด้วย dbml-cli หรือเขียน SQL ตาม) เงินทุกช่องเก็บเป็น **หน่วยสตางค์** (`integer` / `bigint`) ห้ามใช้ `float` และเวลาทุกช่องเป็น `timestamptz` (UTC)

```dbml
// Event Management System — Schema v1
// ส่วนที่ 1: MVP (Identity, Event, Ticketing, Payment, Check-in, Notification, Audit)
// ส่วนที่ 2: เฟส V1.1 (Waitlist, โอนตั๋ว, เชิญ/RSVP, ลงทะเบียนเซสชัน, ประกาศ)

Project event_management_system {
  database_type: 'PostgreSQL'
  Note: 'ระบบจัดงาน — ผู้จัดงานสร้างงาน ขายตั๋ว รับเงิน เช็คอิน และดูรายงาน'
}

// =====================================================================
// ENUMS
// =====================================================================

Enum system_role {
  ADMIN [note: 'ผู้ดูแลระบบ']
  USER  [note: 'ผู้ใช้ทั่วไป สิทธิ์จริงมาจาก organization_members และ tickets']
}

Enum user_status {
  PENDING_VERIFICATION [note: 'สมัครแล้ว ยังไม่ยืนยันอีเมล']
  ACTIVE
  SUSPENDED
  DEACTIVATED
}

Enum org_member_role {
  OWNER   [note: 'เจ้าของ Organization']
  MANAGER [note: 'จัดการงาน ตั๋ว Agenda ดูรายงาน']
  STAFF   [note: 'เช็คอินและดูรายชื่อ']
  FINANCE [note: 'ดูการเงินและ Payout']
}

Enum membership_status {
  INVITED
  ACTIVE
  REMOVED
}

Enum invitation_status {
  SENT
  ACCEPTED
  DECLINED
  EXPIRED
  REVOKED
}

Enum auth_token_type {
  EMAIL_VERIFICATION
  PASSWORD_RESET
  EMAIL_CHANGE
}

Enum event_status {
  DRAFT
  PENDING_APPROVAL
  REJECTED
  APPROVED
  PUBLISHED
  ONGOING
  COMPLETED
  CANCELLED
  SUSPENDED
  ARCHIVED
}

Enum event_type {
  CONFERENCE
  WORKSHOP
  SEMINAR
  CONCERT
  EXHIBITION
  FESTIVAL
  SPORT
  NETWORKING
  PRIVATE_PARTY
  WEDDING
  CORPORATE
  OTHER
}

Enum event_format {
  ONSITE
  ONLINE
  HYBRID
}

Enum event_visibility {
  PUBLIC   [note: 'ค้นหาได้']
  UNLISTED [note: 'มีลิงก์เท่านั้น']
  PRIVATE  [note: 'ต้องมีคำเชิญ']
}

Enum approval_decision {
  APPROVED
  REJECTED
  CHANGES_REQUESTED
}

Enum session_type {
  KEYNOTE
  TALK
  PANEL
  WORKSHOP
  BREAK
  NETWORKING
  OTHER
}

Enum session_status {
  SCHEDULED
  ONGOING
  COMPLETED
  CANCELLED
}

Enum speaker_role {
  KEYNOTE_SPEAKER
  SPEAKER
  PANELIST
  MODERATOR
  HOST
}

Enum ticket_price_type {
  FREE
  PAID
  DONATION
}

Enum ticket_type_status {
  DRAFT
  ON_SALE
  PAUSED
  SOLD_OUT
  ENDED
  HIDDEN
}

Enum order_status {
  PENDING_PAYMENT
  PAYMENT_FAILED
  PAID
  PARTIALLY_REFUNDED
  REFUNDED
  EXPIRED
  CANCELLED
}

Enum order_source {
  WEB
  MOBILE
  ADMIN_MANUAL
  IMPORT
  INVITATION
  WAITLIST
}

Enum ticket_status {
  ISSUED
  CHECKED_IN
  TRANSFER_PENDING
  TRANSFERRED
  CANCELLED
  VOIDED
  NO_SHOW
}

Enum discount_type {
  PERCENTAGE   [note: 'discount_value = 1..100']
  FIXED_AMOUNT [note: 'discount_value = สตางค์']
}

Enum promo_code_status {
  ACTIVE
  PAUSED
  EXPIRED
  EXHAUSTED
}

Enum promo_redemption_status {
  RESERVED [note: 'จองสิทธิ์ระหว่างรอชำระ']
  REDEEMED
  RELEASED
}

Enum currency_code {
  THB
  USD
}

Enum fee_bearer {
  ATTENDEE [note: 'บวกค่าธรรมเนียมเพิ่มกับผู้ซื้อ']
  ORGANIZER [note: 'หักจากรายได้ผู้จัด']
}

Enum payment_provider {
  OMISE
  STRIPE
  TWO_C_TWO_P
  MANUAL
}

Enum payment_method {
  PROMPTPAY_QR
  CREDIT_CARD
  DEBIT_CARD
  INTERNET_BANKING
  MOBILE_BANKING
  TRUEMONEY
  BANK_TRANSFER
  CASH
  FREE
}

Enum payment_status {
  PENDING
  PROCESSING
  SUCCEEDED
  FAILED
  EXPIRED
  CANCELLED
}

Enum refund_status {
  REQUESTED
  APPROVED
  REJECTED
  PROCESSING
  COMPLETED
  FAILED
}

Enum refund_reason {
  CUSTOMER_REQUEST
  EVENT_CANCELLED
  EVENT_RESCHEDULED
  DUPLICATE_PAYMENT
  FRAUD
  ORGANIZER_DECISION
  OTHER
}

Enum refund_initiator {
  ATTENDEE
  ORGANIZER
  ADMIN
  SYSTEM
}

Enum payout_status {
  PENDING
  ON_HOLD
  PROCESSING
  PAID
  FAILED
  CANCELLED
}

Enum ledger_entry_type {
  SALE
  REFUND
  PLATFORM_FEE
  GATEWAY_FEE
  PAYOUT
  ADJUSTMENT
}

Enum check_in_method {
  QR_SCAN
  MANUAL
  SELF_KIOSK
  OFFLINE_SYNC
}

Enum check_in_result {
  SUCCESS
  ALREADY_CHECKED_IN
  INVALID_TICKET
  WRONG_EVENT
  TICKET_CANCELLED
  OUTSIDE_TIME_WINDOW
  NOT_ALLOWED_ZONE
}

Enum notification_channel {
  EMAIL
  SMS
  PUSH
  IN_APP
  LINE
}

Enum notification_status {
  QUEUED
  SENDING
  SENT
  DELIVERED
  OPENED
  FAILED
  BOUNCED
}

Enum notification_type {
  EMAIL_VERIFICATION
  PASSWORD_RESET
  ORDER_CONFIRMATION
  TICKET_ISSUED
  PAYMENT_FAILED
  ORDER_EXPIRED
  EVENT_REMINDER
  EVENT_CHANGED
  EVENT_CANCELLED
  REFUND_UPDATE
  WAITLIST_OFFER
  TRANSFER_REQUEST
  INVITATION
  SURVEY_REQUEST
  EVENT_APPROVAL_RESULT
  PAYOUT_UPDATE
  ANNOUNCEMENT
  TEAM_INVITATION
}

Enum audit_action {
  CREATE
  UPDATE
  DELETE
  APPROVE
  REJECT
  SUSPEND
  RESTORE
  LOGIN
  LOGOUT
  REFUND
  PAYOUT
  EXPORT
  PERMISSION_CHANGE
}

Enum audit_target_type {
  USER
  ORGANIZATION
  EVENT
  TICKET_TYPE
  ORDER
  PAYMENT
  REFUND
  PAYOUT
  PROMO_CODE
  SETTING
}

// เฟส V1.1
Enum transfer_status {
  PENDING
  ACCEPTED
  DECLINED
  EXPIRED
  CANCELLED
}

Enum waitlist_status {
  WAITING
  OFFERED
  CONVERTED
  EXPIRED
  CANCELLED
}

Enum enrollment_status {
  ENROLLED
  WAITLISTED
  CANCELLED
  ATTENDED
  ABSENT
}

Enum announcement_segment {
  ALL_ATTENDEES
  CHECKED_IN
  NOT_CHECKED_IN
  BY_TICKET_TYPE
  CUSTOM_LIST
}

Enum announcement_status {
  DRAFT
  SCHEDULED
  SENDING
  SENT
  CANCELLED
}

// =====================================================================
// 1) IDENTITY & ORGANIZATION
// =====================================================================

Table users {
  id                 uuid          [pk, default: `gen_random_uuid()`]
  email              varchar(255)  [unique, not null, note: 'เก็บตัวพิมพ์เล็ก (ใช้ citext ใน SQL)']
  password_hash      text          [note: 'argon2 / bcrypt']
  full_name          varchar(150)  [not null]
  phone              varchar(20)
  avatar_url         text
  system_role        system_role   [not null, default: 'USER']
  status             user_status   [not null, default: 'PENDING_VERIFICATION']
  email_verified_at  timestamptz
  failed_login_count smallint      [not null, default: 0]
  locked_until       timestamptz   [note: 'ผิด 5 ครั้งล็อก 15 นาที']
  last_login_at      timestamptz
  marketing_opt_in   boolean       [not null, default: false]
  pdpa_consented_at  timestamptz
  created_at         timestamptz   [not null, default: `now()`]
  updated_at         timestamptz   [not null, default: `now()`]
  deleted_at         timestamptz

  indexes {
    status
  }
}

Table auth_tokens {
  id         uuid            [pk, default: `gen_random_uuid()`]
  user_id    uuid            [not null, ref: > users.id]
  type       auth_token_type [not null]
  token_hash varchar(128)    [unique, not null, note: 'เก็บ hash ไม่เก็บ token จริง']
  meta       jsonb           [note: 'เช่น new_email']
  expires_at timestamptz     [not null]
  used_at    timestamptz
  created_at timestamptz     [not null, default: `now()`]

  indexes {
    (user_id, type)
  }
}

Table refresh_tokens {
  id          uuid         [pk, default: `gen_random_uuid()`]
  user_id     uuid         [not null, ref: > users.id]
  family_id   uuid         [not null, note: 'ใช้ตรวจ token reuse (rotation)']
  token_hash  varchar(128) [unique, not null]
  user_agent  varchar(300)
  ip_address  inet
  expires_at  timestamptz  [not null]
  revoked_at  timestamptz
  created_at  timestamptz  [not null, default: `now()`]

  indexes {
    user_id
    family_id
  }
}

Table organizations {
  id            uuid         [pk, default: `gen_random_uuid()`]
  owner_id      uuid         [not null, ref: > users.id]
  name          varchar(150) [not null]
  slug          varchar(80)  [unique, not null]
  description   text
  logo_url      text
  tax_id        varchar(20)
  contact_email varchar(255)
  contact_phone varchar(20)
  created_at    timestamptz  [not null, default: `now()`]
  updated_at    timestamptz  [not null, default: `now()`]
  deleted_at    timestamptz
}

Table organization_members {
  id              uuid              [pk, default: `gen_random_uuid()`]
  organization_id uuid              [not null, ref: > organizations.id]
  user_id         uuid              [not null, ref: > users.id]
  role            org_member_role   [not null]
  status          membership_status [not null, default: 'ACTIVE']
  created_at      timestamptz       [not null, default: `now()`]

  indexes {
    (organization_id, user_id) [unique]
    user_id
  }
}

Table organization_invitations {
  id              uuid              [pk, default: `gen_random_uuid()`]
  organization_id uuid              [not null, ref: > organizations.id]
  email           varchar(255)      [not null]
  role            org_member_role   [not null]
  token_hash      varchar(128)      [unique, not null]
  status          invitation_status [not null, default: 'SENT']
  invited_by      uuid              [not null, ref: > users.id]
  expires_at      timestamptz       [not null, note: '7 วัน']
  responded_at    timestamptz
  created_at      timestamptz       [not null, default: `now()`]

  indexes {
    (organization_id, email)
  }
}

Table organization_bank_accounts {
  id                    uuid         [pk, default: `gen_random_uuid()`]
  organization_id       uuid         [not null, ref: > organizations.id]
  bank_code             varchar(10)  [not null]
  account_name          varchar(150) [not null]
  account_number_enc    text         [not null, note: 'เข้ารหัสก่อนบันทึก ห้ามเก็บ plain text']
  account_number_last4  varchar(4)   [not null, note: 'แสดงผลบนหน้าจอ']
  is_default            boolean      [not null, default: false]
  verified_at           timestamptz
  created_at            timestamptz  [not null, default: `now()`]

  indexes {
    organization_id
  }
}

// =====================================================================
// 2) EVENT
// =====================================================================

Table event_categories {
  id         uuid         [pk, default: `gen_random_uuid()`]
  slug       varchar(60)  [unique, not null]
  name_th    varchar(80)  [not null]
  name_en    varchar(80)
  sort_order smallint     [not null, default: 0]
  is_active  boolean      [not null, default: true]
}

Table venues {
  id              uuid          [pk, default: `gen_random_uuid()`]
  organization_id uuid          [ref: > organizations.id, note: 'null = สถานที่ส่วนกลาง']
  name            varchar(200)  [not null]
  address         text
  province        varchar(80)
  latitude        numeric(9,6)
  longitude       numeric(9,6)
  capacity        integer
  created_at      timestamptz   [not null, default: `now()`]
}

Table events {
  id                       uuid             [pk, default: `gen_random_uuid()`]
  organization_id          uuid             [not null, ref: > organizations.id]
  category_id              uuid             [ref: > event_categories.id]
  venue_id                 uuid             [ref: > venues.id]
  created_by               uuid             [not null, ref: > users.id]
  slug                     varchar(120)     [unique, not null]
  title                    varchar(200)     [not null]
  summary                  varchar(500)
  description              text
  cover_url                text
  type                     event_type       [not null]
  format                   event_format     [not null, default: 'ONSITE']
  visibility               event_visibility [not null, default: 'PUBLIC']
  status                   event_status     [not null, default: 'DRAFT']
  start_at                 timestamptz      [not null]
  end_at                   timestamptz      [not null, note: 'CHECK end_at > start_at']
  timezone                 varchar(50)      [not null, default: 'Asia/Bangkok']
  capacity                 integer          [not null, note: 'CHECK capacity > 0']
  location_name            varchar(200)
  location_address         text
  online_url               text
  currency                 currency_code    [not null, default: 'THB']
  fee_bearer               fee_bearer       [not null, default: 'ATTENDEE']
  platform_fee_bps         integer          [not null, default: 0, note: 'ค่าธรรมเนียมแพลตฟอร์ม หน่วย basis point (100 = 1%)']
  max_tickets_per_order    smallint         [not null, default: 10]
  check_in_opens_before_min integer         [not null, default: 120]
  allow_transfer           boolean          [not null, default: false]
  refund_policy            jsonb            [note: '[{"days_before":7,"percent":100},{"days_before":3,"percent":50},{"days_before":0,"percent":0}]']
  published_at             timestamptz
  cancelled_at             timestamptz
  cancel_reason            text
  created_at               timestamptz      [not null, default: `now()`]
  updated_at               timestamptz      [not null, default: `now()`]
  deleted_at               timestamptz

  indexes {
    (status, start_at)
    (organization_id, status)
    category_id
  }
}

Table event_approvals {
  id          uuid              [pk, default: `gen_random_uuid()`]
  event_id    uuid              [not null, ref: > events.id]
  reviewer_id uuid              [not null, ref: > users.id]
  decision    approval_decision [not null]
  reason      text              [note: 'บังคับเมื่อ REJECTED / CHANGES_REQUESTED']
  created_at  timestamptz       [not null, default: `now()`]

  indexes {
    event_id
  }
}

Table event_change_logs {
  id         uuid        [pk, default: `gen_random_uuid()`]
  event_id   uuid        [not null, ref: > events.id]
  changed_by uuid        [not null, ref: > users.id]
  field      varchar(60) [not null, note: 'เช่น start_at, location_name, capacity']
  old_value  jsonb
  new_value  jsonb
  reason     text
  created_at timestamptz [not null, default: `now()`]

  indexes {
    event_id
  }
}

Table speakers {
  id              uuid         [pk, default: `gen_random_uuid()`]
  organization_id uuid         [not null, ref: > organizations.id]
  name            varchar(150) [not null]
  title           varchar(150)
  bio             text
  photo_url       text
  created_at      timestamptz  [not null, default: `now()`]
}

Table event_sessions {
  id                 uuid           [pk, default: `gen_random_uuid()`]
  event_id           uuid           [not null, ref: > events.id]
  title              varchar(200)   [not null]
  description        text
  type               session_type   [not null, default: 'TALK']
  status             session_status [not null, default: 'SCHEDULED']
  room               varchar(80)
  start_at           timestamptz    [not null]
  end_at             timestamptz    [not null, note: 'CHECK end_at > start_at']
  capacity           integer        [note: 'null = ไม่จำกัด']
  requires_enrollment boolean       [not null, default: false]
  sort_order         smallint       [not null, default: 0]
  created_at         timestamptz    [not null, default: `now()`]
  updated_at         timestamptz    [not null, default: `now()`]

  indexes {
    (event_id, start_at)
  }
}

Table session_speakers {
  session_id uuid         [not null, ref: > event_sessions.id]
  speaker_id uuid         [not null, ref: > speakers.id]
  role       speaker_role [not null, default: 'SPEAKER']

  indexes {
    (session_id, speaker_id) [pk]
  }
}

// =====================================================================
// 3) TICKETING
// =====================================================================

Table ticket_types {
  id             uuid               [pk, default: `gen_random_uuid()`]
  event_id       uuid               [not null, ref: > events.id]
  name           varchar(120)       [not null]
  description    text
  price_type     ticket_price_type  [not null]
  price_satang   integer            [not null, default: 0, note: 'CHECK >= 0 และ FREE ต้องเป็น 0']
  quota          integer            [not null, note: 'CHECK quota >= 0']
  sold_count     integer            [not null, default: 0]
  reserved_count integer            [not null, default: 0, note: 'CHECK sold_count + reserved_count <= quota']
  min_per_order  smallint           [not null, default: 1]
  max_per_order  smallint           [not null, default: 10]
  sale_start_at  timestamptz
  sale_end_at    timestamptz
  status         ticket_type_status [not null, default: 'DRAFT']
  sort_order     smallint           [not null, default: 0]
  created_at     timestamptz        [not null, default: `now()`]
  updated_at     timestamptz        [not null, default: `now()`]
  deleted_at     timestamptz

  indexes {
    (event_id, status)
  }
}

Table promo_codes {
  id                uuid              [pk, default: `gen_random_uuid()`]
  event_id          uuid              [not null, ref: > events.id]
  code              varchar(40)       [not null, note: 'เก็บตัวพิมพ์ใหญ่']
  discount_type     discount_type     [not null]
  discount_value    integer           [not null]
  max_discount_satang integer         [note: 'เพดานส่วนลดเมื่อเป็น PERCENTAGE']
  min_order_satang  integer           [not null, default: 0]
  max_redemptions   integer           [note: 'null = ไม่จำกัด']
  max_per_user      smallint          [not null, default: 1]
  redeemed_count    integer           [not null, default: 0]
  reserved_count    integer           [not null, default: 0]
  valid_from        timestamptz
  valid_until       timestamptz
  status            promo_code_status [not null, default: 'ACTIVE']
  created_at        timestamptz       [not null, default: `now()`]

  indexes {
    (event_id, code) [unique]
  }
}

Table promo_code_ticket_types {
  promo_code_id  uuid [not null, ref: > promo_codes.id]
  ticket_type_id uuid [not null, ref: > ticket_types.id]

  indexes {
    (promo_code_id, ticket_type_id) [pk]
  }
}

Table orders {
  id                     uuid          [pk, default: `gen_random_uuid()`]
  code                   varchar(24)   [unique, not null, note: 'เช่น ORD-2026-000123 สร้างจาก sequence']
  event_id               uuid          [not null, ref: > events.id]
  buyer_id               uuid          [not null, ref: > users.id]
  status                 order_status  [not null, default: 'PENDING_PAYMENT']
  source                 order_source  [not null, default: 'WEB']
  currency               currency_code [not null, default: 'THB']
  subtotal_satang        integer       [not null]
  discount_satang        integer       [not null, default: 0]
  fee_satang             integer       [not null, default: 0]
  total_satang           integer       [not null, note: 'CHECK total = subtotal - discount + fee']
  promo_code_id          uuid          [ref: > promo_codes.id]
  fee_bearer             fee_bearer    [not null, note: 'snapshot ตอนซื้อ']
  refund_policy_snapshot jsonb         [note: 'snapshot นโยบายคืนเงิน ณ เวลาซื้อ']
  buyer_name             varchar(150)  [not null]
  buyer_email            varchar(255)  [not null]
  buyer_phone            varchar(20)
  idempotency_key        varchar(80)   [unique, not null]
  utm                    jsonb
  expires_at             timestamptz   [not null, note: 'ค่าเริ่มต้น now() + 15 นาที']
  paid_at                timestamptz
  cancelled_at           timestamptz
  created_at             timestamptz   [not null, default: `now()`]
  updated_at             timestamptz   [not null, default: `now()`]

  indexes {
    (status, expires_at) [note: 'ใช้โดย Scheduler ปล่อยตั๋วที่หมดเวลา']
    (event_id, status)
    (buyer_id, created_at)
  }
}

Table order_items {
  id                uuid         [pk, default: `gen_random_uuid()`]
  order_id          uuid         [not null, ref: > orders.id]
  ticket_type_id    uuid         [not null, ref: > ticket_types.id]
  ticket_type_name  varchar(120) [not null, note: 'snapshot']
  unit_price_satang integer      [not null, note: 'snapshot']
  quantity          smallint     [not null, note: 'CHECK quantity > 0']
  line_total_satang integer      [not null, note: 'CHECK = unit_price_satang * quantity']

  indexes {
    order_id
    ticket_type_id
  }
}

Table tickets {
  id               uuid          [pk, default: `gen_random_uuid()`]
  order_item_id    uuid          [not null, ref: > order_items.id]
  event_id         uuid          [not null, ref: > events.id]
  ticket_type_id   uuid          [not null, ref: > ticket_types.id]
  owner_user_id    uuid          [ref: > users.id]
  holder_name      varchar(150)  [not null]
  holder_email     varchar(255)  [not null]
  code             varchar(40)   [unique, not null, note: 'ค่าสุ่ม ใช้ใน QR']
  qr_version       integer       [not null, default: 1, note: 'เพิ่มเมื่อโอนหรือออกใหม่ เพื่อให้ QR เดิมใช้ไม่ได้']
  status           ticket_status [not null, default: 'ISSUED']
  custom_answers   jsonb
  issued_at        timestamptz   [not null, default: `now()`]
  checked_in_at    timestamptz
  cancelled_at     timestamptz

  indexes {
    (event_id, status)
    order_item_id
    owner_user_id
    (event_id, holder_email)
  }
}

Table promo_redemptions {
  id             uuid                    [pk, default: `gen_random_uuid()`]
  promo_code_id  uuid                    [not null, ref: > promo_codes.id]
  order_id       uuid                    [not null, ref: > orders.id]
  user_id        uuid                    [not null, ref: > users.id]
  status         promo_redemption_status [not null, default: 'RESERVED']
  discount_satang integer                [not null]
  created_at     timestamptz             [not null, default: `now()`]

  indexes {
    (promo_code_id, order_id) [unique]
    (promo_code_id, user_id)
  }
}

// =====================================================================
// 4) PAYMENT & FINANCE
// =====================================================================

Table payments {
  id               uuid             [pk, default: `gen_random_uuid()`]
  order_id         uuid             [not null, ref: > orders.id]
  provider         payment_provider [not null]
  method           payment_method   [not null]
  status           payment_status   [not null, default: 'PENDING']
  amount_satang    integer          [not null]
  currency         currency_code    [not null, default: 'THB']
  provider_ref     varchar(120)     [note: 'รหัสอ้างอิงจาก Gateway']
  payment_url      text
  qr_payload       text
  failure_code     varchar(60)
  failure_message  text
  expires_at       timestamptz
  paid_at          timestamptz
  created_at       timestamptz      [not null, default: `now()`]
  updated_at       timestamptz      [not null, default: `now()`]

  indexes {
    (provider, provider_ref) [unique]
    (order_id, status)
  }
}

Table payment_webhook_events {
  id                uuid             [pk, default: `gen_random_uuid()`]
  provider          payment_provider [not null]
  provider_event_id varchar(120)     [not null]
  event_type        varchar(80)      [not null]
  payload           jsonb            [not null]
  signature_valid   boolean          [not null]
  processed_at      timestamptz
  processing_error  text
  received_at       timestamptz      [not null, default: `now()`]

  indexes {
    (provider, provider_event_id) [unique, note: 'กันประมวลผล Webhook ซ้ำ']
  }
}

Table refunds {
  id              uuid             [pk, default: `gen_random_uuid()`]
  order_id        uuid             [not null, ref: > orders.id]
  payment_id      uuid             [not null, ref: > payments.id]
  status          refund_status    [not null, default: 'REQUESTED']
  reason          refund_reason    [not null]
  initiated_by    refund_initiator [not null]
  requested_by    uuid             [ref: > users.id]
  amount_satang   integer          [not null, note: 'CHECK > 0']
  currency        currency_code    [not null, default: 'THB']
  provider_ref    varchar(120)
  note            text
  processed_at    timestamptz
  created_at      timestamptz      [not null, default: `now()`]
  updated_at      timestamptz      [not null, default: `now()`]

  indexes {
    order_id
    (status, created_at)
  }
}

Table refund_tickets {
  refund_id uuid [not null, ref: > refunds.id]
  ticket_id uuid [not null, ref: > tickets.id]

  indexes {
    (refund_id, ticket_id) [pk]
  }
}

Table payouts {
  id                   uuid          [pk, default: `gen_random_uuid()`]
  organization_id      uuid          [not null, ref: > organizations.id]
  event_id             uuid          [not null, ref: > events.id]
  bank_account_id      uuid          [ref: > organization_bank_accounts.id]
  status               payout_status [not null, default: 'PENDING']
  gross_satang         bigint        [not null]
  refund_satang        bigint        [not null, default: 0]
  platform_fee_satang  bigint        [not null, default: 0]
  gateway_fee_satang   bigint        [not null, default: 0]
  net_satang           bigint        [not null, note: 'CHECK net = gross - refund - platform_fee - gateway_fee']
  currency             currency_code [not null, default: 'THB']
  scheduled_for        date          [not null, note: 'วันจบงาน + 7 วัน']
  approved_by          uuid          [ref: > users.id]
  hold_reason          text
  provider_ref         varchar(120)
  paid_at              timestamptz
  created_at           timestamptz   [not null, default: `now()`]
  updated_at           timestamptz   [not null, default: `now()`]

  indexes {
    (status, scheduled_for)
    (organization_id, event_id)
  }
}

Table ledger_entries {
  id              uuid              [pk, default: `gen_random_uuid()`]
  organization_id uuid              [ref: > organizations.id]
  event_id        uuid              [ref: > events.id]
  order_id        uuid              [ref: > orders.id]
  payment_id      uuid              [ref: > payments.id]
  refund_id       uuid              [ref: > refunds.id]
  payout_id       uuid              [ref: > payouts.id]
  type            ledger_entry_type [not null]
  amount_satang   bigint            [not null, note: 'มีเครื่องหมาย: รายรับ +, รายจ่าย -']
  currency        currency_code     [not null, default: 'THB']
  description     varchar(200)
  created_at      timestamptz       [not null, default: `now()`, note: 'เพิ่มได้อย่างเดียว ห้ามแก้ไข/ลบ']

  indexes {
    (event_id, type)
    order_id
  }
}

// =====================================================================
// 5) ON-SITE
// =====================================================================

Table check_ins {
  id          uuid             [pk, default: `gen_random_uuid()`]
  ticket_id   uuid             [ref: > tickets.id, note: 'null เมื่อสแกน QR ที่ไม่มีอยู่จริง']
  event_id    uuid             [not null, ref: > events.id]
  session_id  uuid             [ref: > event_sessions.id, note: 'null = เช็คอินเข้างานหลัก']
  scanned_by  uuid             [not null, ref: > users.id]
  method      check_in_method  [not null]
  result      check_in_result  [not null]
  client_uuid uuid             [unique, note: 'ID ที่แอปสร้าง ใช้กันบันทึกซ้ำจากการซิงค์ออฟไลน์']
  device_id   varchar(80)
  note        varchar(200)
  scanned_at  timestamptz      [not null, default: `now()`]

  indexes {
    (event_id, scanned_at)
    (ticket_id, result)
  }
}

// =====================================================================
// 6) NOTIFICATION
// =====================================================================

Table notification_templates {
  id        uuid                 [pk, default: `gen_random_uuid()`]
  type      notification_type    [not null]
  channel   notification_channel [not null]
  locale    varchar(5)           [not null, default: 'th']
  subject   varchar(200)
  body      text                 [not null, note: 'รองรับตัวแปร {{event.title}} ฯลฯ']
  is_active boolean              [not null, default: true]
  updated_at timestamptz         [not null, default: `now()`]

  indexes {
    (type, channel, locale) [unique]
  }
}

Table notifications {
  id                  uuid                 [pk, default: `gen_random_uuid()`]
  user_id             uuid                 [ref: > users.id]
  event_id            uuid                 [ref: > events.id]
  type                notification_type    [not null]
  channel             notification_channel [not null]
  status              notification_status  [not null, default: 'QUEUED']
  to_address          varchar(255)         [not null]
  subject             varchar(200)
  body                text
  payload             jsonb
  attempts            smallint             [not null, default: 0, note: 'retry สูงสุด 5 ครั้ง']
  next_attempt_at     timestamptz
  provider_message_id varchar(120)
  error               text
  sent_at             timestamptz
  created_at          timestamptz          [not null, default: `now()`]

  indexes {
    (status, next_attempt_at) [note: 'ใช้โดยตัวส่งข้อความ']
    (event_id, type)
    user_id
  }
}

// =====================================================================
// 7) ADMIN & SYSTEM
// =====================================================================

Table audit_logs {
  id          uuid              [pk, default: `gen_random_uuid()`]
  actor_id    uuid              [ref: > users.id]
  action      audit_action      [not null]
  target_type audit_target_type [not null]
  target_id   uuid
  before_data jsonb
  after_data  jsonb
  ip_address  inet
  user_agent  varchar(300)
  created_at  timestamptz       [not null, default: `now()`, note: 'เพิ่มได้อย่างเดียว ห้ามแก้ไข/ลบ']

  indexes {
    (target_type, target_id, created_at)
    (actor_id, created_at)
  }
}

Table system_settings {
  key        varchar(80) [pk]
  value      jsonb       [not null]
  updated_by uuid        [ref: > users.id]
  updated_at timestamptz [not null, default: `now()`]
}

// =====================================================================
// เฟส V1.1 — เพิ่มด้วย Migration ถัดไป (V2__...)
// =====================================================================

Table waitlist_entries {
  id                 uuid            [pk, default: `gen_random_uuid()`]
  event_id           uuid            [not null, ref: > events.id]
  ticket_type_id     uuid            [not null, ref: > ticket_types.id]
  user_id            uuid            [not null, ref: > users.id]
  quantity           smallint        [not null, default: 1]
  status             waitlist_status [not null, default: 'WAITING']
  offered_at         timestamptz
  offer_expires_at   timestamptz
  converted_order_id uuid            [ref: > orders.id]
  created_at         timestamptz     [not null, default: `now()`]

  indexes {
    (ticket_type_id, status, created_at) [note: 'เรียงคิว FIFO']
    (ticket_type_id, user_id) [note: 'unique เฉพาะสถานะ WAITING/OFFERED (partial index)']
  }
}

Table ticket_transfers {
  id            uuid            [pk, default: `gen_random_uuid()`]
  ticket_id     uuid            [not null, ref: > tickets.id]
  from_user_id  uuid            [not null, ref: > users.id]
  to_email      varchar(255)    [not null]
  to_user_id    uuid            [ref: > users.id]
  new_ticket_id uuid            [ref: > tickets.id]
  token_hash    varchar(128)    [unique, not null]
  status        transfer_status [not null, default: 'PENDING']
  expires_at    timestamptz     [not null, note: '48 ชั่วโมง']
  responded_at  timestamptz
  created_at    timestamptz     [not null, default: `now()`]

  indexes {
    ticket_id
  }
}

Table event_invitations {
  id                  uuid              [pk, default: `gen_random_uuid()`]
  event_id            uuid              [not null, ref: > events.id]
  ticket_type_id      uuid              [ref: > ticket_types.id]
  email               varchar(255)      [not null]
  guest_name          varchar(150)
  token_hash          varchar(128)      [unique, not null]
  status              invitation_status [not null, default: 'SENT']
  plus_ones_allowed   smallint          [not null, default: 0]
  plus_ones_confirmed smallint          [not null, default: 0]
  expires_at          timestamptz
  responded_at        timestamptz
  created_at          timestamptz       [not null, default: `now()`]

  indexes {
    (event_id, email) [unique]
  }
}

Table session_enrollments {
  id         uuid              [pk, default: `gen_random_uuid()`]
  session_id uuid              [not null, ref: > event_sessions.id]
  ticket_id  uuid              [not null, ref: > tickets.id]
  status     enrollment_status [not null, default: 'ENROLLED']
  created_at timestamptz       [not null, default: `now()`]

  indexes {
    (session_id, ticket_id) [unique]
  }
}

Table announcements {
  id              uuid                 [pk, default: `gen_random_uuid()`]
  event_id        uuid                 [not null, ref: > events.id]
  created_by      uuid                 [not null, ref: > users.id]
  ticket_type_id  uuid                 [ref: > ticket_types.id, note: 'ใช้เมื่อ segment = BY_TICKET_TYPE']
  segment         announcement_segment [not null]
  channels        notification_channel[] [not null]
  subject         varchar(200)
  body            text                 [not null]
  is_marketing    boolean              [not null, default: false, note: 'true = ต้องเคารพ marketing_opt_in']
  status          announcement_status  [not null, default: 'DRAFT']
  scheduled_at    timestamptz
  sent_at         timestamptz
  recipient_count integer
  created_at      timestamptz          [not null, default: `now()`]

  indexes {
    (event_id, status)
  }
}
```

### ข้อกำหนดที่ DBML เขียนไม่ได้ ต้องใส่ใน `V1__init_schema.sql`

| หัวข้อ | สิ่งที่ต้องทำ |
|---|---|
| Extension | `CREATE EXTENSION IF NOT EXISTS citext, btree_gist, pg_trgm;` ใช้ `citext` กับ `users.email` |
| `updated_at` | ตั้งใน Java ด้วย `@LastModifiedDate` (เปิด `@EnableJpaAuditing` ตอนสร้าง entity ตัวแรก) ไม่ใช้ Trigger ใน DB (V1 สร้างไว้ และ `V3__remove_plpgsql_business_logic.sql` ถอดออก) |
| CHECK | `events.end_at > start_at`, `events.capacity > 0`, `event_sessions.end_at > start_at`, `ticket_types.price_satang >= 0` และ `FREE` ต้องเป็น 0, `ticket_types.sold_count + reserved_count <= quota`, `orders.total_satang = subtotal_satang - discount_satang + fee_satang`, `order_items.line_total_satang = unit_price_satang * quantity`, `payouts.net_satang = gross - refund - platform_fee - gateway_fee`, `promo_codes.code = upper(code)` |
| Partial Unique Index | `check_ins(ticket_id)` เมื่อ `result = 'SUCCESS' AND session_id IS NULL`, `check_ins(ticket_id, session_id)` เมื่อ `result = 'SUCCESS' AND session_id IS NOT NULL`, `organization_bank_accounts(organization_id)` เมื่อ `is_default`, `waitlist_entries(ticket_type_id, user_id)` เมื่อสถานะเป็น `WAITING` หรือ `OFFERED` |
| Exclusion Constraint | ห้ามห้องเดียวกันในงานเดียวกันมีเวลาซ้อนกัน: `EXCLUDE USING gist (event_id WITH =, room WITH =, tstzrange(start_at, end_at) WITH &&) WHERE (room IS NOT NULL AND status <> 'CANCELLED')` |
| Sequence | `order_code_seq` สำหรับสร้าง `orders.code` เช่น `ORD-2026-000123` |
| จองโควตาแบบ atomic | `@Modifying @Query` ใน repository ของ `ticket_types` ใช้ `UPDATE ... SET reserved_count = reserved_count + :qty WHERE id = :id AND status = 'ON_SALE' AND sold_count + reserved_count + :qty <= quota` แล้วตรวจจำนวนแถวที่ถูกแก้ (0 คือตั๋วไม่พอ) ควบคู่กับ query ยืนยัน (reserved → sold) และปล่อย ไม่ใช้ฟังก์ชันใน DB (V1 สร้างไว้ และ V3 ถอดออก) |
| ตารางเพิ่มได้อย่างเดียว | `audit_logs` และ `ledger_entries` ใส่ Trigger ปฏิเสธ `UPDATE` และ `DELETE` (`reject_modification()` เป็น PL/pgSQL เพียงตัวเดียวที่คงไว้ เพื่อกันการแก้ข้อมูลการเงินและ audit แม้มีคนรัน SQL ตรง) |
| ค้นหางาน | `GIN` index บน `events.title` ด้วย `pg_trgm` และ index `events(status, start_at)` สำหรับหน้ารายการ |
| ตารางข้อมูลเริ่มต้น | `event_categories`, `notification_templates` (ภาษา `th`), `system_settings` (เช่น เวลาหมดอายุ Order 15 นาที, ค่าธรรมเนียมเริ่มต้น) ใส่ใน `V1.1__seed_data.sql` |
| ตารางที่ยังไม่อยู่ใน V1 | เฟส V2: สปอนเซอร์/บูธ, กะเจ้าหน้าที่, จองสถานที่, งบประมาณ, ใบประกาศนียบัตร, แบบประเมิน เพิ่มด้วย Migration ในภายหลัง |

---

## 6. Commands Reference for Developers / Agents

### Run with Docker Compose
```bash
# Start Database & Backend Services
docker-compose up -d --build

# View Container Logs
docker-compose logs -f backend

# Stop All Services
docker-compose down -v
```