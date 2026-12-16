import math
from datetime import timedelta
from typing import List

import numpy as np
import pandas as pd
from sklearn.linear_model import Ridge

from app.schemas import (
    DemandForecastRequest,
    DemandForecastResponse,
    ForecastBucket,
    ModelEvaluationReport,
)


def _prepare_daily_series(request: DemandForecastRequest) -> pd.Series:
    if not request.history:
        return pd.Series(dtype=float)

    df = pd.DataFrame(
        [{"sale_date": pd.Timestamp(p.sale_date), "qty": float(p.quantity_sold)} for p in request.history]
    )
    df = df.groupby("sale_date", as_index=True)["qty"].sum().sort_index()
    full_idx = pd.date_range(df.index.min(), df.index.max(), freq="D")
    return df.reindex(full_idx, fill_value=0.0)


def _build_features(series: pd.Series) -> pd.DataFrame:
    df = pd.DataFrame({"y": series})
    df["t"] = np.arange(len(df), dtype=float)
    dow = df.index.dayofweek.astype(float)
    df["dow_sin"] = np.sin(2.0 * np.pi * dow / 7.0)
    df["dow_cos"] = np.cos(2.0 * np.pi * dow / 7.0)
    df["lag_1"] = df["y"].shift(1).bfill()
    df["lag_7"] = df["y"].shift(7).bfill()
    df["roll_7"] = df["y"].rolling(window=7, min_periods=1).mean().shift(1).bfill()
    return df


def _aggregate_buckets(
    daily_dates: List[pd.Timestamp],
    preds: np.ndarray,
    lowers: np.ndarray,
    uppers: np.ndarray,
    frequency: str,
) -> List[ForecastBucket]:
    freq = frequency.upper()
    out_df = pd.DataFrame(
        {
            "date": daily_dates,
            "pred": np.maximum(0.0, preds),
            "lower": np.maximum(0.0, lowers),
            "upper": np.maximum(0.0, uppers),
        }
    )

    if freq == "DAILY":
        return [
            ForecastBucket(
                period_start=row.date.date(),
                period_end=row.date.date(),
                predicted_quantity=round(float(row.pred), 2),
                lower_bound=round(float(row.lower), 2),
                upper_bound=round(float(row.upper), 2),
            )
            for row in out_df.itertuples()
        ]

    rule = "7D" if freq == "WEEKLY" else "ME"
    out_df["group"] = (
        np.arange(len(out_df)) // 7 if freq == "WEEKLY" else out_df["date"].dt.to_period("M").astype(str)
    )
    buckets: List[ForecastBucket] = []
    for _, grp in out_df.groupby("group", sort=True):
        buckets.append(
            ForecastBucket(
                period_start=grp["date"].min().date(),
                period_end=grp["date"].max().date(),
                predicted_quantity=round(float(grp["pred"].sum()), 2),
                lower_bound=round(float(grp["lower"].sum()), 2),
                upper_bound=round(float(grp["upper"].sum()), 2),
            )
        )
    return buckets


