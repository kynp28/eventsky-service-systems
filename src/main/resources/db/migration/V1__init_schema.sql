-- Eventsky Service Core — Schema v1 (MVP + V1.1 tables)
-- Money: satang (integer/bigint). Time: timestamptz (UTC).

CREATE EXTENSION IF NOT EXISTS citext;
CREATE EXTENSION IF NOT EXISTS btree_gist;
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE EXTENSION IF NOT EXISTS pgcrypto;

-- =====================================================================
-- ENUMS
-- =====================================================================
CREATE TYPE system_role AS ENUM ('ADMIN', 'USER');
CREATE TYPE user_status AS ENUM ('PENDING_VERIFICATION', 'ACTIVE', 'SUSPENDED', 'DEACTIVATED');
CREATE TYPE org_member_role AS ENUM ('OWNER', 'MANAGER', 'STAFF', 'FINANCE');
CREATE TYPE membership_status AS ENUM ('INVITED', 'ACTIVE', 'REMOVED');
CREATE TYPE invitation_status AS ENUM ('SENT', 'ACCEPTED', 'DECLINED', 'EXPIRED', 'REVOKED');
CREATE TYPE auth_token_type AS ENUM ('EMAIL_VERIFICATION', 'PASSWORD_RESET', 'EMAIL_CHANGE');
CREATE TYPE event_status AS ENUM ('DRAFT', 'PENDING_APPROVAL', 'REJECTED', 'APPROVED', 'PUBLISHED', 'ONGOING', 'COMPLETED', 'CANCELLED', 'SUSPENDED', 'ARCHIVED');
CREATE TYPE event_type AS ENUM ('CONFERENCE', 'WORKSHOP', 'SEMINAR', 'CONCERT', 'EXHIBITION', 'FESTIVAL', 'SPORT', 'NETWORKING', 'PRIVATE_PARTY', 'WEDDING', 'CORPORATE', 'OTHER');
CREATE TYPE event_format AS ENUM ('ONSITE', 'ONLINE', 'HYBRID');
CREATE TYPE event_visibility AS ENUM ('PUBLIC', 'UNLISTED', 'PRIVATE');
CREATE TYPE approval_decision AS ENUM ('APPROVED', 'REJECTED', 'CHANGES_REQUESTED');
CREATE TYPE session_type AS ENUM ('KEYNOTE', 'TALK', 'PANEL', 'WORKSHOP', 'BREAK', 'NETWORKING', 'OTHER');
CREATE TYPE session_status AS ENUM ('SCHEDULED', 'ONGOING', 'COMPLETED', 'CANCELLED');
CREATE TYPE speaker_role AS ENUM ('KEYNOTE_SPEAKER', 'SPEAKER', 'PANELIST', 'MODERATOR', 'HOST');
CREATE TYPE ticket_price_type AS ENUM ('FREE', 'PAID', 'DONATION');
CREATE TYPE ticket_type_status AS ENUM ('DRAFT', 'ON_SALE', 'PAUSED', 'SOLD_OUT', 'ENDED', 'HIDDEN');
CREATE TYPE order_status AS ENUM ('PENDING_PAYMENT', 'PAYMENT_FAILED', 'PAID', 'PARTIALLY_REFUNDED', 'REFUNDED', 'EXPIRED', 'CANCELLED');
CREATE TYPE order_source AS ENUM ('WEB', 'MOBILE', 'ADMIN_MANUAL', 'IMPORT', 'INVITATION', 'WAITLIST');
CREATE TYPE ticket_status AS ENUM ('ISSUED', 'CHECKED_IN', 'TRANSFER_PENDING', 'TRANSFERRED', 'CANCELLED', 'VOIDED', 'NO_SHOW');
CREATE TYPE discount_type AS ENUM ('PERCENTAGE', 'FIXED_AMOUNT');
CREATE TYPE promo_code_status AS ENUM ('ACTIVE', 'PAUSED', 'EXPIRED', 'EXHAUSTED');
CREATE TYPE promo_redemption_status AS ENUM ('RESERVED', 'REDEEMED', 'RELEASED');
CREATE TYPE currency_code AS ENUM ('THB', 'USD');
CREATE TYPE fee_bearer AS ENUM ('ATTENDEE', 'ORGANIZER');
CREATE TYPE payment_provider AS ENUM ('OMISE', 'STRIPE', 'TWO_C_TWO_P', 'MANUAL');
CREATE TYPE payment_method AS ENUM ('PROMPTPAY_QR', 'CREDIT_CARD', 'DEBIT_CARD', 'INTERNET_BANKING', 'MOBILE_BANKING', 'TRUEMONEY', 'BANK_TRANSFER', 'CASH', 'FREE');
CREATE TYPE payment_status AS ENUM ('PENDING', 'PROCESSING', 'SUCCEEDED', 'FAILED', 'EXPIRED', 'CANCELLED');
CREATE TYPE refund_status AS ENUM ('REQUESTED', 'APPROVED', 'REJECTED', 'PROCESSING', 'COMPLETED', 'FAILED');
CREATE TYPE refund_reason AS ENUM ('CUSTOMER_REQUEST', 'EVENT_CANCELLED', 'EVENT_RESCHEDULED', 'DUPLICATE_PAYMENT', 'FRAUD', 'ORGANIZER_DECISION', 'OTHER');
CREATE TYPE refund_initiator AS ENUM ('ATTENDEE', 'ORGANIZER', 'ADMIN', 'SYSTEM');
CREATE TYPE payout_status AS ENUM ('PENDING', 'ON_HOLD', 'PROCESSING', 'PAID', 'FAILED', 'CANCELLED');
CREATE TYPE ledger_entry_type AS ENUM ('SALE', 'REFUND', 'PLATFORM_FEE', 'GATEWAY_FEE', 'PAYOUT', 'ADJUSTMENT');
CREATE TYPE check_in_method AS ENUM ('QR_SCAN', 'MANUAL', 'SELF_KIOSK', 'OFFLINE_SYNC');
CREATE TYPE check_in_result AS ENUM ('SUCCESS', 'ALREADY_CHECKED_IN', 'INVALID_TICKET', 'WRONG_EVENT', 'TICKET_CANCELLED', 'OUTSIDE_TIME_WINDOW', 'NOT_ALLOWED_ZONE');
CREATE TYPE notification_channel AS ENUM ('EMAIL', 'SMS', 'PUSH', 'IN_APP', 'LINE');
CREATE TYPE notification_status AS ENUM ('QUEUED', 'SENDING', 'SENT', 'DELIVERED', 'OPENED', 'FAILED', 'BOUNCED');
CREATE TYPE notification_type AS ENUM ('EMAIL_VERIFICATION', 'PASSWORD_RESET', 'ORDER_CONFIRMATION', 'TICKET_ISSUED', 'PAYMENT_FAILED', 'ORDER_EXPIRED', 'EVENT_REMINDER', 'EVENT_CHANGED', 'EVENT_CANCELLED', 'REFUND_UPDATE', 'WAITLIST_OFFER', 'TRANSFER_REQUEST', 'INVITATION', 'SURVEY_REQUEST', 'EVENT_APPROVAL_RESULT', 'PAYOUT_UPDATE', 'ANNOUNCEMENT', 'TEAM_INVITATION');
CREATE TYPE audit_action AS ENUM ('CREATE', 'UPDATE', 'DELETE', 'APPROVE', 'REJECT', 'SUSPEND', 'RESTORE', 'LOGIN', 'LOGOUT', 'REFUND', 'PAYOUT', 'EXPORT', 'PERMISSION_CHANGE');
CREATE TYPE audit_target_type AS ENUM ('USER', 'ORGANIZATION', 'EVENT', 'TICKET_TYPE', 'ORDER', 'PAYMENT', 'REFUND', 'PAYOUT', 'PROMO_CODE', 'SETTING');
CREATE TYPE transfer_status AS ENUM ('PENDING', 'ACCEPTED', 'DECLINED', 'EXPIRED', 'CANCELLED');
CREATE TYPE waitlist_status AS ENUM ('WAITING', 'OFFERED', 'CONVERTED', 'EXPIRED', 'CANCELLED');
CREATE TYPE enrollment_status AS ENUM ('ENROLLED', 'WAITLISTED', 'CANCELLED', 'ATTENDED', 'ABSENT');
CREATE TYPE announcement_segment AS ENUM ('ALL_ATTENDEES', 'CHECKED_IN', 'NOT_CHECKED_IN', 'BY_TICKET_TYPE', 'CUSTOM_LIST');
CREATE TYPE announcement_status AS ENUM ('DRAFT', 'SCHEDULED', 'SENDING', 'SENT', 'CANCELLED');

