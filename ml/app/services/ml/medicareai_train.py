import boto3


AWS_REGION = "eu-north-1"

BUCKET_NAME = "medicare-ai-data-storage"

s3 = boto3.client(
    "s3",
    region_name=AWS_REGION
)

response = s3.list_objects_v2(
    Bucket=BUCKET_NAME,
    MaxKeys=10
)

for obj in response.get("Contents", []):
    print(obj["Key"])

S3_KEY = "processed/nhanes/2021-2023/datasets/dataset_2_non_lab_full.csv"

LOCAL_PATH = "/content/dataset_2_non_lab_full.csv"

s3.download_file(
    BUCKET_NAME,
    S3_KEY,
    LOCAL_PATH
)

import pandas as pd
import numpy as np

df = pd.read_csv(LOCAL_PATH)

print("Dataset shape:", df.shape)

df.columns.tolist()

df.info()

print("Missing values:")
print(df.isnull().sum().sort_values(ascending=False))

print(df["diabetes_dx"].value_counts())
print(df["diabetes_dx"].value_counts(normalize=True) * 100)

categorical_cols = ["RIAGENDR", "BPQ020", "BPQ080", "DMDEDUC2"]

for col in categorical_cols:
    print(f"\n{col}")
    print(df[col].value_counts().sort_index())

df[["RIDAGEYR", "BMI_self", "WHR"]].describe()

import matplotlib.pyplot as plt

plt.figure(figsize=(8, 5))
plt.boxplot(df["BMI_self"])
plt.title("BMI Distribution")
plt.ylabel("BMI")
plt.show()

Q1 = df["BMI_self"].quantile(0.25)
Q3 = df["BMI_self"].quantile(0.75)

IQR = Q3 - Q1

lower_bound = Q1 - 1.5 * IQR
upper_bound = Q3 + 1.5 * IQR

outliers = df[
    (df["BMI_self"] < lower_bound) |
    (df["BMI_self"] > upper_bound)
]

print("Lower boundary:", lower_bound)
print("Upper boundary:", upper_bound)
print("Number of outliers:", len(outliers))
print("Percentage:", len(outliers) / len(df) * 100)

print("\nHighest BMI values:")
print(df["BMI_self"].nlargest(10))

# Lowest BMI values
print("Lowest BMI values:")
print(
    df.nsmallest(10, "BMI_self")[
        ["SEQN", "BMI_self", "RIDAGEYR", "diabetes_dx"]
    ]
)

# Highest BMI values
print("\nHighest BMI values:")
print(
    df.nlargest(10, "BMI_self")[
        ["SEQN", "BMI_self", "RIDAGEYR", "diabetes_dx"]
    ]
)

features = [
    "RIDAGEYR",
    "RIAGENDR",
    "BMI_self",
    "BPQ020",
    "WHR",
    "BPQ080",
    "DMDEDUC2"
]

X = df[features]
y = df["diabetes_dx"]

print("X shape:", X.shape)
print("y shape:", y.shape)

from sklearn.model_selection import train_test_split

X_train, X_test, y_train, y_test = train_test_split(
    X,
    y,
    test_size=0.2,
    random_state=42,
    stratify=y
)

print("Training set:", X_train.shape)
print("Testing set:", X_test.shape)

print("\nTraining target distribution:")
print(y_train.value_counts(normalize=True) * 100)

print("\nTesting target distribution:")
print(y_test.value_counts(normalize=True) * 100)

numerical_features = [
    "RIDAGEYR",
    "BMI_self",
    "WHR"
]

categorical_features = [
    "RIAGENDR",
    "BPQ020",
    "BPQ080",
    "DMDEDUC2"
]

from sklearn.compose import ColumnTransformer
from sklearn.preprocessing import StandardScaler, OneHotEncoder

preprocessor = ColumnTransformer(
    transformers=[
        ("num", StandardScaler(), numerical_features),
        ("cat", OneHotEncoder(drop="first", handle_unknown="ignore"), categorical_features)
    ]
)

