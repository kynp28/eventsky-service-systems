# Eventsky — REST API Design (v1)

ออกแบบจาก Sequence Diagram ใน `event-management-sequence-diagrams.md` และ `event-management-full-design.md` ให้ตรงกับโมดูลใน `setup-project-backend.md` (หัวข้อ 2) และตารางในหัวข้อ 5

* คอลัมน์ **Diagram** อ้างอิงแผนภาพ (เช่น `F5` = ไฟล์แรก §5, `D4.3` = full-design §4.3)
* คอลัมน์ **Phase**: `MVP`, `1.1` (V1.1), `2` (V2)
* คอลัมน์ **สิทธิ์**: `Public`, `Auth` (ล็อกอินแล้ว), `Owner` (เจ้าของข้อมูล), `ORG:STAFF`, `ORG:MANAGER`, `ORG:OWNER`, `ORG:FINANCE` (บทบาทใน Organization ของงานนั้น), `ADMIN`

---

## 1. ข้อกำหนดทั่วไป

| หัวข้อ | กำหนด |
|---|---|
| Base URL | `/api/v1` |
| รูปแบบข้อมูล | JSON (`application/json; charset=utf-8`), ไฟล์อัปโหลดใช้ `multipart/form-data` |
| ยืนยันตัวตน | `Authorization: Bearer <accessToken>` (JWT อายุ 15 นาที), Refresh Token แบบ rotation อายุ 7 วัน |
| ชื่อฟิลด์ | `camelCase` |
| เวลา | ISO 8601 UTC เช่น `2026-12-01T09:30:00Z`, งานมี `timezone` แยกสำหรับแสดงผล |
| เงิน | จำนวนเต็มหน่วย **สตางค์** ชื่อลงท้าย `Satang` พร้อม `currency` เช่น `"totalSatang": 150000` คือ 1,500 บาท |
| รหัสอ้างอิง | UUID สำหรับ `id`, ส่วน `code` เป็นรหัสอ่านง่าย เช่น `ORD-2026-000123` |
| ID ของงาน | path ใช้ `{eventId}` (UUID) ได้ และหน้า Public ใช้ `slug` ได้ที่ `GET /events/{idOrSlug}` |
| Idempotency | `POST` ที่สร้างเงินหรือตั๋ว (`/orders`, `/orders/{id}/payments`, `/orders/{id}/refunds`) ต้องส่ง `Idempotency-Key` (UUID) ส่งซ้ำด้วยคีย์เดิมได้ผลลัพธ์เดิม |
| Pagination | `?page=1&size=20&sort=startAt,asc` (size สูงสุด 100) |
| Rate limit | Public search 60 ครั้ง/นาที/IP, Auth endpoints 10 ครั้ง/นาที/IP, ที่เหลือ 300 ครั้ง/นาที/ผู้ใช้ เกินแล้วตอบ `429` พร้อม `Retry-After` |
| Soft delete | `DELETE` ของงาน/ประเภทตั๋วเป็นการซ่อน (`deleted_at`) ไม่ลบจริงเมื่อมีคำสั่งซื้อแล้ว |

### 1.1 โครงสร้าง Response

รูปแบบแบนแบบเดียวกับโปรเจกต์ Homglai (ตรงกับ `common/response` และ `common/exception`): `message` และ `code` มีเฉพาะที่จำเป็น field ที่เป็น `null` จะไม่ถูกส่ง

สำเร็จ:

```json
{ "success": true, "message": "OK", "data": { } }
```

สำเร็จแบบแบ่งหน้า (`page` เริ่มที่ 1):

```json
{ "success": true, "message": "OK",
  "data": { "items": [ ], "page": 1, "size": 20, "total": 134, "totalPages": 7 } }
```

ผิดพลาด (ถ้าหลาย field ผิด รวมไว้ใน `message` คั่นด้วย `;` เช่น `size: must be between 1 and 100; sort: unsupported sort field: password`):

```json
{ "success": false, "message": "ตั๋วประเภทนี้หมดแล้ว", "code": "TICKET_SOLD_OUT" }
```

Trace id อยู่ใน header `X-Trace-Id` และ log ไม่อยู่ใน body

### 1.2 รหัสสถานะ HTTP

| Status | ใช้เมื่อ |
|---|---|
| 200 / 201 / 202 / 204 | สำเร็จ / สร้างแล้ว / รับเข้าคิวแล้ว (ส่งประกาศ, Export) / ไม่มีเนื้อหา |
| 400 | ข้อมูลไม่ผ่าน Validation |
| 401 | ไม่มีหรือ Token หมดอายุ |
| 403 | ไม่มีสิทธิ์ หรือบัญชีถูกระงับ |
| 404 | ไม่พบข้อมูล (ซ่อนการมีอยู่ของข้อมูลคนอื่นด้วย 404) |
| 409 | ขัดแย้งกับสถานะปัจจุบัน เช่น ตั๋วหมด, เช็คอินซ้ำ, เวลาซ้อนกัน |
| 422 | ผ่านรูปแบบแต่ผิดกฎธุรกิจ เช่น เกินกำหนดคืนเงิน, โค้ดหมดอายุ |
| 429 | เกิน Rate limit |

### 1.3 รหัสข้อผิดพลาด (`code`)

