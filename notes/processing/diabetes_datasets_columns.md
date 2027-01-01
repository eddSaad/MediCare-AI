# NHANES 2021–2023 — Diabetes Prediction: Columns Kept per Dataset

Target: `diabetes_dx` = 1 if `DIQ010` == 1 (diagnosed diabetes), 0 if `DIQ010` == 2.

## 1. Predictors

| Column | Meaning | 1 Minimal | 2 Non-lab full | 3 Non-lab + flagged | 4 Clinical | 5 Clinical + FPG | 6 Lifestyle | 7b All, no FPG | 7 All |
|---|---|:-:|:-:|:-:|:-:|:-:|:-:|:-:|:-:|
| `RIDAGEYR` | Age in years | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| `RIAGENDR` | Sex | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| `BMI_self` | BMI from self-reported height and weight (`WHD010`, `WHD020`) | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| `BPQ020` | Ever told you have high blood pressure | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| `WHR` | Waist-to-hip ratio (`BMXWAIST` / `BMXHIP`) | | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| `BPQ080` | Ever told you have high cholesterol | | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| `DMDEDUC2` | Education level | | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ |
| `BPQ101D` | Taking cholesterol medication (**flagged**) | | | ✓ | | |  | ✓ | ✓ |
| `LBXGH` | HbA1c (lab) | | | | ✓ | ✓ |  | ✓ | ✓ |
| `LBXGLU` | Fasting glucose (lab) | | | | | ✓ |  |  | ✓ |
| `SLD012` | Usual sleep hours on weekdays | | | | | | ✓ | ✓ | ✓ |
| `smoke_status` | Smoking: 0 never, 1 former, 2 current (from `SMQ020` + `SMQ040`) | | | | | | ✓ | ✓ | ✓ |
| `vig_min2` | Vigorous activity, minutes per week (from `PAD810Q`, `PAD810U`, `PAD820`; skipped = 0) | | | | | | ✓ | ✓ | ✓ |

**Total predictors:** 4, 7, 8, 8 and 9 in datasets 1 to 5, 10 in dataset 6, 12 in dataset 7b and 13 in dataset 7.

## 2. Dataset summary (cross-validated results)

| # | Dataset | Rows | Prevalence | AUC | PR-AUC |
|---|---|---:|---:|---:|---:|
| 1 | Minimal | 7,659 | 13.6% | 0.797 | 0.343 |
| 2 | Non-lab full | 5,325 | 14.0% | 0.821 | 0.410 |
| 3 | Non-lab + flagged (`BPQ101D`) | 5,309 | 13.9% | 0.838 | 0.446 |
| 4 | Clinical (+ HbA1c) | 5,086 | 14.0% | 0.947 | 0.829 |
| 5 | Clinical + FPG | 2,840 | 13.8% | 0.944 | 0.813 |
| 6 | Non-lab + lifestyle (sleep, smoking, activity) | 5,245 | 14.0% | 0.825 | 0.421 |
| 7b | All columns, no fasting glucose | 4,994 | 13.9% | 0.949 | 0.832 |
| 7 | All columns | 2,802 | 13.7% | 0.946 | 0.816 |

Evaluation: gradient-boosted trees, 5-fold x 3 repeats, stratified, each dataset scored on its own complete rows.

## 3. Columns carried along (not predictors)

| Column | Role |
|---|---|
| `SEQN` | Participant ID |
| `diabetes_dx` | Target |
| `split` | Fixed stratified train/test assignment |
| `WTINT2YR`, `WTMEC2YR`, `WTPH2YR`, `WTSAF2YR` | Survey weights (interview, exam, HbA1c subsample, fasting subsample) |
| `SDMVSTRA`, `SDMVPSU` | Survey design variables |

## 4. Population and cleaning rules

