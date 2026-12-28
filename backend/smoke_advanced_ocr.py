"""Run real Advanced OCR against the development API and compare fixture text."""

import argparse
from difflib import SequenceMatcher
from io import BytesIO
import json
import os
from pathlib import Path
import re
from time import perf_counter
import unicodedata

import httpx
from PIL import Image, ImageDraw, ImageFont

from .smoke_document_search import sign_up


def fixture(font_path, lines, *, scanned=False, table=False):
    font = ImageFont.truetype(font_path, 38)
    image = Image.new("RGB", (1280, 330 if table else 100 + len(lines) * 58), "white")
    draw = ImageDraw.Draw(image)
    for index, line in enumerate(lines):
        draw.text((40, 25 + index * 58), line, font=font, fill="black")
    if table:
        draw.rectangle((40, 140, 870, 290), outline="black", width=2)
        draw.line((40, 210, 870, 210), fill="black", width=2)
        draw.line((460, 140, 460, 290), fill="black", width=2)
        for value, point in (("Input", (65, 150)), ("Derivative", (490, 150)),
                             ("x^2", (65, 220)), ("2x", (490, 220))):
            draw.text(point, value, font=font, fill="black")
    if scanned:
        image = image.resize((800, 140)).rotate(2, fillcolor="white", expand=True)
    buffer = BytesIO()
    image.save(buffer, format="JPEG" if scanned else "PNG", quality=65 if scanned else 90)
    return buffer.getvalue(), "image/jpeg" if scanned else "image/png"


def events(response):
    name = None
    for line in response.iter_lines():
        if line.startswith("event: "):
            name = line[7:]
        elif line.startswith("data: ") and name:
            yield name, json.loads(line[6:])
            name = None


def normalized(text):
    return " ".join(unicodedata.normalize("NFKC", text).casefold().split())


def run(args):
    project = os.environ.get("FIREBASE_PROJECT_ID")
    auth = os.environ.get("FIREBASE_AUTH_EMULATOR_HOST")
    if project != "demo-dailylearn" or not auth or not re.fullmatch(r"127\.0\.0\.1:[0-9]{1,5}", auth):
        raise RuntimeError("Use the loopback demo-dailylearn Auth Emulator.")
    cases = [
        ("vi", "text", ["Đạo hàm của hàm số.", "Tính tốc độ thay đổi tức thời."]),
        ("en", "text", ["The derivative measures instantaneous change."]),
        ("scan", "text", ["Document search and source citations.", "Digitized with moderate compression."]),
        ("formula", "formula", ["x² + y² = z²"]),
        ("layout", "layout", ["Power Rule", "Find the derivative for each input."]),
    ]
    with httpx.Client(timeout=180, trust_env=False) as http:
        _, token = sign_up(http, auth)
        headers = {"Authorization": f"Bearer {token}"}
        url = "http://127.0.0.1:8083/v1/ocr/advanced"
        assert http.post(url, content=b"data", headers={"Content-Type": "image/png"}).status_code == 401
        assert http.post(url, content=b"data", headers=headers).status_code == 400
        with http.stream("POST", url, content=b"bad image", headers={**headers, "Content-Type": "image/png"}) as response:
            response.raise_for_status()
            assert list(events(response)) == [("processing", {"pipeline": "text"}),
                                               ("error", {"code": "INVALID_INPUT"})]
        for label, pipeline, lines in cases:
            if args.case and label not in args.case:
                continue
            payload, mime = fixture(args.font, lines, scanned=label == "scan", table=label == "layout")
            started = perf_counter()
            with http.stream("POST", url, params={"pipeline": pipeline, "language": "vi" if label == "vi" else "en"},
                             content=payload,
                             headers={**headers, "Content-Type": mime}) as response:
                response.raise_for_status()
                assert response.headers["cache-control"] == "no-store"
                received = list(events(response))
            assert len(received) == 2 and received[0][0] == "processing", (label, received)
            event, result = received[1]
            assert event == "result", (label, result)
            elapsed = round((perf_counter() - started) * 1000)
            print(f"{label}: {elapsed} ms HTTP, {result['processingMillis']} ms worker, "
                  f"{result['cpuMillis']} ms CPU, {len(result['blocks'])} blocks", flush=True)
            extracted = normalized(result["text"])
            expected = normalized(" ".join(lines))
            if pipeline == "text":
                matches = sum(match.size for match in SequenceMatcher(None, expected, extracted, autojunk=False).get_matching_blocks())
                print(f"{label}: matching characters {matches}/{len(expected)}; text={result['text']!r}", flush=True)
                assert expected == extracted, (label, expected, extracted)
            elif pipeline == "formula":
                compact = re.sub(r"[\s{}]", "", extracted)
                assert any(block["kind"] == "formula" for block in result["blocks"])
                assert "x^2+y^2=z^2" in compact, (label, extracted)
            else:
                assert "power rule" in extracted and "find the derivative" in extracted
                assert any(block["kind"] == "table" for block in result["blocks"]), (label, result["blocks"])


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--font", type=Path, required=True, help="TrueType font with Vietnamese glyphs.")
    parser.add_argument("--case", choices=("vi", "en", "scan", "formula", "layout"), action="append")
    run(parser.parse_args())
