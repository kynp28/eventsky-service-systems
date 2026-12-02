# Auth

กติกากลาง (response, error, rate limit) อยู่ใน `common.md` ทุก endpoint ในไฟล์นี้เป็นสาธารณะ

## POST /api/v1/auth/register
- ทำอะไร: สมัครสมาชิก สร้างบัญชีสถานะ `PENDING_VERIFICATION` และใส่อีเมลยืนยันลงคิว (`notifications` สถานะ QUEUED)
- สิทธิ์: สาธารณะ
- Request (body JSON):

| field | ชนิด | จำเป็น | หมายเหตุ |
|---|---|---|---|
| email | string ≤ 255 | ใช่ | รูปแบบอีเมล เก็บเป็นตัวพิมพ์เล็ก |
| password | string 8-72 | ใช่ | ต้องมีตัวอักษรและตัวเลข และไม่เกิน 72 bytes |
| fullName | string ≤ 150 | ใช่ | |
| phone | string ≤ 20 | ไม่ | เฉพาะตัวเลข + - และช่องว่าง |
| pdpaConsent | boolean | ใช่ | ต้องเป็น `true` |
| marketingOptIn | boolean | ไม่ | ไม่ส่ง = `false` |

- Response 201:
```json
{ "success": true, "message": "OK", "data": { "userId": "…", "status": "PENDING_VERIFICATION" } }
```
- Error:
  - 400 `VALIDATION_ERROR` ข้อมูลไม่ถูกต้อง (message ระบุ field)
  - 409 `EMAIL_ALREADY_EXISTS` อีเมลนี้มีบัญชีแล้ว (รวมบัญชีที่ยังไม่ยืนยัน ให้ใช้ resend-verification)
  - 429 `RATE_LIMITED` เรียกถี่เกิน 10 ครั้ง/นาที/IP (กลุ่ม auth)
- REQ: REQ-7

## POST /api/v1/auth/verify-email
- ทำอะไร: ยืนยันอีเมลด้วย token จากลิงก์ในอีเมล บัญชีเปลี่ยนเป็น `ACTIVE`
- สิทธิ์: สาธารณะ
- Request (body JSON): `token` (string, จำเป็น) token ใช้ได้ครั้งเดียว อายุ 24 ชั่วโมง
- Response 200:
```json
{ "success": true, "message": "OK", "data": { "userId": "…", "status": "ACTIVE" } }
```
- Error:
  - 400 `VALIDATION_ERROR` ไม่ส่ง token
  - 400 `TOKEN_INVALID_OR_EXPIRED` token ไม่รู้จัก หมดอายุ ถูกใช้แล้ว หรือบัญชีไม่ได้รอการยืนยันแล้ว
- REQ: REQ-7

## POST /api/v1/auth/resend-verification
- ทำอะไร: ส่งอีเมลยืนยันซ้ำ (ใส่คิวใหม่พร้อม token ใหม่) token เก่ายังใช้ได้จนหมดอายุ
- สิทธิ์: สาธารณะ
- Request (body JSON): `email` (string, จำเป็น)
- Response 200: `{ "success": true, "message": "OK" }` ตอบแบบเดียวกันไม่ว่าอีเมลจะมีบัญชีหรือไม่ เพื่อไม่ให้เดาได้ว่าใครสมัครไว้
- Error:
  - 400 `VALIDATION_ERROR` อีเมลไม่ถูกต้อง
  - 429 `RATE_LIMITED` เกินกำหนด พร้อม header `Retry-After` (วินาที)
- หมายเหตุเรื่องจำกัด: ส่งซ้ำได้ 3 ครั้งต่อชั่วโมงต่อบัญชี โดยอีเมลตอนสมัครนับรวมในหน้าต่างเวลา 1 ชั่วโมงเดียวกัน (สมัคร 1 + ส่งซ้ำ 3 = 4 ฉบับ) ตอนขอบหน้าต่างที่อีเมลตอนสมัครเพิ่งหลุดออกไป ผู้ใช้อาจส่งซ้ำได้อีกครั้งเร็วกว่าที่ควรเล็กน้อย
- REQ: REQ-7

