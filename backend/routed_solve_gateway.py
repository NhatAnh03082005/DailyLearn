"""Use one async provider loop for the existing synchronous F20 HTTP host."""

import asyncio
from threading import Thread

from .gemini_types import Failure, GatewayError

class RoutedSolveGateway:
    def __init__(self, router):
        self.router = router
        self.settings = router.gemini.settings
        self.loop = asyncio.new_event_loop()
        self.thread = Thread(target=self._run, name="solve-providers", daemon=True)

    @property
    def configured(self):
        return self.router.configured_for("solve")

    def _run(self):
        asyncio.set_event_loop(self.loop)
        try:
            self.loop.run_forever()
            pending = asyncio.all_tasks(self.loop)
            for task in pending:
                task.cancel()
            if pending:
                self.loop.run_until_complete(asyncio.gather(*pending, return_exceptions=True))
            self.loop.run_until_complete(self.router.groq.close())
        finally:
            self.loop.close()

    def __enter__(self):
        self.thread.start()
        return self

    def __exit__(self, *_):
        self.loop.call_soon_threadsafe(self.loop.stop)
        self.thread.join()

    async def generate(self, request):
        pending = asyncio.run_coroutine_threadsafe(self.router.generate("solve", request), self.loop)
        try:
            async with asyncio.timeout(self.settings.deadline):
                return await asyncio.wrap_future(pending)
        except TimeoutError:
            raise GatewayError(Failure.DEADLINE) from None