| โมดูล | รหัส |
|---|---|
| auth | `EMAIL_ALREADY_EXISTS`, `INVALID_CREDENTIALS`, `ACCOUNT_LOCKED`, `ACCOUNT_SUSPENDED`, `EMAIL_NOT_VERIFIED`, `TOKEN_INVALID_OR_EXPIRED`, `REFRESH_TOKEN_REUSED` |
| event | `EVENT_NOT_FOUND`, `EVENT_INVALID_STATE`, `EVENT_INCOMPLETE` (ส่งอนุมัติไม่ได้), `CAPACITY_BELOW_SOLD`, `SESSION_TIME_CONFLICT`, `SESSION_OUT_OF_EVENT_RANGE` |
| ticketing | `TICKET_SOLD_OUT`, `TICKET_SALE_NOT_OPEN`, `TICKET_SALE_ENDED`, `QUANTITY_LIMIT_EXCEEDED`, `ORDER_EXPIRED`, `ORDER_INVALID_STATE`, `PROMO_INVALID`, `PROMO_EXPIRED`, `PROMO_EXHAUSTED`, `PROMO_NOT_APPLICABLE` |
| payment | `PAYMENT_FAILED`, `PAYMENT_ALREADY_PAID`, `REFUND_WINDOW_CLOSED`, `REFUND_AMOUNT_EXCEEDED`, `TICKET_ALREADY_CHECKED_IN`, `WEBHOOK_SIGNATURE_INVALID` |
| checkin | `QR_INVALID`, `TICKET_NOT_VALID`, `WRONG_EVENT`, `ALREADY_CHECKED_IN`, `OUTSIDE_CHECKIN_WINDOW` |
| ทั่วไป | `VALIDATION_ERROR`, `FORBIDDEN`, `NOT_FOUND`, `IDEMPOTENCY_KEY_REUSED_WITH_DIFFERENT_BODY`, `RATE_LIMITED` |

---

## 2. Auth — `modules/auth`

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| POST | `/auth/register` | Public | สมัครสมาชิก ส่งอีเมลยืนยัน | F2 | MVP |
| POST | `/auth/verify-email` | Public | ยืนยันอีเมลด้วย token | F2 | MVP |
| POST | `/auth/resend-verification` | Public | ส่งอีเมลยืนยันซ้ำ (จำกัด 3 ครั้ง/ชม.) | F2 | MVP |
| POST | `/auth/login` | Public | ล็อกอิน ได้ Access + Refresh Token | F2 | MVP |
| POST | `/auth/refresh` | Public | แลก Refresh Token (rotation) | F2 | MVP |
| POST | `/auth/logout` | Auth | เพิกถอน Refresh Token ของ session นี้ | F2 | MVP |
| POST | `/auth/forgot-password` | Public | ขอรีเซ็ตรหัสผ่าน ตอบ 200 เสมอ | D4.1 | MVP |
| POST | `/auth/reset-password` | Public | ตั้งรหัสผ่านใหม่ เพิกถอน Token ทั้งหมด | D4.1 | MVP |
| POST | `/auth/oauth/{provider}` | Public | ล็อกอินด้วย Google / LINE | — | 1.1 |

```http
POST /api/v1/auth/register
{ "email": "somchai@example.com", "password": "Passw0rd!", "fullName": "สมชาย ใจดี",
  "phone": "0812345678", "pdpaConsent": true, "marketingOptIn": false }
→ 201 { "success": true, "data": { "userId": "…", "status": "PENDING_VERIFICATION" } }
```

```http
POST /api/v1/auth/login
{ "email": "somchai@example.com", "password": "Passw0rd!" }
→ 200 { "data": { "accessToken": "…", "refreshToken": "…", "expiresIn": 900,
                  "user": { "id": "…", "fullName": "สมชาย ใจดี", "systemRole": "USER" } } }
→ 401 INVALID_CREDENTIALS | 403 EMAIL_NOT_VERIFIED | 403 ACCOUNT_LOCKED (ผิด 5 ครั้งล็อก 15 นาที)
```

---

## 3. User — `modules/user`

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| GET | `/me` | Auth | ข้อมูลโปรไฟล์ และรายการ Organization ที่สังกัด | D4.1 | MVP |
| PATCH | `/me` | Auth | แก้ไขชื่อ เบอร์ รูป (เปลี่ยนอีเมลจะส่งยืนยันไปอีเมลใหม่) | D4.1 | MVP |
| POST | `/me/change-password` | Auth | เปลี่ยนรหัสผ่าน | D4.1 | MVP |
| GET | `/me/orders` | Auth | ประวัติคำสั่งซื้อของฉัน | F5 | MVP |
| GET | `/me/tickets` | Auth | ตั๋วของฉัน (กรองด้วย `status`, `upcoming=true`) | F5 | MVP |
| PATCH | `/me/notification-preferences` | Auth | ตั้งค่ารับข้อความการตลาด | D4.10 | 1.1 |
| POST | `/me/deletion-request` | Auth | ขอลบบัญชี (PDPA) | — | 1.1 |
| GET | `/unsubscribe?token=` | Public | ยกเลิกรับข้อความการตลาดจากลิงก์ในอีเมล | D4.10 | 1.1 |

---

## 4. Organization — `modules/organization`

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| POST | `/organizations` | Auth | สร้าง Organization (ผู้สร้างเป็น OWNER) | F3 | MVP |
| GET | `/organizations` | Auth | Organization ที่ฉันสังกัด | F3 | MVP |
| GET | `/organizations/{orgId}` | ORG:STAFF | รายละเอียด | F3 | MVP |
| PATCH | `/organizations/{orgId}` | ORG:OWNER | แก้ไขข้อมูล | F3 | MVP |
| GET | `/organizations/{orgId}/members` | ORG:MANAGER | รายชื่อทีมงาน | D4.2 | MVP |
| POST | `/organizations/{orgId}/invitations` | ORG:OWNER | เชิญทีมงานทางอีเมล `{email, role}` | D4.2 | MVP |
| GET | `/organizations/{orgId}/invitations` | ORG:OWNER | คำเชิญที่ค้างอยู่ | D4.2 | MVP |
| DELETE | `/organizations/{orgId}/invitations/{id}` | ORG:OWNER | เพิกถอนคำเชิญ | D4.2 | MVP |
| POST | `/org-invitations/{token}/accept` | Auth | รับคำเชิญ | D4.2 | MVP |
| PATCH | `/organizations/{orgId}/members/{memberId}` | ORG:OWNER | เปลี่ยนบทบาท | D4.2 | MVP |
| DELETE | `/organizations/{orgId}/members/{memberId}` | ORG:OWNER | นำออกจากทีม | D4.2 | MVP |
| GET | `/organizations/{orgId}/bank-accounts` | ORG:FINANCE | บัญชีรับเงิน (แสดง 4 ตัวท้าย) | D4.16 | MVP |
| POST | `/organizations/{orgId}/bank-accounts` | ORG:OWNER | เพิ่มบัญชีรับเงิน | D4.16 | MVP |
| DELETE | `/organizations/{orgId}/bank-accounts/{id}` | ORG:OWNER | ลบบัญชี | D4.16 | MVP |

