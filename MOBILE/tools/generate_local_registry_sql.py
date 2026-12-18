"""Generate trusted Kotlin DDL from the versioned registry contract."""
import argparse
import json
from pathlib import Path

MOBILE = Path(__file__).resolve().parents[1]
SOURCE = MOBILE / "contracts/packs/local-registry-v2.sql"
DEST = MOBILE / "shared/src/commonMain/kotlin/apf/mobile/infrastructure/pack/local/LocalRegistrySql.kt"


def generated():
    statements = []
    current = []
    for line in SOURCE.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.lstrip().startswith("--"):
            continue
        if '"' in line or "$" in line:
            raise ValueError("Unsupported schema literal")
        current.append(line)
        trigger = current[0].startswith("CREATE TRIGGER")
        if line.endswith("END;" if trigger else ";"):
            statements.append("\n".join(current)[:-1])
            current = []
    if current or len(statements) != 10:
        raise ValueError("Unexpected registry DDL shape")
    return ("// Generated from local-registry-v2.sql by generate_local_registry_sql.py; do not edit.\n"
            "package apf.mobile.infrastructure.pack.local\n\n"
            "internal object LocalRegistrySql {\n    val statements = listOf(\n"
            + "\n".join("        " + json.dumps(s, ensure_ascii=False) + "," for s in statements)
            + "\n    )\n}\n")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--write", action="store_true")
    if parser.parse_args().write:
        DEST.write_text(generated(), encoding="utf-8")
    elif DEST.read_bytes() != generated().encode("utf-8"):
        raise ValueError("Local registry SQL generation differs")
