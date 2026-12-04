import numpy as np
import pandas as pd

from app.services.processing.data_cleaning import (
    PROCESSED_PREFIX,
    UNIFIED_KEY,
    download_df,
    upload_df,
)
from app.services.storage.s3_service import S3Service

DATASETS_PREFIX = f"{PROCESSED_PREFIX}datasets/"

CORE = ["RIDAGEYR", "RIAGENDR", "BMI_self", "BPQ020"]
NON_LAB = CORE + ["WHR", "BPQ080", "DMDEDUC2"]
LIFESTYLE = ["SLD012", "smoke_status", "vig_min2"]

DATASETS = {
    "dataset_1_minimal": CORE,
    "dataset_2_non_lab_full": NON_LAB,
    "dataset_3_non_lab_flagged": NON_LAB + ["BPQ101D"],
    "dataset_4_clinical": NON_LAB + ["LBXGH"],
    "dataset_5_clinical_fpg": NON_LAB + ["LBXGH", "LBXGLU"],
    "dataset_6_lifestyle": NON_LAB + LIFESTYLE,
    "dataset_7b_all_no_fpg": NON_LAB + ["BPQ101D", "LBXGH"] + LIFESTYLE,
    "dataset_7_all": NON_LAB + ["BPQ101D", "LBXGH", "LBXGLU"] + LIFESTYLE,
}

CARRIED = [
    "SEQN", "diabetes_dx",
    "WTINT2YR", "WTMEC2YR", "WTPH2YR", "WTSAF2YR",
    "SDMVSTRA", "SDMVPSU",
]



# PAD810U unit -> multiplier to get occasions per week
UNIT_TO_WEEK = {"D": 7, "W": 1, "M": 12 / 52, "Y": 1 / 52}


def smoke_status(row_020, row_040):
    if row_020 == 2:
        return 0
    if row_020 == 1:
        if row_040 == 3:
            return 1
        if row_040 in (1, 2):
            return 2
    return np.nan

def transform(df: pd.DataFrame) -> pd.DataFrame:
    df = df.copy()

    # Target
    df["diabetes_dx"] = (df["DIQ010"] == 1).astype(int)

    # BMI from self-reported height (inches) and weight (pounds)
    df["BMI_self"] = (
        703 * df["WHD020"] / df["WHD010"].replace(0, np.nan) ** 2
    )

    # Waist-to-hip ratio
    df["WHR"] = df["BMXWAIST"] / df["BMXHIP"].replace(0, np.nan)

    # Smoking status
    df["smoke_status"] = [
        smoke_status(a, b)
        for a, b in zip(df["SMQ020"], df["SMQ040"])
    ]

    # Convert frequency unit to occasions per week
    unit = (
        df["PAD810U"]
        .apply(lambda x: x.decode().strip() if isinstance(x, bytes) else str(x).strip())
        .map(UNIT_TO_WEEK)
    )

    # Vigorous activity minutes per week
    df["vig_min2"] = df["PAD810Q"] * unit * df["PAD820"]

    # Explicitly reported zero activity
    df.loc[df["PAD810Q"] == 0, "vig_min2"] = 0

    return df


def build_datasets(df: pd.DataFrame) -> dict:
    out = {}
    carried = [c for c in CARRIED if c in df.columns]
    for name, predictors in DATASETS.items():
        subset = df[carried + predictors].dropna(subset=predictors)
        out[name] = subset.reset_index(drop=True)
    return out


def run():
    s3 = S3Service()
    df = transform(download_df(s3, UNIFIED_KEY))

    for name, subset in build_datasets(df).items():
        key = f"{DATASETS_PREFIX}{name}.csv"
        upload_df(s3, subset, key)
        print(
            f"{name}: {len(subset)} rows, "
            f"{subset.shape[1] - len(CARRIED)} predictors, "
            f"prevalence {subset['diabetes_dx'].mean():.1%} -> {key}"
        )


if __name__ == "__main__":
    run()