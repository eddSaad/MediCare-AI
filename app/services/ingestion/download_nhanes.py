from app.services.storage.s3_service import S3Service

from pathlib import Path
import time
import requests
import pandas as pd

s3 = S3Service()



BASE = "https://wwwn.cdc.gov/Nchs/Data/Nhanes/Public/{year}/DataFiles/{name}.xpt"
HEADERS = {"User-Agent": "Mozilla/5.0"}

# cycle label -> (folder year in URL, file suffix pattern)
CYCLES = {
    "2021-2023": ("2021", "{c}_L"),    # e.g. DEMO_L
    # "2017-2020": ("2017", "P_{c}"),  # pre-pandemic, e.g. P_DEMO (unverified, check the data page)
}

COMPONENTS = ["DEMO", "BMX", "GHB", "GLU", "DIQ",
              "BPQ", "SMQ", "PAQ", "SLQ", "MCQ", "WHQ"]


def download(url: str, s3_key: str, retries: int = 3) -> bool:
    for attempt in range(1, retries + 1):
        try:
            response = requests.get(
                url,
                headers=HEADERS,
                timeout=60,
                stream=True
            )

            response.raise_for_status()

            try:
                s3.s3.upload_fileobj(
                    response.raw,
                    s3.bucket_name,
                    s3_key
                )
            finally:
                response.close()

            return True

        except requests.RequestException as e:
            print(f"Attempt {attempt} failed: {e}")
        except Exception as e:
            print(f"S3 upload failed: {e}")

        time.sleep(2 * attempt)

    return False

    
def main():
    for cycle, (year, pattern) in CYCLES.items():
        print(f"\n== {cycle} ==")

        for comp in COMPONENTS:
            name = pattern.format(c=comp)
            s3_key = f"raw/nhanes/{cycle}/{name}.xpt"

            if s3.file_exists(s3_key):
                print(f"{name}: already exists in S3, skipping")
                continue

            ok = download(
                BASE.format(year=year, name=name),
                s3_key
            )

            if ok:
                print(f"{name}: uploaded to S3")
            else:
                print(f"{name}: failed to download/upload")

if __name__ == "__main__":
    main()