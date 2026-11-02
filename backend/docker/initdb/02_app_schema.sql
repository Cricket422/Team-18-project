-- Website data (PostgreSQL): accounts, saved computers/apps, feedback.
-- Lives in its own schema next to `catalogue`, with foreign keys into it. The catalogue reload never touches these tables.

CREATE SCHEMA IF NOT EXISTS app;
SET search_path = app, catalogue;

-- keeps updated_at current on any table that has one
CREATE OR REPLACE FUNCTION app.set_updated_at() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN NEW.updated_at := now(); RETURN NEW; END $$;

-- ============================================================ accounts
CREATE TABLE app.user_account (
    user_id            bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email              text NOT NULL CHECK (position('@' IN email) > 1),
    password_hash      text NOT NULL,                 -- argon2/bcrypt hash from the web framework; never the password
    display_name       text NOT NULL CHECK (length(display_name) BETWEEN 1 AND 60),
    role               text NOT NULL DEFAULT 'user' CHECK (role IN ('user', 'admin')),
    is_active          boolean NOT NULL DEFAULT true, -- false = suspended/closed; rows kept so feedback stays intact
    email_verified_at  timestamptz,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    last_login_at      timestamptz,
    must_change_password boolean NOT NULL DEFAULT false,      -- true after an admin resets the password
    sessions_valid_from  timestamptz                         -- logins from before this are ended (password change
                                                              -- or reset, suspension, role or email change). Set by
                                                              -- the app with its own clock; NULL = no cut-off.
);
CREATE UNIQUE INDEX ux_user_email ON app.user_account (lower(email));
CREATE TRIGGER trg_user_updated BEFORE UPDATE ON app.user_account FOR EACH ROW EXECUTE FUNCTION app.set_updated_at();

-- one-time tokens for email verification and password reset (store a hash of the token, not the token)
CREATE TABLE app.auth_token (
    token_id    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     bigint NOT NULL REFERENCES app.user_account(user_id) ON DELETE CASCADE,
    purpose     text   NOT NULL CHECK (purpose IN ('verify_email', 'reset_password')),
    token_hash  text   NOT NULL UNIQUE,
    expires_at  timestamptz NOT NULL,
    used_at     timestamptz,
    created_at  timestamptz NOT NULL DEFAULT now()
);

-- ============================================================ "my computers" and "software I use"
-- The computers a user owns (query 2/3 input). ram_gb / storage_gb record upgrades the user has already made.
CREATE TABLE app.user_computer (
    user_computer_id  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id           bigint NOT NULL REFERENCES app.user_account(user_id) ON DELETE CASCADE,
    computer_id       text   NOT NULL REFERENCES catalogue.computer(computer_id),
    nickname          text CHECK (length(nickname) <= 60),
    ram_gb            numeric(6,2) CHECK (ram_gb > 0),       -- NULL = as shipped
    storage_gb        numeric(8,2) CHECK (storage_gb > 0),   -- NULL = as shipped
    is_primary        boolean NOT NULL DEFAULT false,
    added_at          timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_user_computer_user ON app.user_computer (user_id);
CREATE UNIQUE INDEX ux_user_primary_computer ON app.user_computer (user_id) WHERE is_primary;   -- at most one primary

-- The software a user wants to use (query 1 input)
CREATE TABLE app.user_app (
    user_id   bigint  NOT NULL REFERENCES app.user_account(user_id) ON DELETE CASCADE,
    app_id    integer NOT NULL REFERENCES catalogue.application(app_id),
    added_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, app_id)
);

-- ============================================================ feedback
CREATE TABLE app.feedback (
    feedback_id        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id            bigint REFERENCES app.user_account(user_id) ON DELETE SET NULL,   -- NULL = sent while logged out
    contact_email      text,                                                             -- optional, for logged-out senders
    category           text NOT NULL CHECK (category IN ('incorrect_result', 'missing_software', 'missing_computer',
                                                           'data_error', 'website_bug', 'suggestion', 'other')),
    -- optional links to what the feedback is about
    computer_id        text    REFERENCES catalogue.computer(computer_id),
    app_id             integer REFERENCES catalogue.application(app_id),
    os                 text CHECK (os IN ('Windows', 'macOS', 'Linux')),
    subject            text NOT NULL CHECK (length(subject) BETWEEN 3 AND 200),
    message            text NOT NULL CHECK (length(message) BETWEEN 1 AND 5000),
    page_url           text,
    -- admin workflow
    status             text NOT NULL DEFAULT 'new' CHECK (status IN ('new', 'in_review', 'resolved', 'dismissed')),
    priority           text NOT NULL DEFAULT 'normal' CHECK (priority IN ('low', 'normal', 'high')),
    assigned_admin_id  bigint REFERENCES app.user_account(user_id),
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    resolved_at        timestamptz,
    CHECK (os IS NULL OR app_id IS NOT NULL),
    CHECK ((status IN ('resolved', 'dismissed')) = (resolved_at IS NOT NULL))
);
CREATE INDEX ix_feedback_queue ON app.feedback (status, priority, created_at);
CREATE INDEX ix_feedback_user  ON app.feedback (user_id);
CREATE TRIGGER trg_feedback_updated BEFORE UPDATE ON app.feedback FOR EACH ROW EXECUTE FUNCTION app.set_updated_at();

