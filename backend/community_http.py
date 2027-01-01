"""Authenticated Community HTTP endpoints shared by the board and future chat consumer."""

import re
from typing import Annotated, Literal

from fastapi import Query, Request
from pydantic import BaseModel, ConfigDict, Field
from starlette.concurrency import run_in_threadpool
from starlette.responses import JSONResponse

from .community_store import CommunityActor, public_text
from .document_search_http import document_request
from .solve_service import SolveError

Identifier = Annotated[str, Field(pattern=r"^[^/\x00-\x1f]{1,128}$")]
ContentType = Literal["POST", "COMMENT", "CHAT_MESSAGE", "CHAT_ATTACHMENT"]


class Body(BaseModel):
    model_config = ConfigDict(extra="forbid", strict=True)


class TermsBody(Body):
    version: int


class BlockBody(Body):
    userId: Identifier
    blocked: bool


class LikeBody(Body):
    liked: bool


class SaveBody(Body):
    saved: bool


class ResolvedBody(Body):
    resolved: bool


class PostBody(Body):
    requestId: Identifier
    type: Literal["QUESTION", "SOLUTION"]
    body: str = Field(max_length=25_000)
    title: str | None = Field(default=None, max_length=200)
    subject: str | None = Field(default=None, max_length=120)


class CommentBody(Body):
    requestId: Identifier
    body: str = Field(max_length=5_000)


class EditPostBody(Body):
    type: Literal["QUESTION", "SOLUTION"]
    body: str = Field(max_length=25_000)
    title: str | None = Field(default=None, max_length=200)
    subject: str | None = Field(default=None, max_length=120)


class Card(Body):
    question: str
    answer: str


class DeckBody(Body):
    requestId: Identifier
    title: str
    topic: str
    cards: list[Card] = Field(min_length=1)


class ReportTarget(Body):
    contentType: ContentType
    contentId: Identifier
    conversationId: Identifier | None = None

    def target(self):
        if self.contentType.startswith("CHAT_") != bool(self.conversationId):
            raise SolveError("INVALID_INPUT")
        return self.contentType, self.contentId, self.conversationId or ""


class ReportBody(ReportTarget):
    details: str | None = Field(default=None, min_length=1, max_length=1000)


class ReviewBody(ReportTarget):
    moderationStatus: Literal["VISIBLE", "REMOVED"]


class CommunityAccess:
    def __init__(self, verified_claims):
        self.verified_claims = verified_claims

    def authenticate(self, authorization):
        scheme, _, token = (authorization or "").partition(" ")
        if scheme.lower() != "bearer" or not token or len(token) > 8192 or any(c.isspace() for c in token):
            raise SolveError("UNAUTHENTICATED")
        claims = self.verified_claims(token)
        uid = claims.get("uid")
        provider = claims.get("firebase", {}).get("sign_in_provider")
        if not isinstance(uid, str) or not re.fullmatch(r"[^/\x00-\x1f]{1,128}", uid) or provider in (None, "anonymous"):
            raise SolveError("UNAUTHENTICATED")
        return CommunityActor(uid, claims.get("communityModerator") is True)


