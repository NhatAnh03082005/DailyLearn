"""PP-OCRv5 with a Vietnamese CTC vocabulary, decoded on CPU."""

import math
from pathlib import Path

import cv2
import numpy as np
import onnxruntime
from paddleocr import TextDetection

from .advanced_ocr import OcrBlock
from .embeddings import model_file

REPOSITORY = "dekthedev/PP-OCRv5-mobile-rec-vi-synth-RK3588"
REVISION = "6bf8e49a3e20eefc3b1f719b49038d22cba57706"


class VietnameseTextPipeline:
    def __init__(self, cpu):
        self.detector = TextDetection(model_name="PP-OCRv5_mobile_det", **cpu)
        options = onnxruntime.SessionOptions()
        options.intra_op_num_threads = 2
        self.session = onnxruntime.InferenceSession(
            model_file("ppocrv5_vi_rec.onnx", REPOSITORY, REVISION), sess_options=options,
            providers=["CPUExecutionProvider"],
        )
        dictionary = Path(model_file("vi_dict.txt", REPOSITORY, REVISION)).read_text(encoding="utf-8").splitlines()
        self.characters = ["", *dictionary, " "]

    @staticmethod
    def crop(image, polygon):
        quad = np.asarray(polygon, dtype=np.float32)
        top_left, top_right, bottom_right, bottom_left = quad
        width = max(1, round(max(np.linalg.norm(top_left - top_right), np.linalg.norm(bottom_left - bottom_right))))
        height = max(1, round(max(np.linalg.norm(top_left - bottom_left), np.linalg.norm(top_right - bottom_right))))
        if width < 2 or height < 2:
            return None
        destination = np.asarray([[0, 0], [width - 1, 0], [width - 1, height - 1], [0, height - 1]], dtype=np.float32)
        crop = cv2.warpPerspective(image, cv2.getPerspectiveTransform(quad, destination), (width, height),
                                   borderMode=cv2.BORDER_REPLICATE)
        return np.rot90(crop) if height >= 1.5 * width else crop

    def recognize(self, crop):
        height, width = crop.shape[:2]
        width = min(1280, math.ceil(width * 48 / height))
        padded_width = next(size for size in (320, 640, 1280) if size >= width)
        resized = cv2.resize(crop, (width, 48)).astype(np.float32) / 127.5 - 1
        encoded = np.zeros((1, 3, 48, padded_width), dtype=np.float32)
        encoded[0, :, :, :width] = resized.transpose(2, 0, 1)
        scores, = self.session.run(None, {"x": encoded})
        if scores.shape[2] != len(self.characters):
            raise ValueError("Recognizer output vocabulary does not match its dictionary.")
        scores = scores[0]
        ids = scores.argmax(axis=1)
        kept = np.logical_and(ids != 0, np.r_[True, ids[1:] != ids[:-1]])
        text = "".join(self.characters[index] for index in ids[kept]).strip()
        confidence = float(scores[np.arange(len(ids)), ids][kept].mean()) if kept.any() else None
        return text, confidence

    def predict_blocks(self, image):
        result, = self.detector.predict(input=image)
        polygons = sorted(result.json["res"]["dt_polys"], key=lambda points: (points[0][1], points[0][0]))
        blocks = []
        for polygon in polygons:
            crop = self.crop(image, polygon)
            if crop is None:
                continue
            text, confidence = self.recognize(crop)
            box = (min(p[0] for p in polygon), min(p[1] for p in polygon),
                   max(p[0] for p in polygon), max(p[1] for p in polygon))
            blocks.append(OcrBlock("text", text, tuple(map(int, box)), confidence))
        return blocks
