import os
import tempfile

import numpy as np
import pandas as pd

from app.services.processing.data_validation import FILES, UNION_COLUMNS, load_raw
from app.services.storage.s3_service import S3Service

PROCESSED_PREFIX = "processed/nhanes/2021-2023/"
UNIFIED_KEY = f"{PROCESSED_PREFIX}unified_clean.csv"

# Special codes recoded to NaN, only in columns where they are real codes.
# Continuous measurements (age, waist, hip, HbA1c, glucose, sleep hours) are never listed here.
SPECIAL_CODES = {
    "DIQ010": [7, 9],
    "BPQ020": [7, 9],
    "BPQ080": [7, 9],
    "BPQ101D": [7, 9],
    "DMDEDUC2": [7, 9],
    "DMDMARTZ": [77, 99],
    "DMDBORN4": [77, 99],
    "SMQ020": [7, 9],
    "SMQ040": [7, 9],
    "SMD641": [77, 99],
    "SMD650": [777, 999],
    "WHD010": [7777, 9999],
    "WHD020": [7777, 9999],
    "PAD810Q": [7777, 9999],
    "PAD820": [7777, 9999],
    "MCQ010": [7, 9],
    "MCQ035": [7, 9],
    "MCQ040": [7, 9],
    "MCQ050": [7, 9],
    "MCQ053": [7, 9],
    "MCQ160A": [7, 9],
    "MCQ160B": [7, 9],
    "MCQ160C": [7, 9],
    "MCQ160D": [7, 9],
    "MCQ160E": [7, 9],
    "MCQ160F": [7, 9],
    "MCQ160L": [7, 9],
    "MCQ160M": [7, 9],
    "MCQ160P": [7, 9],
    "MCQ170L": [7, 9],
    "MCQ170M": [7, 9],
    "MCQ220": [7, 9],
    "MCQ550": [7, 9],
    "MCQ560": [7, 9],
    "AGQ030": [7, 9],
}


def upload_df(s3: S3Service, df: pd.DataFrame, key: str):
    with tempfile.TemporaryDirectory() as tmp:
        local = os.path.join(tmp, "data.csv")
        df.to_csv(local, index=False)
        s3.upload_file(local, key)

def download_xpt(s3: S3Service, key: str) -> pd.DataFrame:
    with tempfile.TemporaryDirectory() as tmp:
        local = os.path.join(tmp, "data.xpt")
        s3.download_file(key, local)

        return pd.read_sas(
            local,
            format="xport",
            encoding="utf-8"
        )

def download_df(s3: S3Service, key: str) -> pd.DataFrame:
    with tempfile.TemporaryDirectory() as tmp:
        local = os.path.join(tmp, "data.csv")
        s3.download_file(key, local)
        return pd.read_csv(local)   


def build_unified(frames: dict) -> pd.DataFrame:
    df = None
    for name, spec in FILES.items():
        frame = frames[name]
        wanted = ["SEQN"] + spec["required"] + spec["optional"] + UNION_COLUMNS
        cols = [c for c in dict.fromkeys(wanted) if c in frame.columns]
        if df is None:
            df = frame[cols].copy()
            continue
        cols = [c for c in cols if c == "SEQN" or c not in df.columns]
        df = df.merge(frame[cols], on="SEQN", how="left")
    return df


def clean() -> pd.DataFrame:
    s3 = S3Service()
    print("Loading raw files")
    frames = load_raw(s3)

    print("Merging into unified dataset")
    df = build_unified(frames)
    print(f"unified (raw merge): {len(df)} rows, {df.shape[1]} columns")

    # SAS special-missing (tiny floats such as 5.4e-79) -> NaN in all float columns
    print("Setting SAS special-missing values to NaN")
    n_sas = 0
    for col in df.select_dtypes("float").columns:
        tiny = (df[col] != 0) & (df[col].abs() < 1e-20)
        n_sas += int(tiny.sum())
        df.loc[tiny, col] = np.nan
    print(f"  {n_sas} cells set to NaN")

    # special codes -> NaN
    print("Recoding special codes to NaN")
    n_codes = 0
    for col, codes in SPECIAL_CODES.items():
        if col in df.columns:
            n_col = int(df[col].isin(codes).sum())
            n_codes += n_col
            df[col] = df[col].replace(codes, np.nan)
            print(f"  {col}: {n_col} cells")
    print(f"  {n_codes} cells set to NaN in total")

    print("Filtering population")
    # population
    df = df[df["RIDAGEYR"] >= 18]
    print(f"adults only: {len(df)} rows")
    df = df[df["RIDEXPRG"] != 1]
    print(f"pregnant removed: {len(df)} rows")
    df = df[df["DIQ010"].isin([1, 2])]
    print(f"target DIQ010 in (1, 2): {len(df)} rows")

    df = df.reset_index(drop=True)
    upload_df(s3, df, UNIFIED_KEY)
    print(f"stored: {UNIFIED_KEY}")
    return df


if __name__ == "__main__":
    clean()