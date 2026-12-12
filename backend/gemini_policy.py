"""Process-local admission and circuit state. The gateway serializes access."""
from collections import deque
from dataclasses import dataclass

from .gemini_types import Failure, GatewayError


@dataclass
class Circuit:
    state: str = "CLOSED"
    failures: int = 0
    opened_until: float = 0
    probes: int = 0
    epoch: int = 0

    def eligible(self, now, settings):
        if self.state == "CLOSED":
            return True
        if not settings.auto_recovery:
            return False
        if self.state == "OPEN":
            return now >= self.opened_until
        return self.probes < settings.half_open_calls

    def acquire(self):
        if self.state == "OPEN":
            self.state = "HALF_OPEN"
        if self.state == "HALF_OPEN":
            self.probes += 1
        return self.epoch

    def finish(self, ticket, outcome, now, settings, *, immediate=False, retry_after=None):
        if ticket != self.epoch:
            return
        if self.state == "HALF_OPEN":
            self.probes -= 1
            if outcome == "neutral":
                return
            if outcome == "success":
                self.state = "CLOSED"
                self.failures = 0
                self.epoch += 1
                self.probes = 0
                return
        elif outcome == "success":
            self.failures = 0
            return
        elif outcome == "neutral":
            return
        self.failures += 1
        if self.state == "HALF_OPEN" or immediate or self.failures >= settings.failure_threshold:
            self.state = "OPEN"
            self.opened_until = now + max(settings.recovery_seconds, retry_after or 0)
            self.epoch += 1
            self.probes = 0


class Quota:
    def __init__(self, limits):
        self.limits = limits
        self.minute = deque()
        self.tokens = 0
        self.day = deque()
        self.blocked_until = 0.0

    def check(self, now, tokens):
        while self.minute and now - self.minute[0][0] >= 60:
            self.tokens -= self.minute.popleft()[1]
        # A rolling day is conservative across the upstream Pacific-midnight reset.
        while self.day and now - self.day[0] >= 86_400:
            self.day.popleft()
        if now < self.blocked_until:
            raise GatewayError(Failure.QUOTA, self.blocked_until - now)
        if len(self.day) >= self.limits.rpd:
            raise GatewayError(Failure.QUOTA, self.day[0] + 86_400 - now)
        if len(self.minute) >= self.limits.rpm or self.tokens + tokens > self.limits.tpm:
            wait = self.minute[0][0] + 60 - now if self.minute else None
            raise GatewayError(Failure.QUOTA, wait, local_window=True)

    def reserve(self, now, tokens):
        self.day.append(now)
        self.minute.append((now, tokens))
        self.tokens += tokens

    def block(self, now, retry_after):
        self.blocked_until = max(self.blocked_until, now + (retry_after if retry_after is not None else 86_400))
