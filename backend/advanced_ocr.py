"""Local PaddleOCR inference and normalization. No external OCR service is used."""

from dataclasses import asdict, dataclass
from io import BytesIO
from time import perf_counter, process_time

MAX_IMAGE_BYTES = 8 * 1024 * 1024
MAX_IMAGE_PIXELS = 16_000_000
IMAGE_TYPES = {"image/jpeg": "JPEG", "image/png": "PNG"}
PIPELINES = ("text", "formula", "layout")


@dataclass(frozen=True)
class OcrBlock:
    kind: str
    content: str
    box: tuple[int, ...] | None = None
    confidence: float | None = None


def _load_image(payload, mime_type):
    import numpy as np
    from PIL import Image, ImageOps

    with Image.open(BytesIO(payload), formats=[IMAGE_TYPES[mime_type]]) as image:
        if image.width * image.height > MAX_IMAGE_PIXELS or getattr(image, "n_frames", 1) != 1:
            raise ValueError("Image dimensions or page count exceed the processing limit.")
        # Paddle consumes BGR arrays. Copy the flipped channel view to contiguous memory.
        return np.ascontiguousarray(np.asarray(ImageOps.exif_transpose(image).convert("RGB"))[:, :, ::-1])


def _load_pipeline(kind, language):
    from paddleocr import FormulaRecognition, PaddleOCR, PPStructureV3

    cpu = {"device": "cpu", "enable_mkldnn": False, "cpu_threads": 2}
    text_models = {"text_detection_model_name": "PP-OCRv5_mobile_det",
                   "text_recognition_model_name": "latin_PP-OCRv5_mobile_rec"}
    no_preprocess = {"use_doc_orientation_classify": False, "use_doc_unwarping": False,
                     "use_textline_orientation": False}
    if kind == "formula":
        return FormulaRecognition(model_name="PP-FormulaNet-S", **cpu)
    if kind == "text":
        if language == "vi":
            from .ocr_vietnamese import VietnameseTextPipeline

            return VietnameseTextPipeline(cpu)
        return PaddleOCR(**cpu, **text_models, **no_preprocess)
    return PPStructureV3(**cpu, **text_models, **no_preprocess, formula_recognition_model_name="PP-FormulaNet-S",
                         use_formula_recognition=True, use_table_recognition=True,
                         use_chart_recognition=False, use_seal_recognition=False)


def _blocks(result, pipeline):
    if pipeline == "formula":
        return [OcrBlock("formula", result["rec_formula"])]
    if pipeline == "text":
        return [OcrBlock("text", text, tuple(int(value) for value in box), float(score))
                for text, box, score in zip(result["rec_texts"], result["rec_boxes"], result["rec_scores"], strict=True)]
    return [OcrBlock(block["block_label"] if block["block_label"] in ("formula", "table") else "text",
                     block["block_content"], tuple(int(value) for value in block["block_bbox"]))
            for block in result["parsing_res_list"]]


def run_ocr_job(pipe):
    """Isolate native models from the server process and retain only the most recently used pipeline."""
    from PIL import Image

    loaded_kind, model = None, None
    try:
        while True:
            kind, language, mime_type, payload = pipe.recv()
            try:
                image = _load_image(payload, mime_type)
            except (OSError, ValueError, Image.DecompressionBombError):
                pipe.send(("INVALID_INPUT", None))
                del payload
                continue
            try:
                started, cpu = perf_counter(), process_time()
                selection = (kind, language if kind == "text" else None)
                if loaded_kind != selection:
                    loaded_kind, model = None, None
                    model = _load_pipeline(kind, language)
                    loaded_kind = selection
                if kind == "text" and language == "vi":
                    blocks = model.predict_blocks(image)
                else:
                    result, = model.predict(input=image)
                    blocks = _blocks(result.json["res"], kind)
                blocks = [block for block in blocks if block.content.strip()]
                pipe.send(("OK", {
                    "pipeline": kind, "text": "\n".join(block.content for block in blocks),
                    "blocks": [asdict(block) for block in blocks],
                    "processingMillis": round((perf_counter() - started) * 1000),
                    "cpuMillis": round((process_time() - cpu) * 1000),
                }))
            except Exception:
                pipe.send(("UNAVAILABLE", None))
            finally:
                del payload, image
    except (EOFError, BrokenPipeError):
        pass
    finally:
        pipe.close()