---

## 5. Event — `modules/event`

### 5.1 ผู้เข้าร่วม (Public)

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| GET | `/events` | Public | ค้นหางาน `?q=&categoryId=&from=&to=&province=&format=&free=true&page=` เฉพาะ `PUBLISHED` + `PUBLIC` | F4 | MVP |
| GET | `/events/{idOrSlug}` | Public* | รายละเอียดงาน (*`UNLISTED` ต้องรู้ลิงก์, `PRIVATE` ต้องมีคำเชิญ) | F4 | MVP |
| GET | `/events/{eventId}/sessions` | Public | ตารางกิจกรรมพร้อมวิทยากร | F4 | MVP |
| GET | `/events/{eventId}/ticket-types` | Public | ประเภทตั๋วที่เปิดขาย พร้อมจำนวนคงเหลือ (`available = quota - sold - reserved`) | F4 | MVP |
| GET | `/categories` | Public | หมวดหมู่งาน | F4 | MVP |

### 5.2 ผู้จัดงาน

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| POST | `/events` | ORG:MANAGER | สร้างงาน (สถานะ `DRAFT`) body มี `organizationId` | F3 | MVP |
| GET | `/organizations/{orgId}/events` | ORG:STAFF | งานขององค์กร `?status=` | F3 | MVP |
| GET | `/events/{eventId}/manage` | ORG:STAFF | รายละเอียดงานมุมมองผู้จัด (ทุกสถานะ) | F3 | MVP |
| PATCH | `/events/{eventId}` | ORG:MANAGER | แก้ไขข้อมูล (กฎหลังเผยแพร่ดูหัวข้อ 5.4) | F3 | MVP |
| DELETE | `/events/{eventId}` | ORG:OWNER | ลบงานที่ยังเป็น `DRAFT` และไม่มีคำสั่งซื้อ | F3 | MVP |
| POST | `/events/{eventId}/cover` | ORG:MANAGER | อัปโหลดรูปปก (`multipart`) | F3 | MVP |
| POST | `/events/{eventId}/submit` | ORG:MANAGER | ส่งขออนุมัติ (`DRAFT`/`REJECTED` → `PENDING_APPROVAL`) | F3 | MVP |
| POST | `/events/{eventId}/publish` | ORG:MANAGER | เผยแพร่งานที่ `APPROVED` | F3 | MVP |
| POST | `/events/{eventId}/cancel` | ORG:OWNER | ยกเลิกงาน `{reason}` เริ่มคืนเงินทุก Order | F11 | MVP |
| PATCH | `/events/{eventId}/schedule` | ORG:MANAGER | เลื่อนวัน/สถานที่ `{startAt,endAt,venue…,reason}` แจ้งผู้ลงทะเบียน | D4.9 | 1.1 |
| GET | `/events/{eventId}/change-logs` | ORG:MANAGER | ประวัติการเปลี่ยนแปลงสำคัญ | D4.9 | 1.1 |
| GET | `/events/{eventId}/cancellation-status` | ORG:OWNER | ความคืบหน้าคืนเงินหลังยกเลิกงาน | F11 | MVP |

### 5.3 Agenda และวิทยากร

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| GET | `/organizations/{orgId}/speakers` | ORG:STAFF | รายการวิทยากร | F7 | MVP |
| POST | `/organizations/{orgId}/speakers` | ORG:MANAGER | เพิ่มวิทยากร | F7 | MVP |
| PUT | `/speakers/{speakerId}` | ORG:MANAGER | แก้ไข | F7 | MVP |
| DELETE | `/speakers/{speakerId}` | ORG:MANAGER | ลบ (ไม่ได้ถ้าผูกกับเซสชัน) | F7 | MVP |
| POST | `/events/{eventId}/sessions` | ORG:MANAGER | เพิ่มช่วงกิจกรรม ตอบ `409 SESSION_TIME_CONFLICT` เมื่อห้องหรือวิทยากรซ้อนเวลา | F7 | MVP |
| PUT | `/events/{eventId}/sessions/{sessionId}` | ORG:MANAGER | แก้ไข (หลังเปิดขายจะแจ้งผู้ลงทะเบียน) | F7 | MVP |
| DELETE | `/events/{eventId}/sessions/{sessionId}` | ORG:MANAGER | ยกเลิกช่วงกิจกรรม | F7 | MVP |
| PUT | `/sessions/{sessionId}/speakers` | ORG:MANAGER | กำหนดวิทยากรและบทบาทของเซสชัน | F7 | MVP |
| POST | `/tickets/{ticketId}/sessions/{sessionId}/enroll` | Owner | ลงทะเบียนเซสชันย่อย | D4.7 | 1.1 |
| DELETE | `/tickets/{ticketId}/sessions/{sessionId}/enroll` | Owner | ยกเลิกการลงทะเบียนเซสชัน | D4.7 | 1.1 |

