# งาน remove-plpgsql (เอา PL/pgSQL ออก ใช้ Java แทน)

Branch: ยังไม่แตก | สถานะ: ตัดสินใจแล้ว (แบบ C) รอตอบคำถาม Pattern A 3 ข้อก่อนเริ่ม

## ตัดสินใจแล้ว
- เลือกแบบ C: ใช้ Java เป็นหลัก คง `reject_modification` และ trigger ของ `audit_logs`, `ledger_entries` ไว้เป็นตาข่ายนิรภัยของข้อมูลการเงินและ audit
- เอาออก: `set_updated_at()` และ trigger `trg_*_updated_at` ทุกตาราง, ฟังก์ชัน `reserve_ticket_quota`, `confirm_ticket_quota`, `release_ticket_quota`
- ไม่แก้ `V1__init_schema.sql` (รันไปแล้ว Flyway จะฟ้อง checksum) ทำ `V3` เป็น SQL ธรรมดา เช่น `DROP FUNCTION set_updated_at() CASCADE;`
- ฝั่ง Java: `@LastModifiedDate` สำหรับ updated_at และ `@Modifying @Query` คำสั่งเดียวสำหรับจองโควตา ทำตอนสร้าง entity (ยังไม่มี entity ของ TicketType และ Order)
- แก้ `setup-project-backend.md` ส่วน 5 ให้ตรงกัน

## ที่ทำแล้ว
- ยังไม่มีโค้ด

## ตาราง commit
| commit | ข้อความ |
|---|---|
| (ยังไม่มี) | |

## ค้าง/ความเสี่ยง
| ข้อ | รายละเอียด | ผู้ทำ |
|---|---|---|
| 1 | คำถามที่ยังรอคำตอบ: (1) V3 ลบเฉพาะที่ตกลงและคง reject_modification ใช่หรือไม่ (2) รอ merge REQ-1 ถึง REQ-3 ก่อนแตก branch ใช่หรือไม่ (ตอนนี้ merge แล้ว และ V2 อยู่ใน develop แล้ว จึงไม่ติดเรื่องเลขลำดับ) (3) แก้เอกสาร ไม่เขียน Java ตอนนี้ ตรวจผลด้วย SQL ที่ผู้ใช้รันเอง | ผู้ใช้ตอบ |
| 2 | หลังลบ trigger updated_at คอลัมน์ไม่ถูกอัปเดตอัตโนมัติจนกว่าจะมี entity ที่ใช้ @LastModifiedDate | รับทราบ |
| 3 | ยังไม่ได้เปิดอ่านว่า trigger กันแก้ข้อมูลการเงินทำงานถูกต้องบนฐานข้อมูลจริง | ผู้ใช้ตรวจ |

## env ที่ต้องมี (ชื่อเท่านั้น)
ไม่มี

## ไทม์ไลน์
- 12-02: ผู้ใช้ไม่เข้าใจ PL/pgSQL, ผมอธิบายและเสนอ A/B/C, ผู้ใช้เลือก C, ผมถามคำถาม Pattern A 3 ข้อ (ยังไม่ตอบ)