-- =====================================================================
-- COMMON FUNCTIONS
-- =====================================================================
CREATE OR REPLACE FUNCTION set_updated_at() RETURNS trigger AS $$
BEGIN
    NEW.updated_at = now();
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

CREATE OR REPLACE FUNCTION reject_modification() RETURNS trigger AS $$
BEGIN
    RAISE EXCEPTION '% is append-only: % not allowed', TG_TABLE_NAME, TG_OP;
END;
$$ LANGUAGE plpgsql;

CREATE SEQUENCE order_code_seq START 1;

-- =====================================================================
-- 1) IDENTITY & ORGANIZATION
-- =====================================================================
CREATE TABLE users (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    email              citext       NOT NULL UNIQUE,
    password_hash      text,
    full_name          varchar(150) NOT NULL,
    phone              varchar(20),
    avatar_url         text,
    system_role        system_role  NOT NULL DEFAULT 'USER',
    status             user_status  NOT NULL DEFAULT 'PENDING_VERIFICATION',
    email_verified_at  timestamptz,
    failed_login_count smallint     NOT NULL DEFAULT 0,
    locked_until       timestamptz,
    last_login_at      timestamptz,
    marketing_opt_in   boolean      NOT NULL DEFAULT false,
    pdpa_consented_at  timestamptz,
    created_at         timestamptz  NOT NULL DEFAULT now(),
    updated_at         timestamptz  NOT NULL DEFAULT now(),
    deleted_at         timestamptz
);
CREATE INDEX idx_users_status ON users (status);

