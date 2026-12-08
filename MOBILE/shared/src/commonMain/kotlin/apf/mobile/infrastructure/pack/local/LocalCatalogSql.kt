// Generated from local-catalog-v1.sql by generate_local_catalog_sql.py; do not edit.
package apf.mobile.infrastructure.pack.local

internal object LocalCatalogSql {
    val statements = listOf(
        "PRAGMA foreign_keys = ON",
        "PRAGMA application_id = 1095779907",
        "PRAGMA user_version = 1",
        "CREATE TABLE pack_identity (\n    singleton INTEGER PRIMARY KEY CHECK (singleton = 1),\n    park_id TEXT NOT NULL CHECK (length(park_id) BETWEEN 1 AND 96),\n    revision_id TEXT NOT NULL CHECK (length(revision_id) BETWEEN 1 AND 96),\n    revision_sequence INTEGER NOT NULL CHECK (revision_sequence BETWEEN 1 AND 2147483647),\n    locale TEXT NOT NULL CHECK (locale IN ('fr','en','de','es','it','nl','pl','pt')),\n    tier TEXT NOT NULL CHECK (tier IN ('essential','complete')),\n    manifest_sha256 TEXT NOT NULL CHECK (length(manifest_sha256) = 64 AND manifest_sha256 NOT GLOB '*[^0-9a-f]*'),\n    catalog_expires_utc TEXT NOT NULL\n)",
        "CREATE TABLE park (\n    singleton INTEGER PRIMARY KEY CHECK (singleton = 1)\n        REFERENCES pack_identity(singleton),\n    name TEXT NOT NULL CHECK (length(trim(name)) BETWEEN 1 AND 500)\n)",
        "CREATE TABLE zone (\n    id TEXT NOT NULL PRIMARY KEY CHECK (length(id) BETWEEN 1 AND 96),\n    name TEXT NOT NULL CHECK (length(trim(name)) BETWEEN 1 AND 500),\n    sort_order INTEGER NOT NULL CHECK (sort_order BETWEEN -2147483648 AND 2147483647)\n)",
        "CREATE TABLE item (\n    id TEXT NOT NULL PRIMARY KEY CHECK (length(id) BETWEEN 1 AND 96),\n    name TEXT NOT NULL CHECK (length(trim(name)) BETWEEN 1 AND 500),\n    zone_id TEXT REFERENCES zone(id),\n    category TEXT NOT NULL CHECK (length(category) BETWEEN 1 AND 64),\n    type TEXT NOT NULL CHECK (length(type) BETWEEN 1 AND 64)\n)",
        "CREATE TABLE park_point (\n    singleton INTEGER PRIMARY KEY CHECK (singleton = 1) REFERENCES park(singleton),\n    latitude_e6 INTEGER NOT NULL CHECK (latitude_e6 BETWEEN -90000000 AND 90000000),\n    longitude_e6 INTEGER NOT NULL CHECK (longitude_e6 BETWEEN -180000000 AND 180000000)\n)",
        "CREATE TABLE zone_point (\n    zone_id TEXT NOT NULL PRIMARY KEY REFERENCES zone(id),\n    latitude_e6 INTEGER NOT NULL CHECK (latitude_e6 BETWEEN -90000000 AND 90000000),\n    longitude_e6 INTEGER NOT NULL CHECK (longitude_e6 BETWEEN -180000000 AND 180000000)\n)",
        "CREATE TABLE item_point (\n    item_id TEXT NOT NULL REFERENCES item(id),\n    kind TEXT NOT NULL CHECK (kind IN ('position','entrance','exit','fastPassEntrance','reducedMobilityEntrance')),\n    latitude_e6 INTEGER NOT NULL CHECK (latitude_e6 BETWEEN -90000000 AND 90000000),\n    longitude_e6 INTEGER NOT NULL CHECK (longitude_e6 BETWEEN -180000000 AND 180000000),\n    PRIMARY KEY (item_id, kind)\n)",
        "CREATE INDEX zone_order ON zone(sort_order, id)",
        "CREATE INDEX item_name ON item(name COLLATE BINARY, id)",
        "CREATE INDEX item_category_name ON item(category, name COLLATE BINARY, id)",
        "CREATE INDEX item_zone_name ON item(zone_id, name COLLATE BINARY, id)",
        "CREATE INDEX item_zone_category_name ON item(zone_id, category, name COLLATE BINARY, id)",
    )
}
