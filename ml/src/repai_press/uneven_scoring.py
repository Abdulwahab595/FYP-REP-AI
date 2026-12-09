"""Issue-specific uncertainty states; no reuse of extension-specific class names."""
import math


def margin_state(score, low=.2, high=.8):
    if not math.isfinite(score) or not 0 <= score <= 1 or not 0 < low < .5 < high < 1:
        raise ValueError("invalid_uneven_margin_score")
    return "UNEVEN_PRESS" if score >= high else "NO_UNEVEN_PRESS" if score <= low else "UNKNOWN"
