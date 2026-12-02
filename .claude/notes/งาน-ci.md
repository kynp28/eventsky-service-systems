# งาน ci (GitHub Actions รัน unit test)

Branch: `feature/ci-unit-test` | สถานะ: merge เข้า develop แล้ว (PR #1, 73d2c31)

## ตัดสินใจแล้ว
- trigger: `pull_request` และ `push` ที่ชี้ develop และ main
- Ubuntu, Temurin JDK 21, แคช Maven, รัน `./mvnw -B test` (`chmod +x mvnw` ในไฟล์ workflow เพราะ mvnw ใน git เป็นโหมด 100644)
- ไม่เปิด PostgreSQL (เทสต์ทั้งหมดเป็น unit test)
- เทสต์ fail อัปโหลด `target/surefire-reports` เก็บ 7 วัน
- `permissions: contents: read`

## ที่ทำแล้ว
- `.github/workflows/ci.yml`
- CI รันบน PR ของ REQ-3 แล้ว: รอบแรก compile ไม่ผ่านเพราะ import ผิดของผม แก้แล้ว ผู้ใช้แจ้งว่ารอบต่อมาผ่าน

## ตาราง commit
| commit | ข้อความ |
|---|---|
| 90e31fb | feat: add CI workflow for unit testing with JDK 21 setup and report uploads (ผู้ใช้ commit) |

## ค้าง/ความเสี่ยง
| ข้อ | รายละเอียด | ผู้ทำ |
|---|---|---|
| 1 | Branch protection (ต้องผ่านเช็ก "unit-test" ก่อน merge เข้า develop) ยังไม่ทราบว่าตั้งแล้วหรือไม่ ตั้งที่หน้า GitHub | ผู้ใช้ |
| 2 | ยังไม่มีเทสต์ที่ต้องใช้ฐานข้อมูล (Testcontainers) ถ้าเพิ่มต้องเช็กว่า runner ใช้ Docker ได้ | เมื่อมีเทสต์แบบนั้น |
| 3 | เวอร์ชัน actions เป็น v4 ยังไม่ได้เปิดตรวจกับ GitHub | ไม่เร่ง |

## env ที่ต้องมี (ชื่อเท่านั้น)
ไม่มี (CI ไม่ต้องใช้ env ของฐานข้อมูล)

## ไทม์ไลน์
- 12-02: ตกลง สร้าง branch เขียน workflow, ผู้ใช้ commit และ merge PR #1