X_train_processed = preprocessor.fit_transform(X_train)

X_test_processed = preprocessor.transform(X_test)

print("Training shape:", X_train_processed.shape)
print("Testing shape:", X_test_processed.shape)

from sklearn.linear_model import LogisticRegression

model_baseline = LogisticRegression(
    random_state=42,
    max_iter=1000
)

model_baseline.fit(X_train_processed, y_train)

from sklearn.metrics import (
    accuracy_score,
    precision_score,
    recall_score,
    f1_score,
    roc_auc_score,
    confusion_matrix,
    classification_report
)

# Predictions
y_pred = model_baseline.predict(X_test_processed)

# Probabilities for class 1
y_proba = model_baseline.predict_proba(X_test_processed)[:, 1]

# Evaluation
print("Accuracy:", accuracy_score(y_test, y_pred))
print("Precision:", precision_score(y_test, y_pred))
print("Recall:", recall_score(y_test, y_pred))
print("F1-score:", f1_score(y_test, y_pred))
print("ROC-AUC:", roc_auc_score(y_test, y_proba))

print("\nConfusion Matrix:")
print(confusion_matrix(y_test, y_pred))

print("\nClassification Report:")
print(classification_report(y_test, y_pred))

model_balanced = LogisticRegression(
    class_weight="balanced",
    random_state=42,
    max_iter=1000
)

model_balanced.fit(X_train_processed, y_train)

y_pred_balanced = model_balanced.predict(X_test_processed)

y_proba_balanced = model_balanced.predict_proba(
    X_test_processed
)[:, 1]

print("Accuracy:", accuracy_score(y_test, y_pred_balanced))
print("Precision:", precision_score(y_test, y_pred_balanced))
print("Recall:", recall_score(y_test, y_pred_balanced))
print("F1-score:", f1_score(y_test, y_pred_balanced))
print("ROC-AUC:", roc_auc_score(y_test, y_proba_balanced))

print("\nConfusion Matrix:")
print(confusion_matrix(y_test, y_pred_balanced))

print("\nClassification Report:")
print(classification_report(y_test, y_pred_balanced))

from sklearn.pipeline import Pipeline
from sklearn.linear_model import LogisticRegression
from sklearn.compose import ColumnTransformer
from sklearn.preprocessing import StandardScaler, OneHotEncoder

preprocessor = ColumnTransformer(
    transformers=[
        ("num", StandardScaler(), numerical_features),
        ("cat", OneHotEncoder(drop="first", handle_unknown="ignore"), categorical_features)
    ]
)

pipeline = Pipeline([
    ("preprocessor", preprocessor),
    ("model", LogisticRegression(
        class_weight="balanced",
        random_state=42,
        max_iter=1000
    ))
])

from sklearn.model_selection import StratifiedKFold, cross_validate

cv = StratifiedKFold(
    n_splits=5,
    shuffle=True,
    random_state=42
)

scoring = {
    "accuracy": "accuracy",
    "precision": "precision",
    "recall": "recall",
    "f1": "f1",
    "roc_auc": "roc_auc"
}

cv_results = cross_validate(
    pipeline,
    X_train,
    y_train,
    cv=cv,
    scoring=scoring
)

for metric in scoring:
    scores = cv_results[f"test_{metric}"]
    print(f"{metric}: {scores.mean():.4f} (+/- {scores.std():.4f})")


from imblearn.pipeline import Pipeline as ImbPipeline
from imblearn.over_sampling import RandomOverSampler
from sklearn.linear_model import LogisticRegression

pipeline_oversampling = ImbPipeline([
    ("preprocessor", preprocessor),
    ("oversampler", RandomOverSampler(random_state=42)),
    ("model", LogisticRegression(
        random_state=42,
        max_iter=1000
    ))
])

