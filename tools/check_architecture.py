"""Import-level Clean Architecture checks. Usage: check_architecture.py [root] [--files a.kt b.kt]"""
import re
import sys
from pathlib import Path

BASE = "com.example.dailylearn."
SOURCE_ROOTS = {Path("app/src/main/java"), Path("app/src/main/kotlin")}
REPO_ROOT = Path(__file__).resolve().parent.parent
# Legacy domain contracts that currently live under core.data.
ALLOWED = re.compile(r"com\.example\.dailylearn\.core\.data\.(ErrorCode|StudyDataException|SearchRequest|"
                     r"KnowledgeRepository|SolveRequest|Solution|ChatRequest|ChatEvent|AiGateway)$")
FRAMEWORK = r"(android\.|com\.google\.|org\.json\.|java\.net\.|okhttp|retrofit)"
RULES = {
    "domain": [FRAMEWORK, r"androidx\.", r".*\.(data|presentation|ui|di)\."],
    "presentation": [r"com\.google\.firebase", r"androidx\.room", r"java\.net\.", r".*\.(data|di)\."],
    "data": [r".*\.presentation\."],
}
# Violations that existed at main@a2f429e. Never add entries; remove them when fixed.
_PLANNER = BASE + "feature.planner."
_CARDS = BASE + "feature.flashcard.data."
_LEGACY_CORE = "app/src/main/java/com/example/dailylearn/core/data/"
BASELINE = {(_LEGACY_CORE + "CombinedLearningEventRepository.kt", _PLANNER + "PlannerLearningEventRepository")} | {
    (_LEGACY_CORE + "local/DailyLearnDatabase.kt", _CARDS + name)
    for name in ("FlashcardDao", "FlashcardDeckEntity", "FlashcardEntity", "ReviewProgressDao", "ReviewProgressEntity")
}


def violations(path: Path):
    try:
        repo_path = path.resolve().relative_to(REPO_ROOT).as_posix()
    except ValueError:
        repo_path = None
    lines = path.read_text(encoding="utf-8-sig").splitlines()
    package = next((line.split()[1] for line in lines if re.match(r"\s*package\s+\S+", line)), "")
    parts = package.removeprefix(BASE).split(".") if package.startswith(BASE) else []
    # Layer = first layer directory after the package root (core/data/... is "data").
    layer = next((p for p in parts if p in RULES), None)
    for number, line in enumerate(lines, 1):
        match = re.match(r"\s*import\s+([\w.]+\*?)", line)
        if not match:
            continue
        target = match[1]
        if (repo_path, target) in BASELINE:
            continue
        if parts[:1] == ["core"] and target.startswith(BASE + "feature."):
            yield number, "core must not depend on feature", target
        if layer and not ALLOWED.match(target) and any(re.match(rule, target) for rule in RULES[layer]):
            yield number, f"forbidden in {layer}", target


def main(argv):
    if argv[:1] == ["--files"]:
        files = [Path(arg) for arg in argv[1:]]
        if not files or any(file.suffix != ".kt" or not file.is_file() for file in files):
            print("Specify existing Kotlin files after --files.", file=sys.stderr)
            return 2
    elif len(argv) <= 1:
        roots = [Path(argv[0])] if argv else [REPO_ROOT / root for root in SOURCE_ROOTS]
        files = sorted({file for root in roots for file in root.rglob("*.kt")})
        if not files:
            print("No Kotlin files found in the source roots.", file=sys.stderr)
            return 2
    else:
        print("Usage: check_architecture.py [root] [--files a.kt b.kt]", file=sys.stderr)
        return 2
    found = [(f, *v) for f in files for v in violations(f)]
    for item in found:
        print("{}:{}: {}: {}".format(*item))
    print(f"{len(files)} files checked, {len(found)} violations")
    return 1 if found else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
