# based of https://huggingface.co/depth-anything/DA3NESTED-GIANT-LARGE-1.1
import os
os.environ["KMP_DUPLICATE_LIB_OK"] = "TRUE"

import sys
import time
import torch
import numpy as np
from depth_anything_3.api import DepthAnything3


def main():
    device = torch.device("mps" if torch.backends.mps.is_available() else "cpu")

    print("[PYTHON] Loading DA3 model (one time)...", flush=True)
    t0 = time.time()
    model = DepthAnything3.from_pretrained("depth-anything/DA3NESTED-GIANT-LARGE-1.1")
    model = model.to(device=device)
    print(f"[PYTHON] Model ready in {time.time() - t0:.2f}s. Waiting for jobs...", flush=True)

    # Persistent loop: read "<input_path>\t<output_path>" per line from stdin.
    # Blank line or "QUIT" ends the worker.
    for line in sys.stdin:
        line = line.strip()
        if not line or line == "QUIT":
            print("[PYTHON] Shutting down worker.", flush=True)
            break

        parts = line.split("\t")
        if len(parts) != 2:
            print(f"[PYTHON][ERR] Bad job line: {line}", flush=True)
            print("JOB_FAILED", flush=True)
            continue

        input_path, output_path = parts
        try:
            t1 = time.time()
            prediction = model.inference([input_path])
            depth_map = prediction.depth[0]

            with open(output_path, "wb") as f:
                f.write(np.array([depth_map.shape[0], depth_map.shape[1]], dtype=np.int32).tobytes())
                f.write(depth_map.astype(np.float32).tobytes())

            print(f"[PYTHON] Done {os.path.basename(input_path)} in {time.time() - t1:.2f}s", flush=True)
            # Sentinel so Java knows this job is complete and the file is ready.
            print("JOB_DONE", flush=True)
        except Exception as e:
            print(f"[PYTHON][ERR] {e}", flush=True)
            print("JOB_FAILED", flush=True)


if __name__ == "__main__":
    main()