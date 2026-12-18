-- APF local registry, schema v2. Physically separate from every pack and private journal.
-- No paths supplied by the manifest are persisted; derive local locations from validated IDs.
PRAGMA foreign_keys = ON;
PRAGMA application_id = 1095779922;
PRAGMA user_version = 2;
CREATE TABLE pack_revision (
    park_id TEXT NOT NULL CHECK (length(park_id) BETWEEN 1 AND 96),
    locale TEXT NOT NULL CHECK (locale IN ('fr','en','de','es','it','nl','pl','pt')),
    tier TEXT NOT NULL CHECK (tier IN ('essential','complete')),
    revision_sequence INTEGER NOT NULL CHECK (revision_sequence BETWEEN 1 AND 2147483647),
    revision_id TEXT NOT NULL CHECK (length(revision_id) BETWEEN 1 AND 96),
    manifest_sha256 TEXT NOT NULL CHECK (length(manifest_sha256) = 64 AND manifest_sha256 NOT GLOB '*[^0-9a-f]*'),
    catalog_expires_utc TEXT NOT NULL,
    revoked INTEGER NOT NULL DEFAULT 0 CHECK (revoked IN (0,1)),
    PRIMARY KEY (park_id,locale,tier,revision_sequence),
    UNIQUE (park_id,locale,tier,revision_id)
);
CREATE TABLE pack_scope (
    park_id TEXT NOT NULL,
    locale TEXT NOT NULL,
    tier TEXT NOT NULL,
    high_water INTEGER NOT NULL CHECK (high_water BETWEEN 1 AND 2147483647),
    active_sequence INTEGER,
    previous_sequence INTEGER,
    PRIMARY KEY (park_id,locale,tier),
    CHECK (active_sequence IS NULL OR active_sequence BETWEEN 1 AND high_water),
    CHECK (previous_sequence IS NULL OR previous_sequence BETWEEN 1 AND high_water),
    CHECK (active_sequence IS NULL OR previous_sequence IS NULL OR previous_sequence < active_sequence),
    FOREIGN KEY (park_id,locale,tier,active_sequence)
        REFERENCES pack_revision(park_id,locale,tier,revision_sequence),
    FOREIGN KEY (park_id,locale,tier,previous_sequence)
        REFERENCES pack_revision(park_id,locale,tier,revision_sequence)
);
-- High-water survives removing local files and must never decrease.
CREATE TRIGGER scope_monotone BEFORE UPDATE ON pack_scope
WHEN NEW.high_water < OLD.high_water OR NEW.park_id <> OLD.park_id
    OR NEW.locale <> OLD.locale OR NEW.tier <> OLD.tier
BEGIN SELECT RAISE(ABORT, 'scope_rollback'); END;
-- Revocation is irreversible for that exact revision. Retained metadata is not
-- by itself permission to read. Reader must check rights, trusted time and revocations.
CREATE TRIGGER revision_immutable BEFORE UPDATE ON pack_revision
WHEN NEW.park_id <> OLD.park_id OR NEW.locale <> OLD.locale OR NEW.tier <> OLD.tier
    OR NEW.revision_sequence <> OLD.revision_sequence OR NEW.revision_id <> OLD.revision_id
    OR NEW.manifest_sha256 <> OLD.manifest_sha256 OR NEW.catalog_expires_utc <> OLD.catalog_expires_utc
    OR NEW.revoked < OLD.revoked
BEGIN SELECT RAISE(ABORT, 'revision_immutable'); END;

-- Visit lease (DEC-019 follow-up, owner decision 2026-12-16): a locally issued
-- record of an already-proven online acceptance. It never creates a new right;
-- it lets the exact installed revision stay readable offline until pack expiry.
-- Withdrawal takes effect on this device at reconnection or expiry.
CREATE TABLE pack_visit_lease (
    park_id TEXT NOT NULL,
    locale TEXT NOT NULL,
    tier TEXT NOT NULL,
    revision_sequence INTEGER NOT NULL CHECK (revision_sequence BETWEEN 1 AND 2147483647),
    revision_id TEXT NOT NULL CHECK (length(revision_id) BETWEEN 1 AND 96),
    manifest_sha256 TEXT NOT NULL CHECK (length(manifest_sha256) = 64 AND manifest_sha256 NOT GLOB '*[^0-9a-f]*'),
    device_key_sha256 TEXT NOT NULL CHECK (length(device_key_sha256) = 64 AND device_key_sha256 NOT GLOB '*[^0-9a-f]*'),
    issued_utc TEXT NOT NULL,
    expires_utc TEXT NOT NULL,
    withdrawal_sequence INTEGER NOT NULL CHECK (withdrawal_sequence >= 0),
    last_seen_utc TEXT NOT NULL,
    PRIMARY KEY (park_id,locale,tier),
    FOREIGN KEY (park_id,locale,tier,revision_sequence)
        REFERENCES pack_revision(park_id,locale,tier,revision_sequence)
);
CREATE TRIGGER lease_bounded BEFORE INSERT ON pack_visit_lease
WHEN NEW.expires_utc > (SELECT catalog_expires_utc FROM pack_revision
    WHERE park_id=NEW.park_id AND locale=NEW.locale AND tier=NEW.tier
      AND revision_sequence=NEW.revision_sequence)
  OR NEW.revision_id <> (SELECT revision_id FROM pack_revision
    WHERE park_id=NEW.park_id AND locale=NEW.locale AND tier=NEW.tier
      AND revision_sequence=NEW.revision_sequence)
  OR NEW.manifest_sha256 <> (SELECT manifest_sha256 FROM pack_revision
    WHERE park_id=NEW.park_id AND locale=NEW.locale AND tier=NEW.tier
      AND revision_sequence=NEW.revision_sequence)
BEGIN SELECT RAISE(ABORT, 'lease_identity'); END;
-- last_seen_utc is stored canonically (fixed nine fractional digits) so text
-- order is chronological; comparisons canonicalize both sides so a legacy
-- whole-second or short-fraction value still orders by instant, never by
-- spelling ('...00Z' would otherwise sort after '...00.500Z').
CREATE TRIGGER lease_immutable BEFORE UPDATE ON pack_visit_lease
WHEN NEW.park_id <> OLD.park_id OR NEW.locale <> OLD.locale OR NEW.tier <> OLD.tier
    OR NEW.revision_sequence <> OLD.revision_sequence OR NEW.revision_id <> OLD.revision_id
    OR NEW.manifest_sha256 <> OLD.manifest_sha256 OR NEW.device_key_sha256 <> OLD.device_key_sha256
    OR NEW.issued_utc <> OLD.issued_utc OR NEW.expires_utc <> OLD.expires_utc
    OR NEW.withdrawal_sequence <> OLD.withdrawal_sequence
    OR (CASE WHEN length(NEW.last_seen_utc) = 20 THEN substr(NEW.last_seen_utc,1,19) || '.000000000Z'
        ELSE substr(NEW.last_seen_utc,1,19) || '.' ||
            substr(substr(NEW.last_seen_utc,21,length(NEW.last_seen_utc)-21) || '000000000',1,9) || 'Z' END)
      < (CASE WHEN length(OLD.last_seen_utc) = 20 THEN substr(OLD.last_seen_utc,1,19) || '.000000000Z'
        ELSE substr(OLD.last_seen_utc,1,19) || '.' ||
            substr(substr(OLD.last_seen_utc,21,length(OLD.last_seen_utc)-21) || '000000000',1,9) || 'Z' END)
BEGIN SELECT RAISE(ABORT, 'lease_immutable'); END;