### 5.4 กฎการแก้ไขงานหลังเผยแพร่

* `capacity` ต่ำกว่าจำนวนที่ขายแล้ว → `422 CAPACITY_BELOW_SOLD`
* เปลี่ยนวันหรือสถานที่ต้องใช้ `PATCH /events/{id}/schedule` ไม่ใช่ `PATCH /events/{id}`
* ผลรวมโควตาตั๋วต้องไม่เกิน `capacity`
* `submit` ต้องมีตั๋วอย่างน้อย 1 ประเภท รูปปก และบัญชีรับเงิน (ถ้ามีตั๋วเสียเงิน) ไม่ครบตอบ `422 EVENT_INCOMPLETE` พร้อมรายการที่ขาด

```http
POST /api/v1/events
{ "organizationId": "…", "title": "Bangkok Tech Summit 2026", "type": "CONFERENCE",
  "format": "ONSITE", "visibility": "PUBLIC",
  "startAt": "2026-03-14T02:00:00Z", "endAt": "2026-03-14T10:00:00Z", "timezone": "Asia/Bangkok",
  "capacity": 800, "locationName": "ไบเทค บางนา", "categoryId": "…",
  "feeBearer": "ATTENDEE",
  "refundPolicy": [ {"daysBefore":7,"percent":100}, {"daysBefore":3,"percent":50}, {"daysBefore":0,"percent":0} ] }
→ 201 { "data": { "id": "…", "slug": "bangkok-tech-summit-2026", "status": "DRAFT" } }
```

---

## 6. Ticketing — `modules/ticketing`

### 6.1 ประเภทตั๋วและโค้ดส่วนลด (ผู้จัด)

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| GET | `/events/{eventId}/manage/ticket-types` | ORG:STAFF | ทุกประเภท พร้อมยอดขาย/จอง | F3 | MVP |
| POST | `/events/{eventId}/ticket-types` | ORG:MANAGER | เพิ่มประเภทตั๋ว | F3 | MVP |
| PATCH | `/ticket-types/{id}` | ORG:MANAGER | แก้ไข (ห้ามเปลี่ยนราคาถ้าขายแล้ว ให้สร้างประเภทใหม่) | F3 | MVP |
| POST | `/ticket-types/{id}/pause` | ORG:MANAGER | หยุดขายชั่วคราว | F3 | MVP |
| POST | `/ticket-types/{id}/resume` | ORG:MANAGER | เปิดขายต่อ | F3 | MVP |
| DELETE | `/ticket-types/{id}` | ORG:MANAGER | ซ่อน (ลบจริงได้เมื่อยังไม่เคยขาย) | F3 | MVP |
| GET | `/events/{eventId}/promo-codes` | ORG:MANAGER | รายการโค้ด | D4.3 | MVP |
| POST | `/events/{eventId}/promo-codes` | ORG:MANAGER | สร้างโค้ด | D4.3 | MVP |
| PATCH | `/promo-codes/{id}` | ORG:MANAGER | แก้ไข/หยุดใช้งาน | D4.3 | MVP |

### 6.2 คำสั่งซื้อ (ผู้เข้าร่วม)

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| POST | `/orders` | Auth | สร้างคำสั่งซื้อและจองตั๋ว 15 นาที (`Idempotency-Key`) | F5 | MVP |
| GET | `/orders/{orderId}` | Owner | รายละเอียดและสถานะ (ใช้ poll หลังชำระเงิน) | F5 | MVP |
| POST | `/orders/{orderId}/apply-promo` | Owner | ใช้โค้ดส่วนลด `{code}` | D4.3 | MVP |
| DELETE | `/orders/{orderId}/promo` | Owner | ถอนโค้ดส่วนลด | D4.3 | MVP |
| POST | `/orders/{orderId}/cancel` | Owner | ยกเลิกคำสั่งซื้อที่ยังไม่ชำระ (ปล่อยตั๋วคืน) | F5 | MVP |
| GET | `/orders/{orderId}/tickets` | Owner | ตั๋ว QR ของคำสั่งซื้อที่ชำระแล้ว | F5 | MVP |
| GET | `/events/{eventId}/orders` | ORG:FINANCE | คำสั่งซื้อของงาน `?status=&q=` | F10 | MVP |

```http
POST /api/v1/orders          Idempotency-Key: 6b1f…
{ "eventId": "…",
  "items": [ { "ticketTypeId": "…", "quantity": 2,
               "holders": [ {"name":"สมชาย ใจดี","email":"somchai@example.com"},
                            {"name":"สมหญิง ใจดี","email":"somying@example.com"} ] } ],
  "promoCode": "EARLY10",
  "buyer": { "name": "สมชาย ใจดี", "email": "somchai@example.com", "phone": "0812345678" } }

→ 201 { "data": {
    "id": "…", "code": "ORD-2026-000123", "status": "PENDING_PAYMENT",
    "expiresAt": "2026-03-01T10:15:00Z", "currency": "THB",
    "subtotalSatang": 300000, "discountSatang": 30000, "feeSatang": 8100, "totalSatang": 278100,
    "items": [ { "ticketTypeName": "Early Bird", "unitPriceSatang": 150000, "quantity": 2 } ] } }
→ 409 TICKET_SOLD_OUT   { "details": [ { "ticketTypeId": "…", "available": 1 } ] }
→ 422 TICKET_SALE_NOT_OPEN | QUANTITY_LIMIT_EXCEEDED | PROMO_INVALID
```

**ตั๋วฟรี:** ถ้า `totalSatang = 0` สถานะคำสั่งซื้อเป็น `PAID` ทันทีในคำตอบ และออกตั๋วให้เลย ไม่ต้องเรียก API ชำระเงิน

