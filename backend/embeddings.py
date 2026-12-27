"""CPU embeddings for multilingual passage retrieval."""

import numpy as np
import onnxruntime as ort
from huggingface_hub import hf_hub_download
from huggingface_hub.errors import LocalEntryNotFoundError
from tokenizers import Tokenizer


MODEL_REPO = "Xenova/paraphrase-multilingual-MiniLM-L12-v2"
MODEL_REVISION = "2c4055b12046f11709e9df2c122e59ffbdc2f900"


def model_file(filename: str, repo=MODEL_REPO, revision=MODEL_REVISION) -> str:
    try:
        return hf_hub_download(repo, filename, revision=revision, token=False, local_files_only=True)
    except LocalEntryNotFoundError:
        return hf_hub_download(repo, filename, revision=revision, token=False)


class MultilingualEncoder:
    def __init__(self, *, repo=MODEL_REPO, revision=MODEL_REVISION, max_tokens=128):
        self.tokenizer = Tokenizer.from_file(model_file("tokenizer.json", repo, revision))
        self.tokenizer.enable_truncation(max_length=max_tokens)
        self.tokenizer.enable_padding(pad_id=self.tokenizer.token_to_id("<pad>"), pad_token="<pad>")

        options = ort.SessionOptions()
        # Leave CPU capacity for the emulator during the seminar.
        options.intra_op_num_threads = 2
        self.session = ort.InferenceSession(
            model_file("onnx/model_quantized.onnx", repo, revision), sess_options=options,
            providers=["CPUExecutionProvider"],
        )
        self.input_names = [entry.name for entry in self.session.get_inputs()]

    def encode(self, texts: list[str]) -> np.ndarray:
        batch = self.tokenizer.encode_batch(texts)
        inputs = {
            "input_ids": np.asarray([item.ids for item in batch], dtype=np.int64),
            "attention_mask": np.asarray([item.attention_mask for item in batch], dtype=np.int64),
            "token_type_ids": np.asarray([item.type_ids for item in batch], dtype=np.int64),
        }
        (hidden_states,) = self.session.run(["last_hidden_state"], {name: inputs[name] for name in self.input_names})
        mask = inputs["attention_mask"][:, :, None].astype(np.float32)
        mean = (hidden_states * mask).sum(axis=1) / mask.sum(axis=1)
        return mean / np.linalg.norm(mean, axis=1, keepdims=True)