- Adults only (`RIDAGEYR` >= 18); pregnant participants (`RIDEXPRG` == 1) removed.
- `DIQ010` kept only for 1 and 2 (borderline = 3, refused/don't know = 9 and missing are removed).
- Special codes (7/9, 77/99, 777/999, 7777/9999) recoded to NaN only in columns where they are real codes, never for continuous measurements (age, waist, hip, HbA1c, glucose, sleep hours).
- SAS special-missing values (tiny floats such as `5.4e-79`) set to NaN in all float columns.
- No scaling or imputation in the pipeline; both belong inside the modeling pipeline, fitted on training data only.

## 5. Columns dropped from datasets 1–5, and why

| Columns | Reason |
|---|---|
| `BMXLEG`, `BMXARML`, `BMXARMC` | Need an examiner; no gain over `WHR` and BMI |
| `BMXHIP`, `BMXWAIST` (raw) | Replaced by `WHR`; hip is 0.93 correlated with BMI |
| `BMXBMI` (measured) | Replaced by `BMI_self` (same accuracy, 7,670 vs 5,973 rows, user can supply it) |
| Sleep (`SLD012`, `SLD013`, `SLQ*`) | No gain (-0.0007 to +0.0001 AUC) |
| Smoking (`SMQ020`, `SMQ040`, `SMD641`, `SMD650`) | No gain once age, BMI and BP history are known |
| Physical activity (`PAD*`) | Gain within noise (+0.0009 to +0.0029); mostly an age effect |
| `RIDRETH3` | Marginal gain (+0.0046), sensitive variable; optional switch only |
| `MCQ160B` to `MCQ160F` (heart/stroke history) | Noise, and likely consequences of diabetes |
| `MCQ010`, `MCQ160A`, `MCQ160L`, `MCQ160M`, `MCQ160P`, `MCQ220`, `MCQ550`, `MCQ560`, `MCQ053`, `AGQ030` | Near-zero gain |
| `MCQ035`, `MCQ040`, `MCQ050`, `MCQ170M`, `MCQ170L` | 82–95% structurally missing (skip patterns) |
| `DMDMARTZ`, `DMDHHSIZ`, `DMDBORN4`, `INDFMPIR` | Near-zero gain or not something a user can easily provide |
| `BMXHT`, `WHtR` | No gain over `WHR` |

## 6. Notes and caveats

- **`BPQ101D` is flagged:** statins are routinely prescribed to people already diagnosed with diabetes, so part of its signal reflects the diagnosis rather than risk. It appears in dataset 3 only so its effect can be measured.
- **Dataset 5 adds nothing over dataset 4** (0.944 vs 0.947 AUC) and loses almost half the rows; candidate to drop or keep as a documented negative result.
- **Target B** (diagnosed or lab-confirmed: HbA1c >= 6.5 or FPG >= 126) is not stored as a separate dataset. It only makes sense for datasets 1 to 3 on rows with a lab value (5,751 rows, 17.4% positive). Using HbA1c or glucose as predictors with this target would be circular.
- **Row loss from `WHR`:** moving from dataset 1 to 2 loses about 2,300 rows (waist and hip missing for people without the exam) in exchange for about +0.024 AUC.
- **`DMDEDUC2`** is not asked under age 20, so dataset 2 and above also exclude 18–19-year-olds.
- **Inputs to add before building:** `WHD010` and `WHD020` (from `WHQ_L`) must be in the raw merge so `BMI_self` can be computed without downloading anything during a pipeline run.
- Dataset 1 is the only version that needs nothing but things a person already knows; dataset 2 and above need a tape measure for waist and hip.

## 7. Dataset 6 — lifestyle data collection variant

Dataset 6 = dataset 2 + the best candidate from each lifestyle category. It exists mainly to collect useful user data for the future; it is not a clear accuracy gain.

Selection: each candidate was added to dataset 2 on a common set of 5,206 rows with identical repeated CV folds (dataset 2 baseline AUC 0.8223).

| Category | Candidate | d_auc | sd | Selected |
|---|---|---:|---:|:-:|
| Sleep | `SLD012` | -0.0001 | 0.0029 | ✓ |
| Sleep | `SLD013` | -0.0004 | 0.0019 | |
| Sleep | `sleep_avg` | -0.0003 | 0.0026 | |
| Smoking | `SMQ020` | -0.0001 | 0.0009 | |
| Smoking | `smoke_status` | 0.0000 | 0.0011 | ✓ |
| Activity | `act_min2` | 0.0024 | 0.0047 | |
| Activity | `act_any` | 0.0011 | 0.0023 | |
| Activity | `mod_min2` | 0.0009 | 0.0034 | |
| Activity | `vig_min2` | 0.0042 | 0.0042 | ✓ |

Result: AUC 0.8272 vs 0.8223 for dataset 2 on the common rows (gain +0.0048, sd 0.0049, about one standard deviation, so within noise). On its own complete rows dataset 6 has 5,245 rows, AUC 0.825, PR-AUC 0.421 (dataset 2: 5,325 rows, AUC 0.821, PR-AUC 0.410).

Caveats:
- Sleep and smoking candidates are all within noise of zero; the winner within each is essentially arbitrary. `SLD012` and `smoke_status` were kept because they are simple, user-friendly questions.
- Only `vig_min2` shows a gain above zero, and it is about one standard deviation; selecting the maximum of several noisy candidates favors lucky ones.
- `vig_min2` treats skipped questions (SAS special-missing) as zero minutes; this assumption should be validated.
- Pipeline impact: `SLQ_L`, `SMQ_L` and `PAQ_L` are fetched and validated again (columns `SLD012`, `SMQ020`, `SMQ040`, `PAD810Q`, `PAD810U`, `PAD820`).

## 8. Datasets 7 and 7b — all columns (reference ceiling)

- **Dataset 7:** every predictor used in datasets 1–6 (13 columns): the core set, `BPQ101D`, `LBXGH`, `LBXGLU` and the three lifestyle columns.
- **Dataset 7b:** the same without fasting glucose (12 columns), which keeps many more rows.
- These need a blood test, so they are reference models, not candidates for the user-facing form.

Like-for-like comparison on the 2,802 rows that dataset 7 has (repeated CV, identical folds):

| Dataset | AUC | sd | Gain vs dataset 5 | sd of gain |
|---|---:|---:|---:|---:|
| 5 = 2 + HbA1c + FPG | 0.9448 | 0.0111 | 0.0000 | 0.0000 |
| 7b all, no FPG | 0.9417 | 0.0115 | -0.0031 | 0.0040 |
| 7 all columns | 0.9463 | 0.0107 | +0.0016 | 0.0019 |

Reading:
- Adding `BPQ101D` and the three lifestyle columns on top of HbA1c-based datasets changes AUC by +0.0016 (sd 0.0019), which is noise. Once HbA1c is known, the user-friendly columns add essentially nothing.
- 7b vs 5 on common rows (-0.0031, sd 0.0040) is also inconclusive; fasting glucose is not clearly useful, and it halves the sample.
- On its own complete rows 7b has 4,994 rows and AUC 0.9486, versus 0.9466 for dataset 4 (5,086 rows): no meaningful difference.
- Practical clinical model: dataset 4 (simplest, largest sample). Dataset 5 and 7 are documented comparisons.