CREATE TABLE auth_tokens (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid            NOT NULL REFERENCES users (id),
    type       auth_token_type NOT NULL,
    token_hash varchar(128)    NOT NULL UNIQUE,
    meta       jsonb,
    expires_at timestamptz     NOT NULL,
    used_at    timestamptz,
    created_at timestamptz     NOT NULL DEFAULT now()
);
CREATE INDEX idx_auth_tokens_user_type ON auth_tokens (user_id, type);

CREATE TABLE refresh_tokens (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id    uuid         NOT NULL REFERENCES users (id),
    family_id  uuid         NOT NULL,
    token_hash varchar(128) NOT NULL UNIQUE,
    user_agent varchar(300),
    ip_address inet,
    expires_at timestamptz  NOT NULL,
    revoked_at timestamptz,
    created_at timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX idx_refresh_tokens_user ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_family ON refresh_tokens (family_id);

CREATE TABLE organizations (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id      uuid         NOT NULL REFERENCES users (id),
    name          varchar(150) NOT NULL,
    slug          varchar(80)  NOT NULL UNIQUE,
    description   text,
    logo_url      text,
    tax_id        varchar(20),
    contact_email varchar(255),
    contact_phone varchar(20),
    created_at    timestamptz  NOT NULL DEFAULT now(),
    updated_at    timestamptz  NOT NULL DEFAULT now(),
    deleted_at    timestamptz
);

CREATE TABLE organization_members (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id uuid              NOT NULL REFERENCES organizations (id),
    user_id         uuid              NOT NULL REFERENCES users (id),
    role            org_member_role   NOT NULL,
    status          membership_status NOT NULL DEFAULT 'ACTIVE',
    created_at      timestamptz       NOT NULL DEFAULT now(),
    UNIQUE (organization_id, user_id)
);
CREATE INDEX idx_org_members_user ON organization_members (user_id);

CREATE TABLE organization_invitations (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id uuid              NOT NULL REFERENCES organizations (id),
    email           varchar(255)      NOT NULL,
    role            org_member_role   NOT NULL,
    token_hash      varchar(128)      NOT NULL UNIQUE,
    status          invitation_status NOT NULL DEFAULT 'SENT',
    invited_by      uuid              NOT NULL REFERENCES users (id),
    expires_at      timestamptz       NOT NULL,
    responded_at    timestamptz,
    created_at      timestamptz       NOT NULL DEFAULT now()
);
CREATE INDEX idx_org_invitations_org_email ON organization_invitations (organization_id, email);

CREATE TABLE organization_bank_accounts (
    id                   uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id      uuid         NOT NULL REFERENCES organizations (id),
    bank_code            varchar(10)  NOT NULL,
    account_name         varchar(150) NOT NULL,
    account_number_enc   text         NOT NULL,
    account_number_last4 varchar(4)   NOT NULL,
    is_default           boolean      NOT NULL DEFAULT false,
    verified_at          timestamptz,
    created_at           timestamptz  NOT NULL DEFAULT now()
);
CREATE INDEX idx_org_bank_accounts_org ON organization_bank_accounts (organization_id);
CREATE UNIQUE INDEX uq_org_bank_accounts_default ON organization_bank_accounts (organization_id) WHERE is_default;

-- =====================================================================
-- 2) EVENT
-- =====================================================================
CREATE TABLE event_categories (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    slug       varchar(60) NOT NULL UNIQUE,
    name_th    varchar(80) NOT NULL,
    name_en    varchar(80),
    sort_order smallint    NOT NULL DEFAULT 0,
    is_active  boolean     NOT NULL DEFAULT true
);

