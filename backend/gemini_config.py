"""Backend-only configuration. Environment variables take precedence over .env."""
from dataclasses import dataclass, field
import math
import os
from pathlib import Path
import re

ENV_FILE = Path(__file__).resolve().with_name(".env")
EXAMPLE_FILE = ENV_FILE.with_name(".env.example")
DEFAULT_MODELS = "gemini-4-hydrogen,gemini-3.8-flash,gemini-3.6-flash,gemini-3.5-flash-lite"
NAME = re.compile(r"[a-z][a-z0-9-]{0,62}\Z")
MODEL_ID = re.compile(r"[a-z][a-z0-9.-]{0,100}\Z")
# AI Studio auth keys use a dotted prefix. Keep other dots and header
# delimiters out of credentials sent through x-goog-api-key.
KEY = re.compile(r"(?:AQ\.)?[A-Za-z0-9_-]{8,256}\Z")
ASSIGNMENT = re.compile(r"^\s*(?:export\s+)?([A-Za-z_][A-Za-z_0-9]*)\s*=\s*(.*)$")


class ConfigurationError(ValueError):
    pass


@dataclass(frozen=True)
class Credential:
    alias: str
    project: str
    key: str = field(repr=False)
    enabled: bool = True


@dataclass(frozen=True)
class Limits:
    rpm: int
    tpm: int
    rpd: int
    concurrency: int


@dataclass(frozen=True)
class Settings:
    credentials: tuple[Credential, ...] = field(repr=False)
    models: tuple[str, ...] = tuple(DEFAULT_MODELS.split(","))
    project: str = "shared-unverified"
    fallback: bool = True
    auto_recovery: bool = True
    free_only: bool = True
    retries_per_model: int = 1
    max_attempts: int = 6
    request_timeout: float = 30
    deadline: float = 90
    failure_threshold: int = 3
    recovery_seconds: float = 60
    half_open_calls: int = 1
    thinking: str = "medium"
    max_output_tokens: int = 8192
    temperature: float | None = None
    backoff_initial: float = 1
    backoff_max: float = 30
    app_limits: Limits = Limits(5, 100_000, 20, 4)
    project_limits: Limits = Limits(5, 100_000, 20, 2)


def _entries(path: Path):
    for line in path.read_text(encoding="utf-8-sig").splitlines():
        match = ASSIGNMENT.match(line)
        if match:
            name, value = match.groups()
            value = value.strip()
            if value.startswith(("'", '"')):
                quote = value[0]
                end = value.find(quote, 1)
                if end < 0:
                    yield name, None
                    continue
                value = value[1:end]
            else:
                value = re.split(r"\s+#", value, maxsplit=1)[0].strip()
            yield name, value


def ensure_env(path: Path = ENV_FILE):
    """Add only missing names. Never copy secrets into the template."""
    if not path.exists():
        try:
            with os.fdopen(os.open(path, os.O_WRONLY | os.O_CREAT | os.O_EXCL, 0o600), "wb") as output:
                output.write(EXAMPLE_FILE.read_bytes())
        except FileExistsError:
            pass
        return
    present = {name for name, _ in _entries(path)}
    missing = [f"{name}={value}" for name, value in _entries(EXAMPLE_FILE) if name not in present]
    if missing:
        with path.open("a", encoding="utf-8", newline="") as output:
            output.write("\n" + "\n".join(missing) + "\n")


def backend_environment(path: Path = ENV_FILE, environ=None):
    ensure_env(path)
    names = {name for name, _ in _entries(EXAMPLE_FILE)}
    data = {}
    for name, value in _entries(path):
        if name in names:
            if value is None:
                raise ConfigurationError(f"Invalid value for {name}.")
            data[name] = value
    data.update(os.environ if environ is None else environ)
    return data


def _csv(value):
    return tuple(part.strip() for part in value.split(",") if part.strip())


