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

## หมายเหตุสำหรับทีม
- ตอนนี้ระบบแค่ใส่อีเมลลงคิว (`notifications`, ช่อง `body` มีลิงก์พร้อม token) ยังไม่มีงานที่ส่งอีเมลจริง
- ค่าตั้ง: `VERIFY_EMAIL_URL` (หน้าเว็บที่รับ token, ต่อท้ายด้วย token) และ `eventsky.auth.verification-ttl` (เริ่มต้น 24h)
