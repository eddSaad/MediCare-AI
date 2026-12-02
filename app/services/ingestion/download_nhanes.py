from pathlib import Path
import time
import requests
import pandas as pd

DATA_DIR = Path("data/raw")
DATA_DIR.mkdir(exist_ok=True)

BASE = "https://wwwn.cdc.gov/Nchs/Data/Nhanes/Public/{year}/DataFiles/{name}.xpt"
HEADERS = {"User-Agent": "Mozilla/5.0"}

# cycle label -> (folder year in URL, file suffix pattern)
CYCLES = {
    "2021-2023": ("2021", "{c}_L"),    # e.g. DEMO_L
    # "2017-2020": ("2017", "P_{c}"),  # pre-pandemic, e.g. P_DEMO (unverified, check the data page)
}

COMPONENTS = ["DEMO", "BMX", "GHB", "GLU", "DIQ",
              "BPQ", "SMQ", "PAQ", "SLQ", "MCQ"]


def download(url: str, dest: Path, retries: int = 3) -> bool:
    for attempt in range(1, retries + 1):
        try:
            r = requests.get(url, headers=HEADERS, timeout=60)
            if r.status_code == 200 and len(r.content) > 0:
                dest.write_bytes(r.content)
                return True
            print(f"  HTTP {r.status_code} for {url}")
            if r.status_code == 404:
                return False          # wrong file name, no point retrying
        except requests.RequestException as e:
            print(f"  attempt {attempt} failed: {e}")
        time.sleep(2 * attempt)
    return False


def main():
    for cycle, (year, pattern) in CYCLES.items():
        out = DATA_DIR / cycle
        out.mkdir(exist_ok=True)
        print(f"\n== {cycle} ==")
        for comp in COMPONENTS:
            name = pattern.format(c=comp)
            dest = out / f"{name}.xpt"
            if dest.exists() and dest.stat().st_size > 0:
                print(f"{name}: already downloaded")
                continue
            ok = download(BASE.format(year=year, name=name), dest)
            if not ok:
                print(f"{name}: FAILED (find it on the NHANES data page)")
                continue
            try:
                df = pd.read_sas(dest, format="xport")
                print(f"{name}: OK, {df.shape[0]} rows x {df.shape[1]} cols")
            except Exception as e:
                print(f"{name}: downloaded but unreadable ({e})")
                dest.unlink()


if __name__ == "__main__":
    main()