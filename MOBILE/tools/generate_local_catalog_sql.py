"""Generate trusted Kotlin DDL from the versioned local catalog SQL (not a downloaded pack)."""
import json
from pathlib import Path

MOBILE = Path(__file__).resolve().parents[1]
SOURCE = MOBILE / "contracts/packs/local-catalog-v1.sql"
DEST = MOBILE / "shared/src/commonMain/kotlin/apf/mobile/infrastructure/pack/local/LocalCatalogSql.kt"


def generated():
    # The catalog v1 schema has no trigger bodies or quoted semicolons. Fail closed
    # rather than extending this tiny splitter to arbitrary SQL.
    sql = "\n".join(line for line in SOURCE.read_text(encoding="utf-8").splitlines()
                    if not line.lstrip().startswith("--"))
    if '"' in sql or "$" in sql or "CREATE TRIGGER" in sql.upper():
        raise ValueError("Unsupported catalog schema syntax")
    statements = [part.strip() for part in sql.split(";") if part.strip()]
    return ("// Generated from local-catalog-v1.sql by generate_local_catalog_sql.py; do not edit.\n"
            "package apf.mobile.infrastructure.pack.local\n\n"
            "internal object LocalCatalogSql {\n    val statements = listOf(\n"
            + "\n".join("        " + json.dumps(statement, ensure_ascii=False) + "," for statement in statements)
            + "\n    )\n}\n")


if __name__ == "__main__":
    import argparse
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true")
    if parser.parse_args().write:
        DEST.write_text(generated(), encoding="utf-8")
    elif DEST.read_bytes() != generated().encode("utf-8"):
        raise ValueError("Local catalog SQL generation differs")
