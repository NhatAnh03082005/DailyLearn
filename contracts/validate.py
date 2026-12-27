"""Validate every schema and its example. Requires jsonschema (already in backend/gemini-requirements.txt)."""
import json
import sys
from pathlib import Path

from jsonschema import Draft202012Validator

root = Path(__file__).resolve().parent
failures = 0
schemas = sorted((root / "schemas").glob("*.schema.json"))
for path in schemas:
    name = path.name.removesuffix(".schema.json")
    try:
        schema = json.loads(path.read_text(encoding="utf-8"))
        Draft202012Validator.check_schema(schema)
        example = json.loads((root / "examples" / f"{name}.example.json").read_text(encoding="utf-8"))
        Draft202012Validator(schema).validate(example)
    except Exception as error:
        failures += 1
        print(f"FAIL {name}: {error}")
orphans = {p.name.removesuffix(".example.json") for p in (root / "examples").glob("*.example.json")}
orphans -= {p.name.removesuffix(".schema.json") for p in schemas}
failures += len(orphans)
print(f"{len(schemas)} schemas checked, {failures} failures, orphan examples: {sorted(orphans)}")
sys.exit(1 if failures or not schemas else 0)
