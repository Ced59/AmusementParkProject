-- APF local registry, schema v1. Physically separate from every pack and private journal.
-- No paths supplied by the manifest are persisted; derive local locations from validated IDs.
PRAGMA foreign_keys = ON;
PRAGMA application_id = 1095779922;
PRAGMA user_version = 1;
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