CREATE TABLE venues (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id uuid REFERENCES organizations (id),
    name            varchar(200) NOT NULL,
    address         text,
    province        varchar(80),
    latitude        numeric(9, 6),
    longitude       numeric(9, 6),
    capacity        integer,
    created_at      timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE events (
    id                        uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id           uuid             NOT NULL REFERENCES organizations (id),
    category_id               uuid REFERENCES event_categories (id),
    venue_id                  uuid REFERENCES venues (id),
    created_by                uuid             NOT NULL REFERENCES users (id),
    slug                      varchar(120)     NOT NULL UNIQUE,
    title                     varchar(200)     NOT NULL,
    summary                   varchar(500),
    description               text,
    cover_url                 text,
    type                      event_type       NOT NULL,
    format                    event_format     NOT NULL DEFAULT 'ONSITE',
    visibility                event_visibility NOT NULL DEFAULT 'PUBLIC',
    status                    event_status     NOT NULL DEFAULT 'DRAFT',
    start_at                  timestamptz      NOT NULL,
    end_at                    timestamptz      NOT NULL,
    timezone                  varchar(50)      NOT NULL DEFAULT 'Asia/Bangkok',
    capacity                  integer          NOT NULL,
    location_name             varchar(200),
    location_address          text,
    online_url                text,
    currency                  currency_code    NOT NULL DEFAULT 'THB',
    fee_bearer                fee_bearer       NOT NULL DEFAULT 'ATTENDEE',
    platform_fee_bps          integer          NOT NULL DEFAULT 0,
    max_tickets_per_order     smallint         NOT NULL DEFAULT 10,
    check_in_opens_before_min integer          NOT NULL DEFAULT 120,
    allow_transfer            boolean          NOT NULL DEFAULT false,
    refund_policy             jsonb,
    published_at              timestamptz,
    cancelled_at              timestamptz,
    cancel_reason             text,
    created_at                timestamptz      NOT NULL DEFAULT now(),
    updated_at                timestamptz      NOT NULL DEFAULT now(),
    deleted_at                timestamptz,
    CONSTRAINT chk_events_time CHECK (end_at > start_at),
    CONSTRAINT chk_events_capacity CHECK (capacity > 0)
);
CREATE INDEX idx_events_status_start ON events (status, start_at);
CREATE INDEX idx_events_org_status ON events (organization_id, status);
CREATE INDEX idx_events_category ON events (category_id);
CREATE INDEX idx_events_title_trgm ON events USING gin (title gin_trgm_ops);

CREATE TABLE event_approvals (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id    uuid              NOT NULL REFERENCES events (id),
    reviewer_id uuid              NOT NULL REFERENCES users (id),
    decision    approval_decision NOT NULL,
    reason      text,
    created_at  timestamptz       NOT NULL DEFAULT now()
);
CREATE INDEX idx_event_approvals_event ON event_approvals (event_id);

CREATE TABLE event_change_logs (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id   uuid        NOT NULL REFERENCES events (id),
    changed_by uuid        NOT NULL REFERENCES users (id),
    field      varchar(60) NOT NULL,
    old_value  jsonb,
    new_value  jsonb,
    reason     text,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX idx_event_change_logs_event ON event_change_logs (event_id);

CREATE TABLE speakers (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id uuid         NOT NULL REFERENCES organizations (id),
    name            varchar(150) NOT NULL,
    title           varchar(150),
    bio             text,
    photo_url       text,
    created_at      timestamptz  NOT NULL DEFAULT now()
);

CREATE TABLE event_sessions (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id            uuid           NOT NULL REFERENCES events (id),
    title               varchar(200)   NOT NULL,
    description         text,
    type                session_type   NOT NULL DEFAULT 'TALK',
    status              session_status NOT NULL DEFAULT 'SCHEDULED',
    room                varchar(80),
    start_at            timestamptz    NOT NULL,
    end_at              timestamptz    NOT NULL,
    capacity            integer,
    requires_enrollment boolean        NOT NULL DEFAULT false,
    sort_order          smallint       NOT NULL DEFAULT 0,
    created_at          timestamptz    NOT NULL DEFAULT now(),
    updated_at          timestamptz    NOT NULL DEFAULT now(),
    CONSTRAINT chk_sessions_time CHECK (end_at > start_at),
    CONSTRAINT excl_sessions_room_overlap EXCLUDE USING gist (
        event_id WITH =, room WITH =, tstzrange(start_at, end_at) WITH &&
    ) WHERE (room IS NOT NULL AND status <> 'CANCELLED')
);
CREATE INDEX idx_event_sessions_event_start ON event_sessions (event_id, start_at);

CREATE TABLE session_speakers (
    session_id uuid         NOT NULL REFERENCES event_sessions (id),
    speaker_id uuid         NOT NULL REFERENCES speakers (id),
    role       speaker_role NOT NULL DEFAULT 'SPEAKER',
    PRIMARY KEY (session_id, speaker_id)
);

-- =====================================================================
-- 3) TICKETING
-- =====================================================================
CREATE TABLE ticket_types (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id       uuid               NOT NULL REFERENCES events (id),
    name           varchar(120)       NOT NULL,
    description    text,
    price_type     ticket_price_type  NOT NULL,
    price_satang   integer            NOT NULL DEFAULT 0,
    quota          integer            NOT NULL,
    sold_count     integer            NOT NULL DEFAULT 0,
    reserved_count integer            NOT NULL DEFAULT 0,
    min_per_order  smallint           NOT NULL DEFAULT 1,
    max_per_order  smallint           NOT NULL DEFAULT 10,
    sale_start_at  timestamptz,
    sale_end_at    timestamptz,
    status         ticket_type_status NOT NULL DEFAULT 'DRAFT',
    sort_order     smallint           NOT NULL DEFAULT 0,
    created_at     timestamptz        NOT NULL DEFAULT now(),
    updated_at     timestamptz        NOT NULL DEFAULT now(),
    deleted_at     timestamptz,
    CONSTRAINT chk_ticket_price CHECK (price_satang >= 0 AND (price_type <> 'FREE' OR price_satang = 0)),
    CONSTRAINT chk_ticket_quota CHECK (quota >= 0),
    CONSTRAINT chk_ticket_counts CHECK (sold_count >= 0 AND reserved_count >= 0 AND sold_count + reserved_count <= quota)
);
CREATE INDEX idx_ticket_types_event_status ON ticket_types (event_id, status);

CREATE TABLE promo_codes (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id            uuid              NOT NULL REFERENCES events (id),
    code                varchar(40)       NOT NULL,
    discount_type       discount_type     NOT NULL,
    discount_value      integer           NOT NULL,
    max_discount_satang integer,
    min_order_satang    integer           NOT NULL DEFAULT 0,
    max_redemptions     integer,
    max_per_user        smallint          NOT NULL DEFAULT 1,
    redeemed_count      integer           NOT NULL DEFAULT 0,
    reserved_count      integer           NOT NULL DEFAULT 0,
    valid_from          timestamptz,
    valid_until         timestamptz,
    status              promo_code_status NOT NULL DEFAULT 'ACTIVE',
    created_at          timestamptz       NOT NULL DEFAULT now(),
    CONSTRAINT chk_promo_code_upper CHECK (code = upper(code)),
    UNIQUE (event_id, code)
);

CREATE TABLE promo_code_ticket_types (
    promo_code_id  uuid NOT NULL REFERENCES promo_codes (id),
    ticket_type_id uuid NOT NULL REFERENCES ticket_types (id),
    PRIMARY KEY (promo_code_id, ticket_type_id)
);

CREATE TABLE orders (
    id                     uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code                   varchar(24)   NOT NULL UNIQUE
        DEFAULT ('ORD-' || to_char(now(), 'YYYY') || '-' || lpad(nextval('order_code_seq')::text, 6, '0')),
    event_id               uuid          NOT NULL REFERENCES events (id),
    buyer_id               uuid          NOT NULL REFERENCES users (id),
    status                 order_status  NOT NULL DEFAULT 'PENDING_PAYMENT',
    source                 order_source  NOT NULL DEFAULT 'WEB',
    currency               currency_code NOT NULL DEFAULT 'THB',
    subtotal_satang        integer       NOT NULL,
    discount_satang        integer       NOT NULL DEFAULT 0,
    fee_satang             integer       NOT NULL DEFAULT 0,
    total_satang           integer       NOT NULL,
    promo_code_id          uuid REFERENCES promo_codes (id),
    fee_bearer             fee_bearer    NOT NULL,
    refund_policy_snapshot jsonb,
    buyer_name             varchar(150)  NOT NULL,
    buyer_email            varchar(255)  NOT NULL,
    buyer_phone            varchar(20),
    idempotency_key        varchar(80)   NOT NULL UNIQUE,
    utm                    jsonb,
    expires_at             timestamptz   NOT NULL DEFAULT (now() + interval '15 minutes'),
    paid_at                timestamptz,
    cancelled_at           timestamptz,
    created_at             timestamptz   NOT NULL DEFAULT now(),
    updated_at             timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT chk_orders_total CHECK (total_satang = subtotal_satang - discount_satang + fee_satang)
);
CREATE INDEX idx_orders_status_expires ON orders (status, expires_at);
CREATE INDEX idx_orders_event_status ON orders (event_id, status);
CREATE INDEX idx_orders_buyer_created ON orders (buyer_id, created_at);

CREATE TABLE order_items (
    id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id          uuid         NOT NULL REFERENCES orders (id),
    ticket_type_id    uuid         NOT NULL REFERENCES ticket_types (id),
    ticket_type_name  varchar(120) NOT NULL,
    unit_price_satang integer      NOT NULL,
    quantity          smallint     NOT NULL,
    line_total_satang integer      NOT NULL,
    CONSTRAINT chk_order_items_qty CHECK (quantity > 0),
    CONSTRAINT chk_order_items_total CHECK (line_total_satang = unit_price_satang * quantity)
);
CREATE INDEX idx_order_items_order ON order_items (order_id);
CREATE INDEX idx_order_items_ticket_type ON order_items (ticket_type_id);

CREATE TABLE tickets (
    id             uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    order_item_id  uuid          NOT NULL REFERENCES order_items (id),
    event_id       uuid          NOT NULL REFERENCES events (id),
    ticket_type_id uuid          NOT NULL REFERENCES ticket_types (id),
    owner_user_id  uuid REFERENCES users (id),
    holder_name    varchar(150)  NOT NULL,
    holder_email   varchar(255)  NOT NULL,
    code           varchar(40)   NOT NULL UNIQUE,
    qr_version     integer       NOT NULL DEFAULT 1,
    status         ticket_status NOT NULL DEFAULT 'ISSUED',
    custom_answers jsonb,
    issued_at      timestamptz   NOT NULL DEFAULT now(),
    checked_in_at  timestamptz,
    cancelled_at   timestamptz
);
CREATE INDEX idx_tickets_event_status ON tickets (event_id, status);
CREATE INDEX idx_tickets_order_item ON tickets (order_item_id);
CREATE INDEX idx_tickets_owner ON tickets (owner_user_id);
CREATE INDEX idx_tickets_event_email ON tickets (event_id, holder_email);

CREATE TABLE promo_redemptions (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    promo_code_id   uuid                    NOT NULL REFERENCES promo_codes (id),
    order_id        uuid                    NOT NULL REFERENCES orders (id),
    user_id         uuid                    NOT NULL REFERENCES users (id),
    status          promo_redemption_status NOT NULL DEFAULT 'RESERVED',
    discount_satang integer                 NOT NULL,
    created_at      timestamptz             NOT NULL DEFAULT now(),
    UNIQUE (promo_code_id, order_id)
);
CREATE INDEX idx_promo_redemptions_user ON promo_redemptions (promo_code_id, user_id);

-- =====================================================================
-- 4) PAYMENT & FINANCE
-- =====================================================================
CREATE TABLE payments (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id        uuid             NOT NULL REFERENCES orders (id),
    provider        payment_provider NOT NULL,
    method          payment_method   NOT NULL,
    status          payment_status   NOT NULL DEFAULT 'PENDING',
    amount_satang   integer          NOT NULL,
    currency        currency_code    NOT NULL DEFAULT 'THB',
    provider_ref    varchar(120),
    payment_url     text,
    qr_payload      text,
    failure_code    varchar(60),
    failure_message text,
    expires_at      timestamptz,
    paid_at         timestamptz,
    created_at      timestamptz      NOT NULL DEFAULT now(),
    updated_at      timestamptz      NOT NULL DEFAULT now(),
    UNIQUE (provider, provider_ref)
);
CREATE INDEX idx_payments_order_status ON payments (order_id, status);

