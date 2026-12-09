import pytest

from repai_press.uneven_scoring import margin_state


@pytest.mark.parametrize("score,expected",[(0.,"NO_UNEVEN_PRESS"),(.2,"NO_UNEVEN_PRESS"),
    (.20001,"UNKNOWN"),(.5,"UNKNOWN"),(.79999,"UNKNOWN"),(.8,"UNEVEN_PRESS"),(1.,"UNEVEN_PRESS")])
def test_uncertainty_is_not_counted_as_a_clear_or_positive_uneven_assessment(score,expected):
    assert margin_state(score)==expected


@pytest.mark.parametrize("score",[-.01,1.01,float("nan"),float("inf")])
def test_invalid_scores_cannot_enter_an_assessed_confusion_matrix(score):
    with pytest.raises(ValueError):margin_state(score)
