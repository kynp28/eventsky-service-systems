# งาน swagger (OpenAPI config และ error response มาตรฐาน)

Branch: `feature/swagger-openapi-config` | สถานะ: merge เข้า develop แล้ว (PR #5, 99cb2c6) ไม่มีเลข REQ ในตาราง F01 ถึง F06

## ตัดสินใจแล้ว
- ทำทั้ง OpenAPIConfig (ชื่อ เวอร์ชัน Bearer JWT) และเติม error response 400, 401, 403, 404, 500 ให้ทุก endpoint ผ่าน `OperationCustomizer`
- ประกาศ security scheme `bearerAuth` เป็น global ไว้ก่อนแม้โมดูล auth ยังไม่เสร็จ
- ลงทะเบียน schema `ApiError`, `ApiErrorDetail`, `ApiErrorResponse` (error ที่ endpoint ประกาศเองไว้แล้วไม่ถูกเขียนทับ)

## ที่ทำแล้ว
- `common/config/OpenApiConfig.java`, `OpenApiConfigTest` (5 เคส)

## ตาราง commit
| commit | ข้อความ |
|---|---|
| 375a596 | feat(openapi): add OpenAPI configuration and standard error responses (ผู้ใช้ commit) |

## ค้าง/ความเสี่ยง
| ข้อ | รายละเอียด | ผู้ทำ |
|---|---|---|
| 1 | ยังไม่ได้เปิด Swagger UI ดูผลจริง และไม่ยืนยันว่า `ModelConverters` อ่าน record ใน Spring Boot 4 ได้ | ผู้ใช้ |
| 2 | Swagger UI เปิดได้ทุก profile (SecurityConfig permitAll, ยังไม่มี application-prod.yml) ยังไม่ตัดสินใจว่าปิดใน prod หรือไม่ | รอตัดสินใจ |
| 3 | security global ทำให้ขึ้นกุญแจที่ทุก endpoint รวม `/api/v1/auth/**` ต้องใส่ `@SecurityRequirements` ว่างตอนทำ auth | ตอนทำ auth |
| 4 | ยังไม่มี 429, 409, 422 และ header `Idempotency-Key` ในเอกสาร และ parameter ของ `PageQuery` แสดงผิด | งาน Swagger ต่อไป |
| 5 | ถ้า springdoc ลงทะเบียน converter เพิ่มหลัง bean นี้ schema ของ ApiError อาจต่างจากที่ springdoc สร้างเอง (ใช้ `ModelConverters.getInstance()` แบบ singleton) | ผู้ใช้ตรวจเมื่อเปิด UI |

## env ที่ต้องมี (ชื่อเท่านั้น)
ไม่มี

## ไทม์ไลน์
- 12-01: ตกลง ทำ branch รีวิว | 12-02: merge PR #5 เข้า develop