CREATE TABLE payment_webhook_events (
    id                uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    provider          payment_provider NOT NULL,
    provider_event_id varchar(120)     NOT NULL,
    event_type        varchar(80)      NOT NULL,
    payload           jsonb            NOT NULL,
    signature_valid   boolean          NOT NULL,
    processed_at      timestamptz,
    processing_error  text,
    received_at       timestamptz      NOT NULL DEFAULT now(),
    UNIQUE (provider, provider_event_id)
);

CREATE TABLE refunds (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    order_id      uuid             NOT NULL REFERENCES orders (id),
    payment_id    uuid             NOT NULL REFERENCES payments (id),
    status        refund_status    NOT NULL DEFAULT 'REQUESTED',
    reason        refund_reason    NOT NULL,
    initiated_by  refund_initiator NOT NULL,
    requested_by  uuid REFERENCES users (id),
    amount_satang integer          NOT NULL,
    currency      currency_code    NOT NULL DEFAULT 'THB',
    provider_ref  varchar(120),
    note          text,
    processed_at  timestamptz,
    created_at    timestamptz      NOT NULL DEFAULT now(),
    updated_at    timestamptz      NOT NULL DEFAULT now(),
    CONSTRAINT chk_refunds_amount CHECK (amount_satang > 0)
);
CREATE INDEX idx_refunds_order ON refunds (order_id);
CREATE INDEX idx_refunds_status_created ON refunds (status, created_at);

