// Generated from local-registry-v1.sql by generate_local_registry_sql.py; do not edit.
package apf.mobile.infrastructure.pack.local

internal object LocalRegistrySql {
    val statements = listOf(
        "PRAGMA foreign_keys = ON",
        "PRAGMA application_id = 1095779922",
        "PRAGMA user_version = 1",
        "CREATE TABLE pack_revision (\n    park_id TEXT NOT NULL CHECK (length(park_id) BETWEEN 1 AND 96),\n    locale TEXT NOT NULL CHECK (locale IN ('fr','en','de','es','it','nl','pl','pt')),\n    tier TEXT NOT NULL CHECK (tier IN ('essential','complete')),\n    revision_sequence INTEGER NOT NULL CHECK (revision_sequence BETWEEN 1 AND 2147483647),\n    revision_id TEXT NOT NULL CHECK (length(revision_id) BETWEEN 1 AND 96),\n    manifest_sha256 TEXT NOT NULL CHECK (length(manifest_sha256) = 64 AND manifest_sha256 NOT GLOB '*[^0-9a-f]*'),\n    catalog_expires_utc TEXT NOT NULL,\n    revoked INTEGER NOT NULL DEFAULT 0 CHECK (revoked IN (0,1)),\n    PRIMARY KEY (park_id,locale,tier,revision_sequence),\n    UNIQUE (park_id,locale,tier,revision_id)\n)",
        "CREATE TABLE pack_scope (\n    park_id TEXT NOT NULL,\n    locale TEXT NOT NULL,\n    tier TEXT NOT NULL,\n    high_water INTEGER NOT NULL CHECK (high_water BETWEEN 1 AND 2147483647),\n    active_sequence INTEGER,\n    previous_sequence INTEGER,\n    PRIMARY KEY (park_id,locale,tier),\n    CHECK (active_sequence IS NULL OR active_sequence BETWEEN 1 AND high_water),\n    CHECK (previous_sequence IS NULL OR previous_sequence BETWEEN 1 AND high_water),\n    CHECK (active_sequence IS NULL OR previous_sequence IS NULL OR previous_sequence < active_sequence),\n    FOREIGN KEY (park_id,locale,tier,active_sequence)\n        REFERENCES pack_revision(park_id,locale,tier,revision_sequence),\n    FOREIGN KEY (park_id,locale,tier,previous_sequence)\n        REFERENCES pack_revision(park_id,locale,tier,revision_sequence)\n)",
        "CREATE TRIGGER scope_monotone BEFORE UPDATE ON pack_scope\nWHEN NEW.high_water < OLD.high_water OR NEW.park_id <> OLD.park_id\n    OR NEW.locale <> OLD.locale OR NEW.tier <> OLD.tier\nBEGIN SELECT RAISE(ABORT, 'scope_rollback'); END",
        "CREATE TRIGGER revision_immutable BEFORE UPDATE ON pack_revision\nWHEN NEW.park_id <> OLD.park_id OR NEW.locale <> OLD.locale OR NEW.tier <> OLD.tier\n    OR NEW.revision_sequence <> OLD.revision_sequence OR NEW.revision_id <> OLD.revision_id\n    OR NEW.manifest_sha256 <> OLD.manifest_sha256 OR NEW.catalog_expires_utc <> OLD.catalog_expires_utc\n    OR NEW.revoked < OLD.revoked\nBEGIN SELECT RAISE(ABORT, 'revision_immutable'); END",
    )
}