cv_results_oversampling = cross_validate(
    pipeline_oversampling,
    X_train,
    y_train,
    cv=cv,
    scoring=scoring
)

for metric in scoring:
    scores = cv_results_oversampling[f"test_{metric}"]
    print(f"{metric}: {scores.mean():.4f} (+/- {scores.std():.4f})")

from sklearn.model_selection import GridSearchCV

param_grid = {
    "model__C": [0.001, 0.01, 0.1, 1, 10, 100]
}

grid_search = GridSearchCV(
    estimator=pipeline,
    param_grid=param_grid,
    scoring="f1",
    cv=cv,
    n_jobs=-1,
    verbose=1
)

grid_search.fit(X_train, y_train)

print("Best parameters:", grid_search.best_params_)
print("Best cross-validation F1:", grid_search.best_score_)

import pandas as pd

results = pd.DataFrame(grid_search.cv_results_)

comparison = results[
    ["param_model__C", "mean_test_score", "std_test_score", "rank_test_score"]
].sort_values("rank_test_score")

print(comparison)

best_model = grid_search.best_estimator_

y_proba = best_model.predict_proba(X_test)[:, 1]

from sklearn.model_selection import cross_val_predict

y_proba_oof = cross_val_predict(
    best_model,
    X_train,
    y_train,
    cv=cv,
    method="predict_proba",
    n_jobs=-1
)[:, 1]

print("Number of predictions:", len(y_proba_oof))
print("Minimum probability:", y_proba_oof.min())
print("Maximum probability:", y_proba_oof.max())

import numpy as np
import pandas as pd

from sklearn.metrics import (
    accuracy_score,
    precision_score,
    recall_score,
    f1_score
)

thresholds = np.arange(0.20, 0.71, 0.05)

results = []

for threshold in thresholds:
    y_pred_threshold = (y_proba_oof >= threshold).astype(int)

    results.append({
        "Threshold": threshold,
        "Accuracy": accuracy_score(y_train, y_pred_threshold),
        "Precision": precision_score(y_train, y_pred_threshold),
        "Recall": recall_score(y_train, y_pred_threshold),
        "F1": f1_score(y_train, y_pred_threshold)
    })

threshold_results = pd.DataFrame(results)

print(threshold_results.round(4))

thresholds_fine = np.arange(0.50, 0.56, 0.01)

results_fine = []

for threshold in thresholds_fine:
    y_pred_threshold = (y_proba_oof >= threshold).astype(int)

    results_fine.append({
        "Threshold": threshold,
        "Precision": precision_score(y_train, y_pred_threshold),
        "Recall": recall_score(y_train, y_pred_threshold),
        "F1": f1_score(y_train, y_pred_threshold)
    })

fine_df = pd.DataFrame(results_fine)

print(fine_df.round(4))

best_model = grid_search.best_estimator_

y_proba_test = best_model.predict_proba(X_test)[:, 1]

selected_threshold = 0.53

y_pred_final = (y_proba_test >= selected_threshold).astype(int)

from sklearn.metrics import (
    accuracy_score,
    precision_score,
    recall_score,
    f1_score,
    roc_auc_score,
    confusion_matrix,
    classification_report
)

print("Accuracy:", accuracy_score(y_test, y_pred_final))
print("Precision:", precision_score(y_test, y_pred_final))
print("Recall:", recall_score(y_test, y_pred_final))
print("F1-score:", f1_score(y_test, y_pred_final))
print("ROC-AUC:", roc_auc_score(y_test, y_proba_test))

print("\nConfusion Matrix:")
print(confusion_matrix(y_test, y_pred_final))

print("\nClassification Report:")
print(classification_report(y_test, y_pred_final))

import joblib
import sklearn

model_bundle = {
    "model": best_model,
    "threshold": 0.53,
    "features": features,
    "sklearn_version": sklearn.__version__
}

joblib.dump(model_bundle, "diabetes_risk_model.joblib")

from google.colab import files

files.download("diabetes_risk_model.joblib")