**การจองโควตา:** ทำใน Transaction เดียวด้วย `UPDATE ticket_types SET reserved_count = reserved_count + :qty WHERE id = :id AND status = 'ON_SALE' AND sold_count + reserved_count + :qty <= quota` ไม่ใช้การอ่านแล้วบวกในโค้ด

### 6.3 ตั๋ว

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| GET | `/tickets/{ticketId}` | Owner | รายละเอียดตั๋ว | F5 | MVP |
| GET | `/tickets/{ticketId}/qr` | Owner | ภาพ QR (PNG) และ `qrToken` | F5, F8 | MVP |
| PATCH | `/tickets/{ticketId}/holder` | Owner | แก้ชื่อผู้ถือตั๋ว (ก่อนเช็คอิน) | F5 | MVP |
| POST | `/tickets/{ticketId}/transfer` | Owner | เริ่มโอนตั๋ว `{toEmail}` | D4.6 | 1.1 |
| POST | `/transfers/{token}/accept` | Auth | ผู้รับยอมรับ ออกตั๋วใหม่ QR ใหม่ | D4.6 | 1.1 |
| POST | `/transfers/{token}/decline` | Auth | ผู้รับปฏิเสธ | D4.6 | 1.1 |
| DELETE | `/transfers/{id}` | Owner | ผู้ส่งยกเลิกคำขอโอน | D4.6 | 1.1 |

### 6.4 Waitlist และคำเชิญ (เฟส 1.1)

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| POST | `/events/{eventId}/waitlist` | Auth | เข้าคิวรอ `{ticketTypeId, quantity}` ตอบลำดับคิว | D4.5 | 1.1 |
| GET | `/me/waitlist` | Auth | คิวที่ฉันรออยู่ | D4.5 | 1.1 |
| DELETE | `/waitlist/{id}` | Owner | ออกจากคิว | D4.5 | 1.1 |
| POST | `/waitlist/{id}/claim` | Owner | ใช้สิทธิ์ซื้อภายในเวลาที่ได้รับ สร้าง Order จากที่นั่งที่จองไว้ | D4.5 | 1.1 |
| POST | `/events/{eventId}/invitations/bulk` | ORG:MANAGER | เชิญผู้ร่วมงานส่วนตัวแบบกลุ่ม | D4.8 | 1.1 |
| GET | `/event-invitations/{token}` | Public | เปิดดูคำเชิญ | D4.8 | 1.1 |
| POST | `/event-invitations/{token}/respond` | Public | ตอบรับ/ปฏิเสธ `{decision, plusOnes}` | D4.8 | 1.1 |
| GET | `/events/{eventId}/invitations` | ORG:MANAGER | สถานะการตอบรับ | D4.8 | 1.1 |

---

## 7. Payment & Finance — `modules/payment`

### 7.1 ชำระเงิน

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| POST | `/orders/{orderId}/payments` | Owner | สร้างรายการชำระเงินกับ Gateway (`Idempotency-Key`) | F5 | MVP |
| GET | `/payments/{paymentId}` | Owner | สถานะการชำระเงิน | F5 | MVP |
| POST | `/webhooks/payments/{provider}` | Public (ตรวจลายเซ็น) | รับผลชำระ/คืนเงินจาก Gateway | F5, F6 | MVP |

```http
POST /api/v1/orders/{orderId}/payments     Idempotency-Key: 0c9a…
{ "method": "PROMPTPAY_QR", "returnUrl": "https://eventsky.example/orders/ORD-2026-000123" }
→ 201 { "data": { "paymentId": "…", "status": "PENDING", "method": "PROMPTPAY_QR",
                  "amountSatang": 278100, "qrPayload": "000201…", "paymentUrl": null,
                  "expiresAt": "2026-03-01T10:15:00Z" } }
→ 409 ORDER_EXPIRED | PAYMENT_ALREADY_PAID
```

**ขั้นตอนของ Webhook** (ทุกครั้ง ตามลำดับ):

1. ตรวจลายเซ็นกับ secret ของ Provider ไม่ผ่านบันทึกลง `payment_webhook_events` (`signature_valid=false`) แล้วตอบ `401`
2. `INSERT` ลง `payment_webhook_events` โดยมี unique `(provider, provider_event_id)` ถ้าซ้ำตอบ `200` และหยุด (ไม่ประมวลผลซ้ำ)
3. ล็อกแถว `orders` ด้วย `SELECT … FOR UPDATE` แล้วเทียบยอดเงินกับ `orders.total_satang`
4. สำเร็จ: `payments` เป็น `SUCCEEDED`, `orders` เป็น `PAID`, ย้ายโควตา reserved → sold, ออก `tickets`, บันทึก `ledger_entries`, ปล่อย Domain Event `OrderPaidEvent` ให้ `notification` ส่งตั๋ว
5. ล้มเหลวหรือหมดเวลา: `payments` เป็น `FAILED`/`EXPIRED`, ถ้าคำสั่งซื้อหมดอายุให้ปล่อยโควตาและสิทธิ์โค้ด
6. ตอบ `200` เสมอเมื่อรับเรื่องแล้ว เพื่อให้ Gateway ไม่ส่งซ้ำ

ตั๋วออกได้จากผลของ Webhook เท่านั้น การที่ผู้ใช้กลับมาที่ `returnUrl` ไม่ถือเป็นการยืนยันชำระเงิน หน้าจอให้เรียก `GET /orders/{id}` ซ้ำทุก 2-3 วินาทีจนสถานะเปลี่ยน

