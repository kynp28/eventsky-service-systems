-- Seed data: categories, system settings, Thai notification templates

INSERT INTO event_categories (slug, name_th, name_en, sort_order) VALUES
    ('music',      'ดนตรี',            'Music',        1),
    ('business',   'ธุรกิจ',           'Business',     2),
    ('technology', 'เทคโนโลยี',        'Technology',   3),
    ('education',  'การศึกษา',         'Education',    4),
    ('sports',     'กีฬา',             'Sports',       5),
    ('arts',       'ศิลปะและวัฒนธรรม', 'Arts',         6),
    ('food',       'อาหารและเครื่องดื่ม', 'Food & Drink', 7),
    ('community',  'ชุมชน',            'Community',    8),
    ('other',      'อื่นๆ',            'Other',        99);

INSERT INTO system_settings (key, value) VALUES
    ('order.expiry_minutes',          '15'::jsonb),
    ('platform.default_fee_bps',      '300'::jsonb),
    ('payout.delay_days_after_event', '7'::jsonb),
    ('auth.max_failed_logins',        '5'::jsonb),
    ('auth.lockout_minutes',          '15'::jsonb),
    ('transfer.expiry_hours',         '48'::jsonb),
    ('invitation.expiry_days',        '7'::jsonb);

INSERT INTO notification_templates (type, channel, locale, subject, body) VALUES
    ('EMAIL_VERIFICATION', 'EMAIL', 'th', 'ยืนยันอีเมลของคุณ', 'สวัสดี {{user.full_name}} กรุณายืนยันอีเมลที่ลิงก์: {{link}}'),
    ('PASSWORD_RESET',     'EMAIL', 'th', 'รีเซ็ตรหัสผ่าน', 'สวัสดี {{user.full_name}} รีเซ็ตรหัสผ่านได้ที่ลิงก์: {{link}} (ลิงก์หมดอายุใน 1 ชั่วโมง)'),
    ('ORDER_CONFIRMATION', 'EMAIL', 'th', 'ยืนยันคำสั่งซื้อ {{order.code}}', 'ขอบคุณที่สั่งซื้อตั๋วงาน {{event.title}} ยอดชำระ {{order.total}} บาท'),
    ('TICKET_ISSUED',      'EMAIL', 'th', 'ตั๋วของคุณสำหรับงาน {{event.title}}', 'ตั๋วของคุณพร้อมแล้ว ดู QR ได้ที่: {{link}}'),
    ('PAYMENT_FAILED',     'EMAIL', 'th', 'การชำระเงินไม่สำเร็จ', 'การชำระเงินสำหรับคำสั่งซื้อ {{order.code}} ไม่สำเร็จ กรุณาลองใหม่'),
    ('ORDER_EXPIRED',      'EMAIL', 'th', 'คำสั่งซื้อหมดอายุ', 'คำสั่งซื้อ {{order.code}} หมดอายุแล้ว'),
    ('EVENT_REMINDER',     'EMAIL', 'th', 'เตือนความจำ: {{event.title}}', 'งาน {{event.title}} จะเริ่มในวันที่ {{event.start_at}}'),
    ('EVENT_CHANGED',      'EMAIL', 'th', 'งาน {{event.title}} มีการเปลี่ยนแปลง', 'รายละเอียดงานมีการเปลี่ยนแปลง: {{change.summary}}'),
    ('EVENT_CANCELLED',    'EMAIL', 'th', 'งาน {{event.title}} ถูกยกเลิก', 'งานถูกยกเลิก เราจะดำเนินการคืนเงินให้ตามนโยบาย'),
    ('REFUND_UPDATE',      'EMAIL', 'th', 'อัปเดตการคืนเงิน', 'สถานะการคืนเงินของคำสั่งซื้อ {{order.code}}: {{refund.status}}'),
    ('WAITLIST_OFFER',     'EMAIL', 'th', 'ถึงคิวของคุณแล้ว', 'มีตั๋วว่างสำหรับงาน {{event.title}} ซื้อได้ภายใน {{offer.expires_at}}'),
    ('TRANSFER_REQUEST',   'EMAIL', 'th', 'มีผู้โอนตั๋วให้คุณ', '{{from.name}} ต้องการโอนตั๋วงาน {{event.title}} ให้คุณ รับตั๋วที่: {{link}}'),
    ('INVITATION',         'EMAIL', 'th', 'คุณได้รับเชิญเข้าร่วมงาน {{event.title}}', 'ตอบรับคำเชิญได้ที่: {{link}}'),
    ('EVENT_APPROVAL_RESULT', 'EMAIL', 'th', 'ผลการอนุมัติงาน {{event.title}}', 'ผลการพิจารณา: {{decision}} {{reason}}'),
    ('PAYOUT_UPDATE',      'EMAIL', 'th', 'อัปเดตการโอนเงินรายได้', 'การโอนเงินรายได้งาน {{event.title}} สถานะ: {{payout.status}}'),
    ('ANNOUNCEMENT',       'EMAIL', 'th', '{{announcement.subject}}', '{{announcement.body}}'),
    ('TEAM_INVITATION',    'EMAIL', 'th', 'คำเชิญเข้าร่วมทีม {{organization.name}}', 'คุณได้รับเชิญเป็น {{role}} ตอบรับที่: {{link}}');
