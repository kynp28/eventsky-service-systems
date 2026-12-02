# งาน pagination (REQ-2 / F02 Pagination และ Validation)

Branch: `feature/REQ-2-pagination-validation` | สถานะ: merge เข้า develop แล้ว (PR #3, af87129)

## ตัดสินใจแล้ว
- `page` เริ่มที่ 1 ค่าเริ่มต้น page=1, size=20, size สูงสุด 100 เกินแล้วตอบ 400 `VALIDATION_ERROR` พร้อม detail รายฟิลด์
- `sort=field,asc|desc` ส่งซ้ำได้หลายค่า field ที่ sort ได้กำหนดเป็น whitelist ต่อ endpoint ด้วย `@PageParam(sortable=..., defaultSort=...)`
- ใช้ `PageQuery` + `PageQueryArgumentResolver` อ่านค่าดิบ ไม่ใช้ Pageable resolver ของ Spring (ที่ตัดค่าเกินเงียบๆ และนับจาก 0)
- เวลาเป็น ISO 8601 UTC: ตั้ง `spring.jackson.time-zone: UTC` และใช้ `Instant` ใน DTO
- เงินเป็นสตางค์: ข้อกำหนดของ DTO ในอนาคต ไม่มีโค้ด
- แก้ `BaseException` ให้รับ detail ได้ และย้าย `VALIDATION_ERROR` ไปเป็นค่าคงที่กลาง (`ErrorCodeConstant`)

## ที่ทำแล้ว
- `common/pagination/`: PageQuery, PageParam, PageQueryArgumentResolver, PageResponse, `WebMvcConfig`
- เทสต์: PageQueryTest, PageQueryArgumentResolverTest, PageResponseTest, PaginationEndpointTest, WebMvcConfigTest
- แก้ตามรีวิว: ตัดข้อความ error ที่สะท้อน input ยาวเกิน 50 ตัวอักษร, รับ null ได้, ทำเทสต์ที่อ่อนให้ตรวจ detail จริง

## ตาราง commit
| commit | ข้อความ |
|---|---|
| b650c1a | feat(pagination): implement pagination with validation and error handling (ผู้ใช้ commit) |

## ค้าง/ความเสี่ยง
| ข้อ | รายละเอียด | ผู้ทำ |
|---|---|---|
| 1 | Swagger แสดง parameter ของ `PageQuery` ผิด (เป็น object ที่มี sort แบบ Spring Data และไม่มี max 100) ต้องซ่อน parameter และเติม page, size, sort ผ่าน OperationCustomizer | หลังมี endpoint ที่ใช้ |
| 2 | `PageQuery` สร้างตรงด้วย `new PageQuery(0, 5000, sort)` ได้ ข้ามเพดาน (ควรเพิ่ม compact constructor ตรวจ) | เมื่อมีโค้ดอื่นสร้างตรง |
| 3 | ไม่จำกัดจำนวน sort ซ้ำ และ page ลึกมากทำให้ OFFSET ช้า สเปกไม่ระบุเพดาน | รอตัดสินใจ |
| 4 | ยังไม่ยืนยัน Instant เป็น ISO 8601 ในแอปจริง (เทสต์ MockMvc แบบ standalone) | เมื่อมี endpoint คืนเวลา |

## env ที่ต้องมี (ชื่อเท่านั้น)
ไม่มี

## ไทม์ไลน์
- 12-01: ตกลง 3 ข้อ เขียนโค้ด รีวิว 2 รอบ แก้ข้อ 2, 3, 5 | 12-02: merge PR #3 เข้า develop