### 7.2 คืนเงิน

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| GET | `/orders/{orderId}/refund-preview` | Owner | คำนวณยอดที่จะได้คืนตามนโยบาย `?ticketIds=` | F6 | MVP |
| POST | `/orders/{orderId}/refunds` | Owner / ORG:FINANCE | ขอคืนเงิน `{ticketIds[], reason}` อยู่ในช่วงคืนเงินระบบดำเนินการอัตโนมัติ | F6 | MVP |
| GET | `/refunds/{refundId}` | Owner / ORG:FINANCE | สถานะคืนเงิน | F6 | MVP |
| GET | `/events/{eventId}/refunds` | ORG:FINANCE | รายการคืนเงินของงาน | F6 | MVP |
| POST | `/refunds/{refundId}/approve` | ORG:FINANCE | อนุมัติคำขอนอกนโยบาย (ผู้จัดตัดสินใจ) | F6 | 1.1 |
| POST | `/refunds/{refundId}/reject` | ORG:FINANCE | ปฏิเสธ `{reason}` | F6 | 1.1 |

```http
GET /api/v1/orders/{orderId}/refund-preview?ticketIds=t1,t2
→ 200 { "data": { "eligible": true, "percent": 50, "daysBeforeEvent": 5,
                  "refundSatang": 139050, "feeNonRefundableSatang": 0 } }

POST /api/v1/orders/{orderId}/refunds     Idempotency-Key: 41d7…
{ "ticketIds": ["t1","t2"], "reason": "CUSTOMER_REQUEST" }
→ 201 { "data": { "refundId": "…", "status": "PROCESSING", "amountSatang": 139050 } }
→ 422 REFUND_WINDOW_CLOSED | 409 TICKET_ALREADY_CHECKED_IN
```

เมื่อคืนเงินสำเร็จ: ตั๋วเป็น `CANCELLED`, คืนโควตาเข้า `ticket_types`, ถ้ามี Waitlist ให้ส่งสิทธิ์ต่อ, `orders` เป็น `PARTIALLY_REFUNDED` หรือ `REFUNDED`

การยกเลิกงานโดยผู้จัด (`POST /events/{id}/cancel`) สร้าง `refunds` เต็มจำนวนให้ทุก Order ที่ `PAID` โดยอัตโนมัติ (`reason = EVENT_CANCELLED`, `initiatedBy = SYSTEM`) แล้วประมวลผลเป็นงานเบื้องหลัง ติดตามผลที่ `GET /events/{id}/cancellation-status`

### 7.3 Payout

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| GET | `/organizations/{orgId}/payouts` | ORG:FINANCE | รายการ Payout ขององค์กร | D4.16 | 1.1 |
| GET | `/payouts/{payoutId}` | ORG:FINANCE | รายละเอียดและรายการประกอบ | D4.16 | 1.1 |
| GET | `/events/{eventId}/finance/summary` | ORG:FINANCE | รายได้ ค่าธรรมเนียม คืนเงิน ยอดสุทธิโดยประมาณ | F10 | MVP |
| GET | `/admin/payouts` | ADMIN | Payout ที่รอตรวจ `?status=` | D4.16 | MVP |
| POST | `/admin/payouts/{payoutId}/approve` | ADMIN | อนุมัติและโอน (MVP โอนด้วยมือแล้วกดบันทึก) `{providerRef}` | D4.16 | MVP |
| POST | `/admin/payouts/{payoutId}/hold` | ADMIN | ระงับ `{reason}` | D4.16 | MVP |
| POST | `/admin/payouts/{payoutId}/release` | ADMIN | ปล่อยจากการระงับ | D4.16 | MVP |

Payout สร้างโดย Scheduler เมื่อ `events.end_at + 7 วัน` โดยสูตร `net = gross − refund − platformFee − gatewayFee` ตรงกับ CHECK ในตาราง `payouts`

---

## 8. Check-in — `modules/checkin`

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| POST | `/events/{eventId}/checkin` | ORG:STAFF | สแกน QR `{qrToken, sessionId?}` | F8 | MVP |
| POST | `/events/{eventId}/checkin/manual` | ORG:STAFF | เช็คอินด้วยมือ `{ticketId}` (บันทึก `method = MANUAL`) | F8 | MVP |
| GET | `/events/{eventId}/attendees` | ORG:STAFF | ค้นหาผู้เข้าร่วม `?q=&status=&ticketTypeId=` | F8 | MVP |
| GET | `/events/{eventId}/checkin/stats` | ORG:STAFF | จำนวนเช็คอินสด แยกประเภทตั๋ว/ช่วงเวลา | F10 | MVP |
| GET | `/events/{eventId}/checkin/roster` | ORG:STAFF | ดาวน์โหลดรายชื่อและคีย์ตรวจ QR สำหรับโหมดออฟไลน์ | F8 | 1.1 |
| POST | `/events/{eventId}/checkin/bulk` | ORG:STAFF | ซิงค์ผลสแกนที่เก็บไว้ในเครื่อง | F8 | 1.1 |

```http
POST /api/v1/events/{eventId}/checkin
{ "qrToken": "eyJhbGciOi…", "clientUuid": "7d1c…", "deviceId": "gate-A-01" }

→ 200 { "data": { "result": "SUCCESS", "ticketId": "…", "holderName": "สมชาย ใจดี",
                  "ticketTypeName": "Early Bird", "checkedInAt": "2026-03-14T02:07:41Z" } }
→ 409 { "success": false, "code": "ALREADY_CHECKED_IN",
                   "message": "Already checked in at 2026-03-14T02:03:10Z" }
→ 422 QR_INVALID | TICKET_NOT_VALID | WRONG_EVENT | OUTSIDE_CHECKIN_WINDOW
```

