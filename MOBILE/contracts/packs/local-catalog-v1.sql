-- APF public catalog, schema v1. One immutable database per verified pack.
-- Local creation only; never execute SQL or open a database supplied by a download.
PRAGMA foreign_keys = ON;
PRAGMA application_id = 1095779907;
PRAGMA user_version = 1;

CREATE TABLE pack_identity (
    singleton INTEGER PRIMARY KEY CHECK (singleton = 1),
    park_id TEXT NOT NULL CHECK (length(park_id) BETWEEN 1 AND 96),
    revision_id TEXT NOT NULL CHECK (length(revision_id) BETWEEN 1 AND 96),
    revision_sequence INTEGER NOT NULL CHECK (revision_sequence BETWEEN 1 AND 2147483647),
    locale TEXT NOT NULL CHECK (locale IN ('fr','en','de','es','it','nl','pl','pt')),
    tier TEXT NOT NULL CHECK (tier IN ('essential','complete')),
    manifest_sha256 TEXT NOT NULL CHECK (length(manifest_sha256) = 64 AND manifest_sha256 NOT GLOB '*[^0-9a-f]*'),
    catalog_expires_utc TEXT NOT NULL
);
CREATE TABLE park (
    singleton INTEGER PRIMARY KEY CHECK (singleton = 1)
        REFERENCES pack_identity(singleton),
    name TEXT NOT NULL CHECK (length(trim(name)) BETWEEN 1 AND 500)
);
CREATE TABLE zone (
    id TEXT NOT NULL PRIMARY KEY CHECK (length(id) BETWEEN 1 AND 96),
    name TEXT NOT NULL CHECK (length(trim(name)) BETWEEN 1 AND 500),
    sort_order INTEGER NOT NULL CHECK (sort_order BETWEEN -2147483648 AND 2147483647)
);
CREATE TABLE item (
    id TEXT NOT NULL PRIMARY KEY CHECK (length(id) BETWEEN 1 AND 96),
    name TEXT NOT NULL CHECK (length(trim(name)) BETWEEN 1 AND 500),
    zone_id TEXT REFERENCES zone(id),
    category TEXT NOT NULL CHECK (length(category) BETWEEN 1 AND 64),
    type TEXT NOT NULL CHECK (length(type) BETWEEN 1 AND 64)
);
-- Separate point tables allow actual FK constraints instead of unchecked polymorphic IDs.
CREATE TABLE park_point (
    singleton INTEGER PRIMARY KEY CHECK (singleton = 1) REFERENCES park(singleton),
    latitude_e6 INTEGER NOT NULL CHECK (latitude_e6 BETWEEN -90000000 AND 90000000),
    longitude_e6 INTEGER NOT NULL CHECK (longitude_e6 BETWEEN -180000000 AND 180000000)
);
CREATE TABLE zone_point (
    zone_id TEXT NOT NULL PRIMARY KEY REFERENCES zone(id),
    latitude_e6 INTEGER NOT NULL CHECK (latitude_e6 BETWEEN -90000000 AND 90000000),
    longitude_e6 INTEGER NOT NULL CHECK (longitude_e6 BETWEEN -180000000 AND 180000000)
);
CREATE TABLE item_point (
    item_id TEXT NOT NULL REFERENCES item(id),
    kind TEXT NOT NULL CHECK (kind IN ('position','entrance','exit','fastPassEntrance','reducedMobilityEntrance')),
    latitude_e6 INTEGER NOT NULL CHECK (latitude_e6 BETWEEN -90000000 AND 90000000),
    longitude_e6 INTEGER NOT NULL CHECK (longitude_e6 BETWEEN -180000000 AND 180000000),
    PRIMARY KEY (item_id, kind)
);
CREATE INDEX zone_order ON zone(sort_order, id);
CREATE INDEX item_name ON item(name COLLATE BINARY, id);
CREATE INDEX item_category_name ON item(category, name COLLATE BINARY, id);
CREATE INDEX item_zone_name ON item(zone_id, name COLLATE BINARY, id);
CREATE INDEX item_zone_category_name ON item(zone_id, category, name COLLATE BINARY, id);