-- Replies to the sender and internal admin notes
CREATE TABLE app.feedback_comment (
    comment_id   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    feedback_id  bigint NOT NULL REFERENCES app.feedback(feedback_id) ON DELETE CASCADE,
    author_id    bigint NOT NULL REFERENCES app.user_account(user_id),
    body         text   NOT NULL CHECK (length(body) BETWEEN 1 AND 5000),
    is_internal  boolean NOT NULL DEFAULT false,      -- true = visible to admins only
    created_at   timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_comment_feedback ON app.feedback_comment (feedback_id, created_at);

-- Only admins can be assigned feedback or write internal notes
CREATE OR REPLACE FUNCTION app.require_admin() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE uid bigint;
BEGIN
    IF TG_TABLE_NAME = 'feedback' THEN uid := NEW.assigned_admin_id;
    ELSIF NEW.is_internal THEN uid := NEW.author_id;
    END IF;
    IF uid IS NOT NULL AND NOT EXISTS (SELECT 1 FROM app.user_account WHERE user_id = uid AND role = 'admin') THEN
        RAISE EXCEPTION 'user % is not an admin', uid;
    END IF;
    RETURN NEW;
END $$;
CREATE TRIGGER trg_feedback_admin BEFORE INSERT OR UPDATE OF assigned_admin_id ON app.feedback
    FOR EACH ROW EXECUTE FUNCTION app.require_admin();
CREATE TRIGGER trg_comment_admin BEFORE INSERT ON app.feedback_comment
    FOR EACH ROW EXECUTE FUNCTION app.require_admin();

-- ============================================================ hardware submissions
-- Computers admins want added to the catalogue. The website can't write the catalogue (only the data pipeline can,
-- because the pipeline also works out which apps each computer runs), so entries wait here:
--   draft     being written; may be incomplete
--   approved  passed every check (HardwareEntryValidator); edit it and it goes back to draft
--   imported  the pipeline has added it: computer_id is the catalogue computer it became
-- Approved entries go to the pipeline as an export file (GET /api/admin/hardware/export), and the pipeline checks
-- them again before importing (pipeline_source/computers/import_submissions.py).
CREATE TABLE app.hardware_submission (
    submission_id  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    model          text   NOT NULL CHECK (length(model) BETWEEN 1 AND 150),
    entry          jsonb  NOT NULL,          -- the computer's specs, in the shape of the API's HardwareEntry
    status         text   NOT NULL DEFAULT 'draft' CHECK (status IN ('draft', 'approved', 'imported')),
    created_by     bigint NOT NULL REFERENCES app.user_account(user_id),
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_by     bigint NOT NULL REFERENCES app.user_account(user_id),
    updated_at     timestamptz NOT NULL DEFAULT now(),
    approved_by    bigint REFERENCES app.user_account(user_id),
    approved_at    timestamptz,
    computer_id    text   REFERENCES catalogue.computer(computer_id),
    imported_at    timestamptz,
    CHECK ((status IN ('approved', 'imported')) = (approved_by IS NOT NULL AND approved_at IS NOT NULL)),
    CHECK ((status = 'imported') = (computer_id IS NOT NULL AND imported_at IS NOT NULL))
);
CREATE UNIQUE INDEX ux_submission_model ON app.hardware_submission (lower(model));
CREATE INDEX ix_submission_status ON app.hardware_submission (status, updated_at);

-- ============================================================ admin audit log
-- One row per admin action on an account or a hardware submission. Append-only: 04_roles.sql lets the
-- website add rows but not change or delete them, so the history can't be quietly rewritten.
CREATE TABLE app.admin_audit_log (
    audit_id        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    admin_id        bigint NOT NULL REFERENCES app.user_account(user_id),
    action          text   NOT NULL CHECK (action IN ('suspend', 'reactivate', 'role_change', 'password_reset',
                                                      'account_edit', 'hardware_create', 'hardware_update',
                                                      'hardware_approve', 'hardware_delete', 'hardware_export')),
    target_user_id  bigint REFERENCES app.user_account(user_id),
    submission_id   bigint,                  -- a hardware submission; no foreign key, so deleting a draft never
                                             -- changes the log
    details         text   CHECK (length(details) <= 2000),
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_target ON app.admin_audit_log (target_user_id, created_at);
CREATE INDEX ix_audit_time   ON app.admin_audit_log (created_at);