def register_community(app, access, store):
    prefix = "/v1/community"

    def actor(request):
        values = request.headers.getlist("authorization")
        return access.authenticate(values[0] if len(values) == 1 else None)

    def response(value):
        return JSONResponse(value, headers={"Cache-Control": "no-store"})

    def page(cursor):
        if cursor is None:
            return None
        match = re.fullmatch(r"([0-9]{1,18})\.([0-9a-f-]{36})", cursor)
        if match is None:
            raise SolveError("INVALID_INPUT")
        return int(match[1]), match[2]

    @app.get(f"{prefix}/session")
    def session(request: Request):
        user = actor(request)
        return response({"canModerate": user.can_moderate})

    @app.get(f"{prefix}/terms")
    def terms(request: Request):
        return response(store.terms(actor(request)))

    @app.post(f"{prefix}/terms")
    async def accept_terms(request: Request):
        user, body = await document_request(request, access, TermsBody)
        return response(await run_in_threadpool(store.terms, user, body.version))

    @app.get(f"{prefix}/posts")
    def posts(request: Request, before: str | None = None):
        return response(store.list_items(actor(request), "POST", before=page(before)))

    @app.get(f"{prefix}/posts/mine")
    def mine(request: Request, before: str | None = None):
        return response(store.list_owned(actor(request), before=page(before)))

    @app.get(f"{prefix}/posts/saved")
    def saved(
        request: Request, before: str | None = None,
        include_unavailable: Annotated[bool, Query(alias="includeUnavailable")] = False,
    ):
        return response(store.list_saved(
            actor(request), before=page(before), include_unavailable=include_unavailable,
        ))

    @app.post(f"{prefix}/posts")
    async def publish_post(request: Request):
        user, body = await document_request(request, access, PostBody, max_bytes=131_072)
        payload = {"type": body.type, "body": public_text(body.body)}
        for key in ("title", "subject"):
            field = getattr(body, key)
            if field is not None:
                payload[key] = public_text(field)
        return response(await run_in_threadpool(store.publish, user, "POST", body.requestId, payload))

    @app.post(f"{prefix}/posts/{{post_id}}/resolved")
    async def resolve_post(request: Request, post_id: Identifier):
        user, body = await document_request(request, access, ResolvedBody)
        return response(await run_in_threadpool(store.set_resolved, user, post_id, body.resolved))

    @app.delete(f"{prefix}/posts/{{post_id}}")
    async def delete_post(request: Request, post_id: Identifier):
        user = actor(request)
        return response(await run_in_threadpool(store.delete_post, user, post_id))

    @app.put(f"{prefix}/posts/{{post_id}}")
    async def edit_post(request: Request, post_id: Identifier):
        user, body = await document_request(request, access, EditPostBody, max_bytes=131_072)
        payload = {"type": body.type, "body": public_text(body.body)}
        for key in ("title", "subject"):
            field = getattr(body, key)
            if field is not None:
                payload[key] = public_text(field)
        return response(await run_in_threadpool(store.update_post, user, post_id, payload))

    @app.post(f"{prefix}/posts/{{post_id}}/save")
    async def save_post(request: Request, post_id: Identifier):
        user, body = await document_request(request, access, SaveBody)
        return response(await run_in_threadpool(store.toggle_save, user, post_id, body.saved))

    @app.get(f"{prefix}/posts/{{post_id}}")
    def post(request: Request, post_id: Identifier):
        return response(store.read_item(actor(request), "POST", post_id))

    @app.post(f"{prefix}/posts/{{post_id}}/like")
    async def like_post(request: Request, post_id: Identifier):
        user, body = await document_request(request, access, LikeBody)
        return response(await run_in_threadpool(store.toggle_like, user, post_id, body.liked))

    @app.get(f"{prefix}/posts/{{post_id}}/comments")
    def comments(request: Request, post_id: Identifier, before: str | None = None):
        return response(store.list_items(actor(request), "COMMENT", post_id, before=page(before)))

    @app.post(f"{prefix}/posts/{{post_id}}/comments")
    async def comment(request: Request, post_id: Identifier):
        user, body = await document_request(request, access, CommentBody)
        return response(await run_in_threadpool(store.publish, user, "COMMENT", body.requestId,
                                                {"body": public_text(body.body)}, post_id))

    @app.get(f"{prefix}/decks")
    def decks(request: Request, before: str | None = None):
        return response(store.list_items(actor(request), "DECK", before=page(before)))

    @app.get(f"{prefix}/decks/{{deck_id}}")
    def deck(request: Request, deck_id: Identifier):
        return response(store.read_item(actor(request), "DECK", deck_id))

    @app.post(f"{prefix}/decks")
    async def publish_deck(request: Request):
        user, body = await document_request(request, access, DeckBody, max_bytes=2 * 1024 * 1024)
        payload = {"title": public_text(body.title), "topic": public_text(body.topic),
                   "cards": [{"question": public_text(c.question), "answer": public_text(c.answer)} for c in body.cards]}
        return response(await run_in_threadpool(store.publish, user, "DECK", body.requestId, payload))

    @app.get(f"{prefix}/blocks")
    def blocks(request: Request):
        return response(store.blocks(actor(request)))

    @app.post(f"{prefix}/blocks")
    async def block(request: Request):
        user, body = await document_request(request, access, BlockBody)
        return response(await run_in_threadpool(store.block, user, body.userId, body.blocked))

    @app.post(f"{prefix}/reports")
    async def report(request: Request):
        user, body = await document_request(request, access, ReportBody)
        details = public_text(body.details) if body.details is not None else None
        return response(await run_in_threadpool(store.report, user, *body.target(), details))

    @app.post(f"{prefix}/status")
    async def status(request: Request):
        user, body = await document_request(request, access, ReportTarget)
        return response(await run_in_threadpool(store.moderation_status, user, *body.target()))

    @app.get(f"{prefix}/moderation")
    def queue(request: Request):
        return response(store.review_queue(actor(request)))

    @app.post(f"{prefix}/moderation")
    async def resolve(request: Request):
        user, body = await document_request(request, access, ReviewBody)
        return response(await run_in_threadpool(store.resolve, user, *body.target(), body.moderationStatus))