CREATE TABLE refund_tickets (
    refund_id uuid NOT NULL REFERENCES refunds (id),
    ticket_id uuid NOT NULL REFERENCES tickets (id),
    PRIMARY KEY (refund_id, ticket_id)
);

CREATE TABLE payouts (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     uuid          NOT NULL REFERENCES organizations (id),
    event_id            uuid          NOT NULL REFERENCES events (id),
    bank_account_id     uuid REFERENCES organization_bank_accounts (id),
    status              payout_status NOT NULL DEFAULT 'PENDING',
    gross_satang        bigint        NOT NULL,
    refund_satang       bigint        NOT NULL DEFAULT 0,
    platform_fee_satang bigint        NOT NULL DEFAULT 0,
    gateway_fee_satang  bigint        NOT NULL DEFAULT 0,
    net_satang          bigint        NOT NULL,
    currency            currency_code NOT NULL DEFAULT 'THB',
    scheduled_for       date          NOT NULL,
    approved_by         uuid REFERENCES users (id),
    hold_reason         text,
    provider_ref        varchar(120),
    paid_at             timestamptz,
    created_at          timestamptz   NOT NULL DEFAULT now(),
    updated_at          timestamptz   NOT NULL DEFAULT now(),
    CONSTRAINT chk_payouts_net CHECK (net_satang = gross_satang - refund_satang - platform_fee_satang - gateway_fee_satang)
);
CREATE INDEX idx_payouts_status_scheduled ON payouts (status, scheduled_for);
CREATE INDEX idx_payouts_org_event ON payouts (organization_id, event_id);

CREATE TABLE ledger_entries (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id uuid REFERENCES organizations (id),
    event_id        uuid REFERENCES events (id),
    order_id        uuid REFERENCES orders (id),
    payment_id      uuid REFERENCES payments (id),
    refund_id       uuid REFERENCES refunds (id),
    payout_id       uuid REFERENCES payouts (id),
    type            ledger_entry_type NOT NULL,
    amount_satang   bigint            NOT NULL,
    currency        currency_code     NOT NULL DEFAULT 'THB',
    description     varchar(200),
    created_at      timestamptz       NOT NULL DEFAULT now()
);
CREATE INDEX idx_ledger_event_type ON ledger_entries (event_id, type);
CREATE INDEX idx_ledger_order ON ledger_entries (order_id);