def generate_demand_forecast(request: DemandForecastRequest) -> DemandForecastResponse:
    series = _prepare_daily_series(request)
    freq = request.frequency.upper() if request.frequency.upper() in {"DAILY", "WEEKLY", "MONTHLY"} else "WEEKLY"

    if len(series) < 14:
        # Honest fallback when insufficient history exists — never fabricate ML metrics.
        avg_daily = float(series.mean()) if len(series) > 0 else 0.0
        std_daily = float(series.std(ddof=0)) if len(series) > 1 else max(1.0, avg_daily * 0.5)
        start_date = (series.index.max() + timedelta(days=1)) if len(series) > 0 else pd.Timestamp.utcnow().normalize()
        future_dates = list(pd.date_range(start_date, periods=request.horizon_days, freq="D"))
        preds = np.full(request.horizon_days, max(0.0, avg_daily))
        spread = 1.65 * max(std_daily, 0.5)
        lowers = np.maximum(0.0, preds - spread)
        uppers = preds + spread

        return DemandForecastResponse(
            organization_id=request.organization_id,
            product_id=request.product_id,
            sku=request.sku,
            frequency=freq,
            horizon_days=request.horizon_days,
            evaluation=ModelEvaluationReport(
                model_name="SIMPLE_MOVING_AVG_FALLBACK",
                model_version="v1.0-fallback",
                sufficient_data=False,
                train_observations=len(series),
                test_observations=0,
                baseline_name="OVERALL_DAILY_MEAN",
                baseline_mae=None,
                selected_mae=None,
                wape=None,
                confidence_level="LOW",
                notes=(
                    f"Only {len(series)} daily observation(s) provided (minimum 14 required for "
                    "chronological train/test validation). Using conservative historical mean fallback."
                ),
            ),
            predictions=_aggregate_buckets(future_dates, preds, lowers, uppers, freq),
        )

    # Strict chronological train/test split (no future data leakage)
    test_size = max(3, int(round(len(series) * 0.2)))
    train_size = len(series) - test_size
    train_series = series.iloc[:train_size]
    test_series = series.iloc[train_size:]

    feat_df = _build_features(series)
    feature_cols = ["t", "dow_sin", "dow_cos", "lag_1", "lag_7", "roll_7"]
    X_train = feat_df.iloc[:train_size][feature_cols].to_numpy()
    y_train = train_series.to_numpy()

    model = Ridge(alpha=1.0)
    model.fit(X_train, y_train)

    # Iterative causal forecast on holdout test window (uses prior predictions, never future truth)
    rolling_hist = list(train_series.to_numpy())
    ml_test_preds: List[float] = []
    baseline_test_preds: List[float] = []

    for idx in range(test_size):
        ts = test_series.index[idx]
        t_val = float(train_size + idx)
        dow = float(ts.dayofweek)
        lag_1 = rolling_hist[-1]
        lag_7 = rolling_hist[-7] if len(rolling_hist) >= 7 else lag_1
        roll_7 = float(np.mean(rolling_hist[-7:]))

        baseline_test_preds.append(max(0.0, roll_7))

        x_step = np.array([[
            t_val,
            math.sin(2.0 * math.pi * dow / 7.0),
            math.cos(2.0 * math.pi * dow / 7.0),
            lag_1,
            lag_7,
            roll_7,
        ]])
        y_hat = max(0.0, float(model.predict(x_step)[0]))
        ml_test_preds.append(y_hat)
        rolling_hist.append(y_hat)

    y_true = test_series.to_numpy()
    ml_arr = np.array(ml_test_preds)
    base_arr = np.array(baseline_test_preds)

    baseline_mae = float(np.mean(np.abs(y_true - base_arr)))
    ml_mae = float(np.mean(np.abs(y_true - ml_arr)))
    denom = float(np.sum(np.abs(y_true)))

    use_ml = ml_mae <= baseline_mae
    chosen_arr = ml_arr if use_ml else base_arr
    selected_mae = ml_mae if use_ml else baseline_mae
    wape = round(float(np.sum(np.abs(y_true - chosen_arr)) / denom), 4) if denom > 0 else None

    residual_std = float(np.std(y_true - chosen_arr, ddof=0))
    residual_std = max(residual_std, 0.25)

    # Retrain chosen approach on full history before emitting horizon predictions
    full_X = feat_df[feature_cols].to_numpy()
    full_y = series.to_numpy()
    full_model = Ridge(alpha=1.0).fit(full_X, full_y)

    full_hist = list(full_y)
    start_future = series.index.max() + timedelta(days=1)
    future_dates = list(pd.date_range(start_future, periods=request.horizon_days, freq="D"))
    future_preds: List[float] = []
    future_lowers: List[float] = []
    future_uppers: List[float] = []

    for h_idx, ts in enumerate(future_dates):
        roll_7 = float(np.mean(full_hist[-7:]))
        if use_ml:
            dow = float(ts.dayofweek)
            x_step = np.array([[
                float(len(series) + h_idx),
                math.sin(2.0 * math.pi * dow / 7.0),
                math.cos(2.0 * math.pi * dow / 7.0),
                full_hist[-1],
                full_hist[-7] if len(full_hist) >= 7 else full_hist[-1],
                roll_7,
            ]])
            pred = max(0.0, float(full_model.predict(x_step)[0]))
        else:
            pred = max(0.0, roll_7)

        horizon_scale = math.sqrt(1.0 + h_idx / 14.0)
        band = 1.645 * residual_std * horizon_scale
        future_preds.append(pred)
        future_lowers.append(max(0.0, pred - band))
        future_uppers.append(pred + band)
        full_hist.append(pred)

    if wape is not None and wape <= 0.20:
        confidence = "HIGH"
    elif wape is not None and wape <= 0.45:
        confidence = "MEDIUM"
    else:
        confidence = "LOW"

    return DemandForecastResponse(
        organization_id=request.organization_id,
        product_id=request.product_id,
        sku=request.sku,
        frequency=freq,
        horizon_days=request.horizon_days,
        evaluation=ModelEvaluationReport(
            model_name="RIDGE_SEASONAL_AUTOREGRESSIVE" if use_ml else "ROLLING_7D_MOVING_AVG",
            model_version="v1.0-sklearn-ridge",
            sufficient_data=True,
            train_observations=train_size,
            test_observations=test_size,
            baseline_name="ROLLING_7D_MOVING_AVG",
            baseline_mae=round(baseline_mae, 4),
            selected_mae=round(selected_mae, 4),
            wape=wape,
            confidence_level=confidence,
            notes=(
                "Evaluated with strict chronological 80/20 holdout split against 7-day moving average baseline. "
                + ("Selected Ridge regression." if use_ml else "Baseline moving average outperformed Ridge; selected baseline.")
            ),
        ),
        predictions=_aggregate_buckets(
            future_dates, np.array(future_preds), np.array(future_lowers), np.array(future_uppers), freq
        ),
    )
