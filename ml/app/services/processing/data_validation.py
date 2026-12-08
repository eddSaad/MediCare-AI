import os
import sys
import tempfile
import gzip
import io

import pandas as pd

from app.services.storage.s3_service import S3Service

RAW_PREFIX = "raw/nhanes/2021-2023/"

# required = must exist (used by datasets 1-7 or the cleaning rules)
# optional = columns of the unified dataset that no dataset uses (warning only)
FILES = {
    "DEMO_L": {
        "required": ["SEQN", "RIDAGEYR", "RIAGENDR", "DMDEDUC2", "RIDEXPRG"],
        "optional": ["RIDRETH3", "DMDMARTZ", "DMDHHSIZ", "DMDBORN4", "INDFMPIR"],
    },
    "BMX_L": {
        "required": ["SEQN", "BMXWAIST", "BMXHIP"],
        "optional": ["BMXLEG", "BMXARML", "BMXARMC", "BMXBMI", "BMXHT"],
    },
    "BPQ_L": {
        "required": ["SEQN", "BPQ020", "BPQ080", "BPQ101D"],
        "optional": [],
    },
    "DIQ_L": {
        "required": ["SEQN", "DIQ010"],
        "optional": [],
    },
    "GHB_L": {
        "required": ["SEQN", "LBXGH"],
        "optional": [],
    },
    "GLU_L": {
        "required": ["SEQN", "LBXGLU"],
        "optional": [],
    },
    "MCQ_L": {
        "required": ["SEQN"],
        "optional": [
            "MCQ010", "MCQ035", "MCQ040", "MCQ050", "MCQ053",
            "MCQ160A", "MCQ160B", "MCQ160C", "MCQ160D", "MCQ160E", "MCQ160F",
            "MCQ160L", "MCQ160M", "MCQ160P", "MCQ170L", "MCQ170M",
            "MCQ220", "MCQ550", "MCQ560", "AGQ030",
        ],
    },
    "PAQ_L": {
        "required": ["SEQN", "PAD810Q", "PAD810U", "PAD820"],
        "optional": [],
    },
    "SLQ_L": {
        "required": ["SEQN", "SLD012"],
        "optional": ["SLD013"],
    },
    "SMQ_L": {
        "required": ["SEQN", "SMQ020", "SMQ040"],
        "optional": ["SMD641", "SMD650"],
    },
    "WHQ_L": {
        "required": ["SEQN", "WHD010", "WHD020"],
        "optional": [],
    },
}

# Survey weights / design variables: must exist in at least one file
UNION_COLUMNS = [
    "WTINT2YR", "WTMEC2YR", "WTPH2YR", "WTSAF2YR", "SDMVSTRA", "SDMVPSU",
]

ALLOWED_VALUES = {
    "DIQ010": {1, 2, 3, 7, 9},
    "RIAGENDR": {1, 2},
    "RIDEXPRG": {1, 2, 3},
    "DMDEDUC2": {1, 2, 3, 4, 5, 7, 9},
    "BPQ020": {1, 2, 7, 9},
    "BPQ080": {1, 2, 7, 9},
    "BPQ101D": {1, 2, 7, 9},
    "SMQ020": {1, 2, 7, 9},
    "SMQ040": {1, 2, 3, 7, 9},
    "PAD810U": {"D", "W", "M", "Y"},
}

NON_NEGATIVE = ["BMXWAIST", "BMXHIP", "LBXGH", "LBXGLU", "SLD012", "WHD010", "WHD020"]

NON_NUMERIC_OK = {"PAD810U"}


def s3_key(name: str) -> str:
    return f"{RAW_PREFIX}{name}.xpt"


def load_raw(s3: S3Service) -> dict:
    frames = {}

    with tempfile.TemporaryDirectory() as tmp:
        for name in FILES:
            local = os.path.join(tmp, f"{name}.xpt")

            print(f"Downloading {s3_key(name)}")
            s3.download_file(s3_key(name), local)

            with open(local, "rb") as f:
                content = f.read()

            # Detect and decompress GZIP files
            if content[:2] == b"\x1f\x8b":
                content = gzip.decompress(content)

            frames[name] = pd.read_sas(
                io.BytesIO(content),
                format="xport",
                encoding="utf-8"
            )

            print(
                f"  read {name}: {len(frames[name])} rows, "
                f"{frames[name].shape[1]} columns"
            )

    return frames