## POST /api/v1/auth/login
- ทำอะไร: ล็อกอินด้วยอีเมลและรหัสผ่าน ได้ access token (JWT อายุ 15 นาที) และ refresh token (อายุ 7 วัน)
- สิทธิ์: สาธารณะ
- Request (body JSON): `email` (string, จำเป็น), `password` (string, จำเป็น)
- Response 200:
```json
{ "success": true, "message": "OK", "data": {
  "accessToken": "eyJ...", "refreshToken": "kR4x...", "tokenType": "Bearer", "expiresIn": 900,
  "user": { "id": "…", "fullName": "Somchai Jaidee", "systemRole": "USER" } } }
```
- ใช้ access token โดยส่ง header `Authorization: Bearer <accessToken>`
- Error:
  - 400 `VALIDATION_ERROR` ข้อมูลไม่ครบ
  - 401 `INVALID_CREDENTIALS` อีเมลไม่มีหรือรหัสผ่านผิด (ตอบเหมือนกันทั้งสองกรณี)
  - 403 `ACCOUNT_LOCKED` ผิดครบ 5 ครั้งติดกัน ล็อก 15 นาที (ระหว่างล็อก ใส่รหัสถูกก็เข้าไม่ได้)
  - 403 `EMAIL_NOT_VERIFIED` ยังไม่ยืนยันอีเมล (บอกเฉพาะเมื่อรหัสผ่านถูก)
  - 403 `ACCOUNT_SUSPENDED` บัญชีถูกระงับ
  - 429 `RATE_LIMITED` เรียกถี่เกิน 10 ครั้ง/นาที/IP (กลุ่ม auth)
- REQ: REQ-8

## POST /api/v1/auth/refresh
- ทำอะไร: แลก refresh token เป็นคู่ token ใหม่ (rotation) token เดิมใช้ไม่ได้อีก
- สิทธิ์: สาธารณะ
- Request (body JSON): `refreshToken` (string, จำเป็น)
- Response 200: เหมือน login
- Error:
  - 400 `VALIDATION_ERROR` ไม่ส่ง refreshToken
  - 401 `TOKEN_INVALID_OR_EXPIRED` ไม่รู้จักหรือหมดอายุ
  - 401 `REFRESH_TOKEN_REUSED` นำ token ที่ใช้แล้วมาใช้ซ้ำ ระบบเพิกถอนทั้ง session (ทุก token ที่มาจากการล็อกอินครั้งเดียวกัน) ต้องล็อกอินใหม่
  - 403 `ACCOUNT_SUSPENDED` / `EMAIL_NOT_VERIFIED` บัญชีไม่ใช้งานได้แล้ว session ถูกเพิกถอน
- REQ: REQ-8

## POST /api/v1/auth/logout
- ทำอะไร: ออกจากระบบ เพิกถอนทั้ง session ของ refresh token ที่ส่งมา
- สิทธิ์: ผู้ที่ล็อกอินแล้ว (ต้องส่ง access token)
- Request (body JSON): `refreshToken` (string, จำเป็น) ต้องเป็นของผู้ใช้ที่ล็อกอินอยู่ ถ้าเป็นของคนอื่นหรือไม่รู้จัก ระบบไม่ทำอะไรแต่ยังตอบ 200
- Response 200: `{ "success": true, "message": "OK" }`
- Error: 400 `VALIDATION_ERROR` ไม่ส่ง refreshToken, 401 `UNAUTHORIZED` ไม่มีหรือ access token ไม่ถูกต้อง
- ข้อจำกัด: access token ที่ออกไปแล้วยังใช้ได้จนครบ 15 นาที เพราะไม่ได้เก็บสถานะ
- REQ: REQ-8

## หมายเหตุสำหรับทีม
- ตอนนี้ระบบแค่ใส่อีเมลลงคิว (`notifications`, ช่อง `body` มีลิงก์พร้อม token) ยังไม่มีงานที่ส่งอีเมลจริง
- ค่าตั้ง: `VERIFY_EMAIL_URL` (หน้าเว็บที่รับ token, ต่อท้ายด้วย token) และ `eventsky.auth.verification-ttl` (เริ่มต้น 24h)
- ค่าตั้งของ JWT: `JWT_SECRET` (จำเป็น อย่างน้อย 32 ตัวอักษร ไม่ตั้งแอปไม่เริ่ม), `eventsky.jwt.access-token-ttl` (15m) และ `eventsky.jwt.refresh-token-ttl` (7d)
- ล็อกด้วยการนับในตาราง users (`failed_login_count`, `locked_until`) ใช้ได้กับหลายเครื่องพร้อมกัน