* ทุกครั้งที่สแกนบันทึกลง `check_ins` รวมถึงครั้งที่ล้มเหลว (`result`) เพื่อใช้ตรวจสอบ
* `clientUuid` ที่แอปสร้าง ใช้กันบันทึกซ้ำเมื่อส่งใหม่หรือซิงค์ออฟไลน์ (unique)
* เช็คอินสำเร็จได้หนึ่งครั้งต่อตั๋ว (หรือหนึ่งครั้งต่อเซสชัน) บังคับด้วย Partial Unique Index ในฐานข้อมูล ไม่ใช่แค่ตรวจในโค้ด
* `bulk` ถ้าผลขัดแย้งกัน ให้ถือเวลาสแกนแรกสุดเป็นผลจริง ตอบรายการต่อรายการ `{clientUuid, result}`

---

## 9. Notification — `modules/notification`

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| POST | `/events/{eventId}/announcements` | ORG:MANAGER | สร้างและส่งประกาศ `{segment, channels[], subject, body, scheduledAt?}` ตอบ `202` | D4.10 | 1.1 |
| GET | `/events/{eventId}/announcements` | ORG:MANAGER | รายการประกาศ | D4.10 | 1.1 |
| GET | `/announcements/{id}/stats` | ORG:MANAGER | ส่งสำเร็จ / ล้มเหลว / เปิดอ่าน | D4.10 | 1.1 |
| GET | `/admin/notification-templates` | ADMIN | รายการ Template | F9 | MVP |
| PUT | `/admin/notification-templates/{id}` | ADMIN | แก้ Template | F9 | MVP |

ข้อความอัตโนมัติ (ยืนยันคำสั่งซื้อ, ตั๋ว, เตือน 24 ชม., แจ้งยกเลิก/เลื่อน, ผลอนุมัติ, คำเชิญ) **ไม่มี API ให้เรียกตรง** ส่งจาก Domain Event หรือ Scheduler เข้าตาราง `notifications` แล้วตัวส่งอ่านคิวและ retry สูงสุด 5 ครั้งแบบ backoff

---

## 10. Report — `modules/report`

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| GET | `/events/{eventId}/reports/summary` | ORG:MANAGER | รายได้ ผู้ลงทะเบียน อัตราเช็คอิน (Dashboard) | F10 | MVP |
| GET | `/events/{eventId}/reports/sales` | ORG:FINANCE | ยอดขายรายวัน/รายประเภทตั๋ว, การใช้โค้ด `?from=&to=` | F10 | MVP |
| GET | `/events/{eventId}/reports/attendance` | ORG:MANAGER | การเข้างานแยกช่วงเวลา | F10 | MVP |
| GET | `/events/{eventId}/exports/attendees` | ORG:MANAGER | ส่งออกรายชื่อ `?format=csv` | F10 | MVP |
| GET | `/events/{eventId}/exports/orders` | ORG:FINANCE | ส่งออกคำสั่งซื้อและการชำระเงิน | F10 | MVP |
| GET | `/events/{eventId}/reports/sources` | ORG:MANAGER | ที่มาของผู้ลงทะเบียน (UTM) | F10 | 1.1 |

`summary` ดึงข้อมูลแบบขนานแล้วรวมใน Service เดียว ข้อมูลที่เปลี่ยนไม่บ่อยแคชได้ 30-60 วินาที การส่งออกไฟล์ใหญ่ (มากกว่า 10,000 แถว) ตอบ `202` พร้อม `jobId` แล้วให้ดาวน์โหลดจาก `GET /exports/{jobId}` เมื่อพร้อม การส่งออกทุกครั้งบันทึก `audit_logs` (`action = EXPORT`) เพราะมีข้อมูลส่วนบุคคล

```http
GET /api/v1/events/{eventId}/reports/summary
→ 200 { "data": {
    "revenue": { "grossSatang": 84500000, "refundedSatang": 1200000, "netSatang": 83300000 },
    "tickets": { "sold": 612, "capacity": 800, "byType": [ { "name": "Early Bird", "sold": 300 } ] },
    "checkIn": { "checkedIn": 0, "rate": 0.0 },
    "survey": { "responses": 0, "average": null } } }
```

---

## 11. Admin — `modules/admin`

| Method | Path | สิทธิ์ | คำอธิบาย | Diagram | Phase |
|---|---|---|---|---|---|
| GET | `/admin/events` | ADMIN | งานทั้งหมด `?status=PENDING_APPROVAL` | F3 | MVP |
| GET | `/admin/events/{eventId}` | ADMIN | รายละเอียดสำหรับตรวจ พร้อมประวัติอนุมัติ | F3 | MVP |
| POST | `/admin/events/{eventId}/approve` | ADMIN | อนุมัติ → `APPROVED` | F3 | MVP |
| POST | `/admin/events/{eventId}/reject` | ADMIN | ปฏิเสธ `{reason}` (บังคับ) → `REJECTED` | F3 | MVP |
| POST | `/admin/events/{eventId}/suspend` | ADMIN | ระงับงาน ปิดการขายตั๋ว `{reason}` | D4.17 | MVP |
| POST | `/admin/events/{eventId}/unsuspend` | ADMIN | ยกเลิกการระงับ | D4.17 | MVP |
| GET | `/admin/users` | ADMIN | ค้นหาผู้ใช้ `?q=&status=` | D4.17 | MVP |
| POST | `/admin/users/{userId}/suspend` | ADMIN | ระงับบัญชี เพิกถอน Token ทั้งหมด `{reason}` | D4.17 | MVP |
| POST | `/admin/users/{userId}/restore` | ADMIN | คืนสถานะบัญชี | D4.17 | MVP |
| GET | `/admin/audit-logs` | ADMIN | `?actorId=&action=&targetType=&targetId=&from=&to=` อ่านอย่างเดียว | D4.17 | MVP |
| GET | `/admin/settings` | ADMIN | ค่าระบบ เช่น อายุ Order, ค่าธรรมเนียมเริ่มต้น | D4.17 | MVP |
| PUT | `/admin/settings/{key}` | ADMIN | แก้ค่าระบบ (บันทึก `audit_logs`) | D4.17 | MVP |

