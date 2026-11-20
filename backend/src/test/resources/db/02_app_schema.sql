-- Website data (PostgreSQL): accounts, saved computers/apps/PC builds, feedback.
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
    is_active          boolean NOT NULL DEFAULT true, -- false = suspended/closed/deleted; rows kept so feedback stays intact
    email_verified_at  timestamptz,
    created_at         timestamptz NOT NULL DEFAULT now(),
    updated_at         timestamptz NOT NULL DEFAULT now(),
    last_login_at      timestamptz,
    must_change_password boolean NOT NULL DEFAULT false,      -- true after an admin resets the password
    sessions_valid_from  timestamptz,                        -- logins from before this are ended (password change
                                                              -- or reset, suspension, role or email change). Set by
                                                              -- the app with its own clock; NULL = no cut-off.
    -- Set when the account was deleted (UK GDPR erasure): the row stays, so feedback and the audit log still point
    -- somewhere, but the email, name and password are replaced and everything the user saved is deleted.
    erased_at          timestamptz,
    -- true when the user deactivated the account themselves (they can reactivate it by logging in again); false when
    -- it's active, suspended by an admin, or deleted
    deactivated_by_user boolean NOT NULL DEFAULT false,
    CHECK (erased_at IS NULL OR NOT is_active),
    CHECK (NOT deactivated_by_user OR (NOT is_active AND erased_at IS NULL))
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
CREATE UNIQUE INDEX ux_user_computer ON app.user_computer (user_id, computer_id);   -- each model once per user
CREATE UNIQUE INDEX ux_user_primary_computer ON app.user_computer (user_id) WHERE is_primary;   -- at most one primary

-- The software a user wants to use (query 1 input)
CREATE TABLE app.user_app (
    user_id   bigint  NOT NULL REFERENCES app.user_account(user_id) ON DELETE CASCADE,
    app_id    integer NOT NULL REFERENCES catalogue.application(app_id),
    added_at  timestamptz NOT NULL DEFAULT now(),
    PRIMARY KEY (user_id, app_id)
);