def parse_settings(env) -> Settings:
    def numeric(name, default, convert, minimum, maximum):
        try:
            value = convert(env.get(name, default))
            if not math.isfinite(value) or not minimum <= value <= maximum:
                raise ValueError
        except (ValueError, OverflowError, TypeError):
            raise ConfigurationError(f"Invalid value for {name}.") from None
        return value

    def flag(name, default=True):
        value = env.get(name, str(default)).strip().lower()
        if value not in ("true", "false"):
            raise ConfigurationError(f"Invalid boolean for {name}.")
        return value == "true"

    def limits(prefix, default_concurrency):
        return Limits(
            numeric(f"{prefix}_RPM", 5, int, 1, 100_000),
            numeric(f"{prefix}_TPM", 100_000, int, 1, 10**9),
            numeric(f"{prefix}_RPD", 20, int, 1, 10**7),
            numeric(f"{prefix}_CONCURRENCY", default_concurrency, int, 1, 128),
        )

    keys = _csv(env.get("GEMINI_API_KEYS", ""))
    if len(keys) != len(set(keys)):
        raise ConfigurationError("Duplicate credentials in GEMINI_API_KEYS.")
    if any(not KEY.fullmatch(key) for key in keys):
        raise ConfigurationError("Invalid credential format in GEMINI_API_KEYS.")
    raw_projects = env.get("GEMINI_PROJECT_IDS", "").strip()
    projects = tuple(part.strip() for part in raw_projects.split(",")) if raw_projects else ()
    if projects and (len(projects) != len(keys) or any(not NAME.fullmatch(project) for project in projects)):
        raise ConfigurationError("GEMINI_PROJECT_IDS must map each credential to a project ID.")
    groups = set(projects) or {"shared-unverified"}
    project = env.get("AI_PROJECT_ID", "").strip()
    if not project and len(groups) == 1:
        project = next(iter(groups))
    if project not in groups:
        raise ConfigurationError("AI_PROJECT_ID must select one configured project.")
    all_credentials = tuple(Credential(f"key-{i + 1}", group, key) for i, (key, group) in enumerate(
        zip(keys, projects or (project,) * len(keys), strict=True)
    ))
    disabled = set(_csv(env.get("GEMINI_DISABLED_CREDENTIALS", "")))
    if disabled - {credential.alias for credential in all_credentials}:
        raise ConfigurationError("Unknown alias in GEMINI_DISABLED_CREDENTIALS.")
    models = _csv(env.get("AI_MODELS", DEFAULT_MODELS))
    if not models or len(models) != len(set(models)) or any(not MODEL_ID.fullmatch(model) for model in models):
        raise ConfigurationError("AI_MODELS must contain unique Gemini model identifiers.")
    thinking = env.get("AI_THINKING_LEVEL", "medium").strip().lower()
    if thinking not in ("default", "minimal", "low", "medium", "high", "xhigh"):
        raise ConfigurationError("Invalid AI_THINKING_LEVEL.")
    backoff_initial = numeric("AI_BACKOFF_INITIAL_SECONDS", 1, float, 0, 300)
    backoff_max = numeric("AI_BACKOFF_MAX_SECONDS", 30, float, backoff_initial, 600)
    return Settings(
        credentials=tuple(Credential(item.alias, item.project, item.key, item.alias not in disabled)
                          for item in all_credentials),
        models=models, project=project,
        fallback=flag("AI_MODEL_FALLBACK_ENABLED"), auto_recovery=flag("AI_MODEL_AUTO_RECOVERY"),
        free_only=flag("AI_FREE_TIER_ONLY"),
        retries_per_model=numeric("AI_MAX_RETRIES_PER_MODEL", 1, int, 0, 10),
        max_attempts=numeric("AI_MAX_TOTAL_ATTEMPTS", 6, int, 1, 30),
        request_timeout=numeric("AI_REQUEST_TIMEOUT_SECONDS", 30, float, 0.01, 300),
        deadline=numeric("AI_TOTAL_DEADLINE_SECONDS", 90, float, 0.01, 600),
        failure_threshold=numeric("AI_CIRCUIT_FAILURE_THRESHOLD", 3, int, 1, 50),
        recovery_seconds=numeric("AI_CIRCUIT_RECOVERY_SECONDS", 60, float, 0.01, 86_400),
        half_open_calls=numeric("AI_CIRCUIT_HALF_OPEN_MAX_CALLS", 1, int, 1, 20),
        thinking=thinking,
        max_output_tokens=numeric("AI_MAX_OUTPUT_TOKENS", 8192, int, 1, 65_536),
        temperature=(numeric("AI_TEMPERATURE", 0, float, 0, 2) if str(env.get("AI_TEMPERATURE", "")).strip() else None),
        backoff_initial=backoff_initial, backoff_max=backoff_max,
        app_limits=limits("AI_APP", 4), project_limits=limits("AI_PROJECT", 2),
    )