def validate() -> bool:
    s3 = S3Service()
    errors, warnings = [], []

    # 1. every file exists in S3
    print(f"Checking {len(FILES)} files exist in S3 under {RAW_PREFIX}")
    missing_files = [n for n in FILES if not s3.file_exists(s3_key(n))]
    for n in missing_files:
        errors.append(f"{n}: file not found in S3 at {s3_key(n)}")
    if missing_files:
        return report(errors, warnings)
    print("All files found")

    frames = load_raw(s3)
    demo_ids = set(frames["DEMO_L"]["SEQN"])

    for name, spec in FILES.items():
        df = frames[name]
        print(f"Validating {name}")
        n_before = len(errors)

        # 2. not empty
        if df.empty:
            errors.append(f"{name}: no rows")
            continue

        # 3. required / optional columns
        for col in spec["required"]:
            if col not in df.columns:
                errors.append(f"{name}: required column {col} missing")
        for col in spec["optional"]:
            if col not in df.columns:
                warnings.append(f"{name}: optional column {col} missing")

        # 4. SEQN
        if "SEQN" in df.columns:
            if df["SEQN"].isna().any():
                errors.append(f"{name}: SEQN has nulls")
            if df["SEQN"].duplicated().any():
                errors.append(f"{name}: SEQN has duplicates")
            if not set(df["SEQN"]).issubset(demo_ids):
                errors.append(f"{name}: SEQN values not found in DEMO_L")

        # 5. dtypes
        for col in spec["required"] + spec["optional"]:
            if col in df.columns and col not in NON_NUMERIC_OK:
                if not pd.api.types.is_numeric_dtype(df[col]):
                    errors.append(f"{name}: {col} is not numeric ({df[col].dtype})")

        # 6. allowed values
        for col, allowed in ALLOWED_VALUES.items():
            if col in df.columns:
                values = df[col].dropna()
                if col == "PAD810U":
                    values = values.astype(str).str.strip()
                    values = values[values != ""]
                bad = set(values.unique()) - allowed
                if bad:
                    errors.append(f"{name}: {col} has unexpected values {sorted(bad, key=str)}")

        # 7. ranges
        if "RIDAGEYR" in df.columns:
            age = df["RIDAGEYR"].dropna()
            if ((age < 0) | (age > 80)).any():
                errors.append(f"{name}: RIDAGEYR outside 0-80")
        for col in NON_NEGATIVE:
            if col in df.columns and pd.api.types.is_numeric_dtype(df[col]):
                values = df[col].dropna()
                # special codes (7777/9999) are allowed; only negatives are invalid
                if (values < 0).any():
                    errors.append(f"{name}: {col} has negative values")
        if "SLD012" in df.columns and (df["SLD012"].dropna() > 24).any():
            errors.append(f"{name}: SLD012 above 24 hours")

        print(f"  {name}: {len(errors) - n_before} error(s)")

    # 8. weights / design variables found in at least one file
    print("Checking weights and design variables")
    present = set()
    for df in frames.values():
        present |= set(df.columns)
    for col in UNION_COLUMNS:
        if col not in present:
            errors.append(f"{col}: not found in any raw file")

    # 9. target availability
    print("Checking target DIQ010")
    diq = frames["DIQ_L"]
    if "DIQ010" in diq.columns:
        n_target = diq["DIQ010"].isin([1, 2]).sum()
        print(f"  DIQ010 usable rows (1 or 2): {n_target}")
        if n_target == 0:
            errors.append("DIQ010: no usable rows (values 1 or 2)")

    return report(errors, warnings)


def report(errors: list, warnings: list) -> bool:
    for w in warnings:
        print(f"WARNING  {w}")
    for e in errors:
        print(f"ERROR    {e}")
    print(f"\n{len(errors)} error(s), {len(warnings)} warning(s)")
    return not errors


if __name__ == "__main__":
    sys.exit(0 if validate() else 1)