-- ============================================================ saved PC builds
-- A build the user put together in the PC builder (or saved from a suggestion). Its parts point at catalogue.part,
-- which the parts reload never deletes from (dropped parts are only retired), so a saved build always resolves.
CREATE TABLE app.saved_build (
    build_id    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     bigint NOT NULL REFERENCES app.user_account(user_id) ON DELETE CASCADE,
    name        text   NOT NULL CHECK (length(btrim(name)) BETWEEN 1 AND 60),
    created_at  timestamptz NOT NULL DEFAULT now(),
    updated_at  timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_saved_build_user ON app.saved_build (user_id);
CREATE TRIGGER trg_saved_build_updated BEFORE UPDATE ON app.saved_build FOR EACH ROW EXECUTE FUNCTION app.set_updated_at();

-- One row per part. slot is the part's type, and the foreign key on (part_id, slot) makes the database itself refuse,
-- say, a graphics card saved as the CPU. Only RAM and storage can have more than one (position 0, 1, ...).
CREATE TABLE app.saved_build_part (
    build_id  bigint   NOT NULL REFERENCES app.saved_build(build_id) ON DELETE CASCADE,
    slot      text     NOT NULL,
    position  smallint NOT NULL DEFAULT 0 CHECK (position >= 0 AND (position = 0 OR slot IN ('ram', 'storage'))),
    part_id   uuid     NOT NULL,
    PRIMARY KEY (build_id, slot, position),
    FOREIGN KEY (part_id, slot) REFERENCES catalogue.part (part_id, part_type)
);

-- What changed in a saved build, and when: one row per change, so a user can see their upgrades over time (and which
-- old part came out, e.g. to sell it). Kept with the build, and deleted with it.
CREATE TABLE app.saved_build_change (
    change_id    bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    build_id     bigint NOT NULL REFERENCES app.saved_build(build_id) ON DELETE CASCADE,
    changed_at   timestamptz NOT NULL DEFAULT now(),
    change       text NOT NULL CHECK (change IN ('created', 'renamed', 'added', 'removed', 'replaced')),
    slot         text CHECK (slot IN ('cpu', 'motherboard', 'ram', 'gpu', 'psu', 'case', 'cooler', 'storage')),
    old_part_id  uuid REFERENCES catalogue.part(part_id),
    new_part_id  uuid REFERENCES catalogue.part(part_id),
    old_name     text,
    new_name     text,
    CHECK (CASE change
             WHEN 'created'  THEN new_name IS NOT NULL AND slot IS NULL
             WHEN 'renamed'  THEN old_name IS NOT NULL AND new_name IS NOT NULL AND slot IS NULL
             WHEN 'added'    THEN slot IS NOT NULL AND new_part_id IS NOT NULL AND old_part_id IS NULL
             WHEN 'removed'  THEN slot IS NOT NULL AND old_part_id IS NOT NULL AND new_part_id IS NULL
             WHEN 'replaced' THEN slot IS NOT NULL AND old_part_id IS NOT NULL AND new_part_id IS NOT NULL
           END)
);
CREATE INDEX ix_saved_build_change_build ON app.saved_build_change (build_id);

-- ============================================================ wishlist
-- PC parts a user likes and might buy later, each with an optional note. Like saved builds, the parts point at
-- catalogue.part, which the parts reload never deletes from, so an item always resolves (a dropped part is retired).
CREATE TABLE app.wishlist_item (
    item_id   bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id   bigint NOT NULL REFERENCES app.user_account(user_id) ON DELETE CASCADE,
    part_id   uuid   NOT NULL REFERENCES catalogue.part(part_id),
    note      text   CHECK (note IS NULL OR length(note) BETWEEN 1 AND 200),
    added_at  timestamptz NOT NULL DEFAULT now(),
    UNIQUE (user_id, part_id)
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
    -- true once the sender deleted their account: the obvious personal details were blanked automatically, and an
    -- admin should check the rest of the text (then set it back to false)
    privacy_check_needed boolean NOT NULL DEFAULT false,
    CHECK (os IS NULL OR app_id IS NOT NULL),
    CHECK ((status IN ('resolved', 'dismissed')) = (resolved_at IS NOT NULL))
);
CREATE INDEX ix_feedback_queue ON app.feedback (status, priority, created_at);
CREATE INDEX ix_feedback_user  ON app.feedback (user_id);
CREATE INDEX ix_feedback_privacy ON app.feedback (created_at) WHERE privacy_check_needed;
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

-- Software admins want added to the catalogue, or changes to an app already in it. Same workflow as hardware:
--   draft     being written; may be incomplete
--   approved  passed every check (SoftwareEntryValidator); edit it and it goes back to draft
--   imported  the pipeline has applied it: app_id is the catalogue app (for a new app, set once it's imported)
-- kind = 'new' adds an app; kind = 'edit' replaces an existing app's requirements (app_id says which, and the name
-- can't change, because the pipeline gives each app its ID by name). Approved entries go to the pipeline as an export
-- file (GET /api/admin/software/export), checked again by pipeline_source/software/import_software.py.
-- Only one open (draft or approved) submission per app name, so two changes to the same app can't race.
CREATE TABLE app.software_submission (
    submission_id  bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    kind           text   NOT NULL CHECK (kind IN ('new', 'edit')),
    app_name       text   NOT NULL CHECK (length(app_name) BETWEEN 1 AND 80),
    app_id         integer,                  -- no foreign key: a draft may name an app that doesn't exist yet
    entry          jsonb  NOT NULL,          -- in the shape of the API's SoftwareEntry
    status         text   NOT NULL DEFAULT 'draft' CHECK (status IN ('draft', 'approved', 'imported')),
    created_by     bigint NOT NULL REFERENCES app.user_account(user_id),
    created_at     timestamptz NOT NULL DEFAULT now(),
    updated_by     bigint NOT NULL REFERENCES app.user_account(user_id),
    updated_at     timestamptz NOT NULL DEFAULT now(),
    approved_by    bigint REFERENCES app.user_account(user_id),
    approved_at    timestamptz,
    imported_at    timestamptz,
    CHECK ((status IN ('approved', 'imported')) = (approved_by IS NOT NULL AND approved_at IS NOT NULL)),
    CHECK ((status = 'imported') = (imported_at IS NOT NULL)),
    CHECK (status <> 'imported' OR app_id IS NOT NULL)
);
CREATE UNIQUE INDEX ux_software_open_name ON app.software_submission (lower(app_name)) WHERE status <> 'imported';
CREATE INDEX ix_software_status ON app.software_submission (status, updated_at);

-- ============================================================ admin audit log
-- One row per admin action on an account or a hardware or software submission. Append-only: 04_roles.sql lets the
-- website add rows but not change or delete them, so the history can't be quietly rewritten.
CREATE TABLE app.admin_audit_log (
    audit_id        bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    admin_id        bigint NOT NULL REFERENCES app.user_account(user_id),
    action          text   NOT NULL CHECK (action IN ('suspend', 'reactivate', 'role_change', 'password_reset',
                                                      'account_edit', 'hardware_create', 'hardware_update',
                                                      'hardware_approve', 'hardware_delete', 'hardware_export',
                                                      'software_create', 'software_update', 'software_approve',
                                                      'software_delete', 'software_export', 'account_delete')),
    target_user_id  bigint REFERENCES app.user_account(user_id),
    submission_id   bigint,                  -- a hardware or software submission (the action says which); no
                                             -- foreign key, so deleting a draft never
                                             -- changes the log
    details         text   CHECK (length(details) <= 2000),
    created_at      timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX ix_audit_target ON app.admin_audit_log (target_user_id, created_at);
CREATE INDEX ix_audit_time   ON app.admin_audit_log (created_at);

-- The one change the log allows: when an account is deleted, entries about it whose details could hold its personal
-- data (an old name or email from an edit, a suspension reason) have those details replaced. The website can't
-- UPDATE the log itself (04_roles.sql), so this runs with its owner's rights, and it can only do this one thing.
CREATE OR REPLACE FUNCTION app.erase_audit_details(erased_user bigint) RETURNS integer
LANGUAGE plpgsql SECURITY DEFINER SET search_path = app, pg_temp AS $$
DECLARE changed integer;
BEGIN
    IF NOT EXISTS (SELECT 1 FROM app.user_account WHERE user_id = erased_user AND erased_at IS NOT NULL) THEN
        RAISE EXCEPTION 'account % has not been deleted', erased_user;
    END IF;
    UPDATE app.admin_audit_log SET details = '[removed: account deleted]'
    WHERE target_user_id = erased_user AND action IN ('account_edit', 'suspend') AND details IS NOT NULL
      AND details <> '[removed: account deleted]';
    GET DIAGNOSTICS changed = ROW_COUNT;
    RETURN changed;
END $$;