-- =====================================================================
-- 5) ON-SITE
-- =====================================================================
CREATE TABLE check_ins (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id   uuid REFERENCES tickets (id),
    event_id    uuid            NOT NULL REFERENCES events (id),
    session_id  uuid REFERENCES event_sessions (id),
    scanned_by  uuid            NOT NULL REFERENCES users (id),
    method      check_in_method NOT NULL,
    result      check_in_result NOT NULL,
    client_uuid uuid UNIQUE,
    device_id   varchar(80),
    note        varchar(200),
    scanned_at  timestamptz     NOT NULL DEFAULT now()
);
CREATE INDEX idx_check_ins_event_scanned ON check_ins (event_id, scanned_at);
CREATE INDEX idx_check_ins_ticket_result ON check_ins (ticket_id, result);
CREATE UNIQUE INDEX uq_check_ins_main_success ON check_ins (ticket_id)
    WHERE result = 'SUCCESS' AND session_id IS NULL;
CREATE UNIQUE INDEX uq_check_ins_session_success ON check_ins (ticket_id, session_id)
    WHERE result = 'SUCCESS' AND session_id IS NOT NULL;

-- =====================================================================
-- 6) NOTIFICATION
-- =====================================================================
CREATE TABLE notification_templates (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    type       notification_type    NOT NULL,
    channel    notification_channel NOT NULL,
    locale     varchar(5)           NOT NULL DEFAULT 'th',
    subject    varchar(200),
    body       text                 NOT NULL,
    is_active  boolean              NOT NULL DEFAULT true,
    updated_at timestamptz          NOT NULL DEFAULT now(),
    UNIQUE (type, channel, locale)
);

CREATE TABLE notifications (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id             uuid REFERENCES users (id),
    event_id            uuid REFERENCES events (id),
    type                notification_type    NOT NULL,
    channel             notification_channel NOT NULL,
    status              notification_status  NOT NULL DEFAULT 'QUEUED',
    to_address          varchar(255)         NOT NULL,
    subject             varchar(200),
    body                text,
    payload             jsonb,
    attempts            smallint             NOT NULL DEFAULT 0,
    next_attempt_at     timestamptz,
    provider_message_id varchar(120),
    error               text,
    sent_at             timestamptz,
    created_at          timestamptz          NOT NULL DEFAULT now()
);
CREATE INDEX idx_notifications_status_next ON notifications (status, next_attempt_at);
CREATE INDEX idx_notifications_event_type ON notifications (event_id, type);
CREATE INDEX idx_notifications_user ON notifications (user_id);

