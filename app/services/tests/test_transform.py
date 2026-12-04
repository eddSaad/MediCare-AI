import numpy as np
import pandas as pd

from app.services.processing.data_transformation import transform


def test_transform():
    df = pd.DataFrame({
        "DIQ010": [1, 2, 1, 2],
        "WHD010": [70, 65, 72, 68],
        "WHD020": [180, 150, 200, 160],
        "BMXWAIST": [95, 85, 100, 90],
        "BMXHIP": [105, 100, 110, 95],
        "SMQ020": [1, 2, 1, 1],
        "SMQ040": [3, np.nan, 1, 2],
        "PAD810Q": [3, 0, 2, np.nan],
        "PAD810U": [b"W", np.nan, b"D", np.nan],
        "PAD820": [30, np.nan, 20, np.nan],
    })

    result = transform(df)

    # Target
    assert result["diabetes_dx"].tolist() == [1, 0, 1, 0]

    # BMI
    expected_bmi = 703 * df["WHD020"] / df["WHD010"] ** 2
    pd.testing.assert_series_equal(
        result["BMI_self"], expected_bmi, check_names=False
    )

    # Waist-to-hip ratio
    expected_whr = df["BMXWAIST"] / df["BMXHIP"]
    pd.testing.assert_series_equal(
        result["WHR"], expected_whr, check_names=False
    )

    # Vigorous activity minutes per week
    assert result["vig_min2"].iloc[0] == 90
    assert result["vig_min2"].iloc[1] == 0
    assert result["vig_min2"].iloc[2] == 280
    assert pd.isna(result["vig_min2"].iloc[3])

    # Original DataFrame should remain unchanged
    assert "diabetes_dx" not in df.columns

    print("All transformation tests passed!")


if __name__ == "__main__":
    test_transform()