ทุก endpoint ใน `/admin/**` และทุก endpoint ที่เปลี่ยนสถานะสำคัญ (อนุมัติ, ระงับ, คืนเงิน, Payout, เปลี่ยนสิทธิ์, Export) เขียน `audit_logs` ในธุรกรรมเดียวกับการเปลี่ยนแปลง โดยเก็บ `before_data` และ `after_data`

---

## 12. ตัวอย่างการเรียกตามลำดับของผู้เข้าร่วม (Happy Path)

| ขั้น | เรียก | ผล |
|---|---|---|
| 1 | `GET /events?q=summit` → `GET /events/{slug}` → `GET /events/{id}/ticket-types` | ดูงานและตั๋ว |
| 2 | `POST /auth/login` | ได้ Token |
| 3 | `POST /orders` | จองตั๋ว 15 นาที ได้ `expiresAt` |
| 4 | `POST /orders/{id}/apply-promo` (ถ้ามี) | ราคาใหม่ |
| 5 | `POST /orders/{id}/payments` | ได้ QR / ลิงก์ชำระเงิน |
| 6 | Gateway เรียก `POST /webhooks/payments/{provider}` | ระบบออกตั๋ว ส่งอีเมล |
| 7 | `GET /orders/{id}` (poll) → `GET /orders/{id}/tickets` | แสดงตั๋ว QR |
| 8 | วันงาน เจ้าหน้าที่เรียก `POST /events/{id}/checkin` | ผ่านเข้างาน |

## 13. ตัวอย่างลำดับของผู้จัดงาน

| ขั้น | เรียก |
|---|---|
| 1 | `POST /organizations` → `POST /organizations/{id}/bank-accounts` |
| 2 | `POST /events` → `POST /events/{id}/cover` → `POST /events/{id}/ticket-types` → `POST /events/{id}/sessions` |
| 3 | `POST /events/{id}/submit` (แอดมินเรียก `POST /admin/events/{id}/approve`) |
| 4 | `POST /events/{id}/publish` |
| 5 | ระหว่างขาย `GET /events/{id}/reports/summary` |
| 6 | หลังงาน `GET /events/{id}/exports/attendees`, `GET /organizations/{id}/payouts` |

---

## 14. การวางลงโมดูล Spring และความปลอดภัย

| โมดูล | Controller (Base path) |
|---|---|
| `auth` | `/auth/**` |
| `user` | `/me/**`, `/unsubscribe` |
| `organization` | `/organizations/**`, `/org-invitations/**` |
| `event` | `/events/**` (ส่วนจัดการและ Public), `/categories`, `/speakers/**`, `/sessions/**` |
| `ticketing` | `/events/{id}/ticket-types`, `/ticket-types/**`, `/promo-codes/**`, `/orders/**` (ยกเว้น payments/refunds), `/tickets/**`, `/transfers/**`, `/waitlist/**`, `/event-invitations/**` |
| `payment` | `/orders/{id}/payments`, `/orders/{id}/refunds`, `/payments/**`, `/refunds/**`, `/payouts/**`, `/webhooks/**` |
| `checkin` | `/events/{id}/checkin/**`, `/events/{id}/attendees` |
| `notification` | `/events/{id}/announcements`, `/announcements/**` |
| `report` | `/events/{id}/reports/**`, `/events/{id}/exports/**`, `/events/{id}/finance/**` |
| `admin` | `/admin/**` |

**หลักความปลอดภัยที่ต้องทำใน MVP**

* ตรวจสิทธิ์ระดับข้อมูล ไม่ใช่แค่บทบาท: ผู้ใช้เรียก `GET /orders/{id}` ได้เฉพาะคำสั่งซื้อของตน และ endpoint ของผู้จัดต้องตรวจว่าผู้ใช้เป็นสมาชิก Organization ที่เป็นเจ้าของ `{eventId}` นั้น ใช้ `@PreAuthorize` เรียกเมธอดตรวจกลาง ไม่เขียนซ้ำในแต่ละ Controller
* รหัสผ่านใช้ argon2/bcrypt, Token ยืนยัน/รีเซ็ต/คำเชิญเก็บเฉพาะ hash
* `qrToken` ลงลายเซ็น (HMAC หรือ JWT) มี `ticketId` กับ `qrVersion` ตรวจกับฐานข้อมูลทุกครั้ง การโอนตั๋วเพิ่ม `qrVersion` ทำให้ QR เก่าใช้ไม่ได้
* `/webhooks/**` เปิด Public แต่ต้องผ่านการตรวจลายเซ็น และจำกัดเฉพาะ IP ของ Provider ถ้า Provider รองรับ
* ข้อมูลบัญชีธนาคารเก็บแบบเข้ารหัส และไม่คืนค่าเต็มใน API ใดๆ
* CORS อนุญาตเฉพาะโดเมนหน้าเว็บของระบบ
* ปิดการแสดง stack trace ใน response, ส่ง `traceId` แทนเพื่อใช้ค้น Log

## 15. สิ่งที่ยังไม่รวมใน v1

เฟส V2: API สปอนเซอร์/บูธ, กะเจ้าหน้าที่, จองสถานที่, งบประมาณ, ใบประกาศนียบัตร และแบบประเมินแบบกำหนดเอง จะออกแบบเพิ่มเมื่อเริ่มเฟสนั้น ส่วนการสร้างไฟล์ OpenAPI (`openapi.yaml`) ให้ใช้ Springdoc จาก Controller จริง โดยใช้เอกสารนี้เป็นข้อกำหนด
