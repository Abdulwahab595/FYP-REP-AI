from repai_squat.general_training import metrics, passes
from repai_squat.general_selection import domain_metrics, domain_passes

CFG={'development_screen':{'minimum_macro_f1':.9,'maximum_normal_false_correction_fraction':.1,
    'minimum_assessment_coverage_per_class':.75,'minimum_assessed_accuracy':.9},
    'domain_screen':{'minimum_assessment_coverage':.75,'minimum_assessed_accuracy':.9}}

def test_aggregate_success_cannot_hide_missed_moderate_shallow_domain():
    # The failure found in the v5 audit: numerous easy extremes conceal failure
    # on the domain that motivated the no-reference coach.
    rows=[{'domain':'established','target':0,'source_sha256':'normal'} for _ in range(20)]+[
        {'domain':'extreme_shallow','target':1,'source_sha256':'extreme'} for _ in range(50)]+[
        {'domain':'moderate_shallow','target':1,'source_sha256':'moderate'} for _ in range(8)]
    scores=[.05]*20+[.99]*50+[.05,.05,.5,.5,.5,.5,.99,.99]
    assert passes(metrics(rows,scores),CFG)
    groups=domain_metrics(rows,scores)
    assert not domain_passes(groups,CFG)
    moderate=next(r for r in groups if r['domain']=='moderate_shallow')
    assert moderate['coverage']==.5
    assert moderate['assessed_incorrect']==2

def test_each_domain_needs_coverage_and_correct_assessments_separately():
    rows=[{'domain':'normal','target':0} for _ in range(4)]+[{'domain':'shallow','target':1} for _ in range(4)]
    assert domain_passes(domain_metrics(rows,[.1,.1,.1,.5,.9,.9,.9,.5]),CFG)
    assert not domain_passes(domain_metrics(rows,[.1,.1,.1,.5,.9,.9,.1,.5]),CFG)
    assert not domain_passes(domain_metrics(rows,[.1,.1,.5,.5,.9,.9,.9,.5]),CFG)