-- =====================================================================
-- 7) ADMIN & SYSTEM
-- =====================================================================
CREATE TABLE audit_logs (
    id          uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_id    uuid REFERENCES users (id),
    action      audit_action      NOT NULL,
    target_type audit_target_type NOT NULL,
    target_id   uuid,
    before_data jsonb,
    after_data  jsonb,
    ip_address  inet,
    user_agent  varchar(300),
    created_at  timestamptz       NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_logs_target ON audit_logs (target_type, target_id, created_at);
CREATE INDEX idx_audit_logs_actor ON audit_logs (actor_id, created_at);

CREATE TABLE system_settings (
    key        varchar(80) PRIMARY KEY,
    value      jsonb       NOT NULL,
    updated_by uuid REFERENCES users (id),
    updated_at timestamptz NOT NULL DEFAULT now()
);

-- =====================================================================
-- V1.1 TABLES
-- =====================================================================
CREATE TABLE waitlist_entries (
    id                 uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id           uuid            NOT NULL REFERENCES events (id),
    ticket_type_id     uuid            NOT NULL REFERENCES ticket_types (id),
    user_id            uuid            NOT NULL REFERENCES users (id),
    quantity           smallint        NOT NULL DEFAULT 1,
    status             waitlist_status NOT NULL DEFAULT 'WAITING',
    offered_at         timestamptz,
    offer_expires_at   timestamptz,
    converted_order_id uuid REFERENCES orders (id),
    created_at         timestamptz     NOT NULL DEFAULT now()
);
CREATE INDEX idx_waitlist_queue ON waitlist_entries (ticket_type_id, status, created_at);
CREATE UNIQUE INDEX uq_waitlist_active ON waitlist_entries (ticket_type_id, user_id)
    WHERE status IN ('WAITING', 'OFFERED');

CREATE TABLE ticket_transfers (
    id            uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    ticket_id     uuid            NOT NULL REFERENCES tickets (id),
    from_user_id  uuid            NOT NULL REFERENCES users (id),
    to_email      varchar(255)    NOT NULL,
    to_user_id    uuid REFERENCES users (id),
    new_ticket_id uuid REFERENCES tickets (id),
    token_hash    varchar(128)    NOT NULL UNIQUE,
    status        transfer_status NOT NULL DEFAULT 'PENDING',
    expires_at    timestamptz     NOT NULL,
    responded_at  timestamptz,
    created_at    timestamptz     NOT NULL DEFAULT now()
);
CREATE INDEX idx_ticket_transfers_ticket ON ticket_transfers (ticket_id);

CREATE TABLE event_invitations (
    id                  uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id            uuid              NOT NULL REFERENCES events (id),
    ticket_type_id      uuid REFERENCES ticket_types (id),
    email               varchar(255)      NOT NULL,
    guest_name          varchar(150),
    token_hash          varchar(128)      NOT NULL UNIQUE,
    status              invitation_status NOT NULL DEFAULT 'SENT',
    plus_ones_allowed   smallint          NOT NULL DEFAULT 0,
    plus_ones_confirmed smallint          NOT NULL DEFAULT 0,
    expires_at          timestamptz,
    responded_at        timestamptz,
    created_at          timestamptz       NOT NULL DEFAULT now(),
    UNIQUE (event_id, email)
);

CREATE TABLE session_enrollments (
    id         uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id uuid              NOT NULL REFERENCES event_sessions (id),
    ticket_id  uuid              NOT NULL REFERENCES tickets (id),
    status     enrollment_status NOT NULL DEFAULT 'ENROLLED',
    created_at timestamptz       NOT NULL DEFAULT now(),
    UNIQUE (session_id, ticket_id)
);

CREATE TABLE announcements (
    id              uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    event_id        uuid                   NOT NULL REFERENCES events (id),
    created_by      uuid                   NOT NULL REFERENCES users (id),
    ticket_type_id  uuid REFERENCES ticket_types (id),
    segment         announcement_segment   NOT NULL,
    channels        notification_channel[] NOT NULL,
    subject         varchar(200),
    body            text                   NOT NULL,
    is_marketing    boolean                NOT NULL DEFAULT false,
    status          announcement_status    NOT NULL DEFAULT 'DRAFT',
    scheduled_at    timestamptz,
    sent_at         timestamptz,
    recipient_count integer,
    created_at      timestamptz            NOT NULL DEFAULT now()
);
CREATE INDEX idx_announcements_event_status ON announcements (event_id, status);

-- =====================================================================
-- TRIGGERS
-- =====================================================================
DO $$
DECLARE t text;
BEGIN
    FOR t IN
        SELECT table_name FROM information_schema.columns
        WHERE table_schema = current_schema() AND column_name = 'updated_at'
          AND table_name IN (SELECT table_name FROM information_schema.tables WHERE table_type = 'BASE TABLE')
          AND table_name <> 'flyway_schema_history'
    LOOP
        EXECUTE format('CREATE TRIGGER trg_%I_updated_at BEFORE UPDATE ON %I FOR EACH ROW EXECUTE FUNCTION set_updated_at()', t, t);
    END LOOP;
END $$;

CREATE TRIGGER trg_audit_logs_immutable BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION reject_modification();
CREATE TRIGGER trg_ledger_entries_immutable BEFORE UPDATE OR DELETE ON ledger_entries
    FOR EACH ROW EXECUTE FUNCTION reject_modification();

-- =====================================================================
-- ATOMIC TICKET QUOTA FUNCTIONS
-- =====================================================================
-- Returns true if reserved; false if quota insufficient or not on sale.
CREATE OR REPLACE FUNCTION reserve_ticket_quota(p_ticket_type_id uuid, p_qty integer) RETURNS boolean AS $$
DECLARE n integer;
BEGIN
    UPDATE ticket_types
       SET reserved_count = reserved_count + p_qty
     WHERE id = p_ticket_type_id
       AND status = 'ON_SALE'
       AND sold_count + reserved_count + p_qty <= quota;
    GET DIAGNOSTICS n = ROW_COUNT;
    RETURN n = 1;
END;
$$ LANGUAGE plpgsql;

-- reserved -> sold
CREATE OR REPLACE FUNCTION confirm_ticket_quota(p_ticket_type_id uuid, p_qty integer) RETURNS boolean AS $$
DECLARE n integer;
BEGIN
    UPDATE ticket_types
       SET reserved_count = reserved_count - p_qty,
           sold_count = sold_count + p_qty
     WHERE id = p_ticket_type_id AND reserved_count >= p_qty;
    GET DIAGNOSTICS n = ROW_COUNT;
    RETURN n = 1;
END;
$$ LANGUAGE plpgsql;

-- release reservation
CREATE OR REPLACE FUNCTION release_ticket_quota(p_ticket_type_id uuid, p_qty integer) RETURNS boolean AS $$
DECLARE n integer;
BEGIN
    UPDATE ticket_types
       SET reserved_count = reserved_count - p_qty
     WHERE id = p_ticket_type_id AND reserved_count >= p_qty;
    GET DIAGNOSTICS n = ROW_COUNT;
    RETURN n = 1;
END;
$$ LANGUAGE plpgsql;
