"""Compare on train/validation, seal a model, then evaluate test in a separate stage."""
from __future__ import annotations

import os
for name in ('OMP_NUM_THREADS','OPENBLAS_NUM_THREADS','MKL_NUM_THREADS'):
    os.environ[name]='1'
import argparse
from collections import Counter
import csv
import hashlib
import json
from pathlib import Path
import sys

import numpy as np
import sklearn

ML=Path(__file__).resolve().parents[1]
PROJECT=ML.parent
ROOT=PROJECT.parents[1]
sys.path.insert(0,str(ML/'src'))
from repai_press.training import (check_rows,export_logistic,exported_logit,exported_score,
    fit,grouped_cross_validation,margin_state,matrix,metrics,predict,select_candidate)

DATA=ML/'data/shoulder_press/v1'
OUT=ML/'models/shoulder_extension/v1'
CONFIG=ML/'config/shoulder_training_v1.json'


def digest(path):
    return hashlib.sha256(Path(path).read_bytes()).hexdigest()


def write(path,value):
    path.parent.mkdir(parents=True,exist_ok=True)
    pending=path.with_suffix(path.suffix+'.pending')
    pending.write_text(json.dumps(value,indent=2,allow_nan=False)+'\n',encoding='utf8')
    pending.replace(path)


def fingerprints():
    return {str(p.relative_to(ML)):digest(p) for p in (
        CONFIG,DATA/'manifest.json',DATA/'features.json',DATA/'preparation-receipt.json',
        ML/'src/repai_press/preparation.py',ML/'src/repai_press/training.py',Path(__file__))}


def inputs():
    config=json.loads(CONFIG.read_text())
    prepared=json.loads((DATA/'preparation-receipt.json').read_text())
    assert prepared['status']=='prepared_verified_and_reviewed_ready_for_model_comparison'
    assert prepared['features_sha256']==digest(DATA/'features.json')
    assert prepared['manifest_sha256']==digest(DATA/'manifest.json')
    rows=json.loads((DATA/'features.json').read_text())['rows']
    check_rows(rows)
    assert len(rows)==226
    return config,rows


def compare():
    seal_path=OUT/'selection-seal.json'
    if seal_path.exists():
        seal=json.loads(seal_path.read_text())
        assert seal['input_fingerprints']==fingerprints(),'Inputs changed after model selection; use a new experiment version.'
        assert seal['model_sha256']==digest(OUT/'shoulder_extension_model_v1.json')
        print(json.dumps({'status':'existing_sealed_model_preserved','selected':seal['selected_candidate']}))
        return
    if (OUT/'test-evaluation.json').exists():
        raise ValueError('Do not refit after test evaluation in the same experiment version.')
    config,rows=inputs()
    training=[r for r in rows if r['split']=='train']
    validation=[r for r in rows if r['split']=='validation']
    assert len(training)==129 and len(validation)==49
    comparisons=[]
    for preference,candidate in enumerate(config['candidates']):
        fitted=fit(training,candidate,config['seed'])
        validation_predictions=predict(fitted,validation)
        cross_validation=grouped_cross_validation(training,candidate,config['seed'],config['cross_validation_folds'])
        item={'candidate':candidate,'preference_index':preference,
              'fit_recordings':fitted['fit_records'],'fit_examples':len(training),
              'validation_metrics':metrics(validation,validation_predictions),
              'grouped_cv':cross_validation}
        comparisons.append(item)
        print(json.dumps({'candidate':candidate['id'],
            'validation_macro_f1':item['validation_metrics']['macro_f1'],
            'validation_false_corrections':item['validation_metrics']['false_corrections'],
            'training_grouped_cv_macro_f1':cross_validation['pooled_oof_metrics']['macro_f1']}),flush=True)
    selected=select_candidate(comparisons)
    fitting=training+validation
    final=fit(fitting,selected['candidate'],config['seed'],allowed_splits=('train','validation'))
    artifact=export_logistic(final)
    # Estimator-versus-export arithmetic uses only fitting rows and independent
    # domain probes here. Reserved test examples are not scored in this stage.
    grid=np.linspace(0.,180.,1801)
    probe=np.column_stack([grid for _ in artifact['feature_names']])
    expected_logits=final['estimator'].decision_function(final['scaler'].transform(probe))
    actual_logits=np.array([exported_logit(artifact,x.tolist()) for x in probe])
    expected_scores=final['estimator'].predict_proba(final['scaler'].transform(probe))[:,1]
    actual_scores=np.array([exported_score(artifact,x.tolist()) for x in probe])
    max_logit_delta=float(np.max(np.abs(actual_logits-expected_logits)))
    max_score_delta=float(np.max(np.abs(actual_scores-expected_scores)))
    assert max_logit_delta<1e-10 and max_score_delta<1e-12
    real_X=matrix(fitting,artifact['feature_names'])
    fitted_predictions=predict(final,fitting)
    assert fitted_predictions==[int(exported_score(artifact,x.tolist())>=.5) for x in real_X]
    artifact.update(
        schema_version='repai-shoulder-extension-model-v1',model_id='shoulder-incomplete-extension-v1',
        selected_candidate=selected['candidate'],positive_label_id=1,
        binary_score_threshold=config['binary_score_threshold'],
        uncertainty_band={'lower':config['uncertainty_score_lower'],'upper':config['uncertainty_score_upper'],
                          'interpretation':'fixed development policy; not calibrated probabilities'},
        fit_recordings=final['fit_records'],fit_examples=len(fitting),
        fit_class_support=dict(Counter('correct_extension' if r['label_id']==0 else 'incomplete_overhead_extension' for r in fitting)),
        weighting=config['weighting'],scaling=config['scaling'],
        feature_definition={'source':'complete observed press cycle','geometry':'pixel-aspect-correct image-plane joint angles',
                            'percentile_method':'linear','frame_quality_minimum_confidence':.6,
                            'angle_unit':'degrees','sample_clock':'original video timestamps',
                            'rep_count_does_not_require_full_extension':True},
        evaluation_scope=config['evaluation_scope'],independent_live_phone_evaluation_pending=True,
        on_device_integration_completed=False,uneven_press_validated=False,
        sklearn_version=sklearn.__version__,numpy_version=np.__version__,
        estimator_iterations=final['estimator'].n_iter_.tolist(),
        export_verification={'domain_probe_rows':len(probe),'max_logit_delta':max_logit_delta,
                             'max_uncalibrated_score_delta':max_score_delta,
                             'fitting_predictions_identical':True},
        provenance={'dataset_manifest_sha256':digest(DATA/'manifest.json'),
                    'feature_table_sha256':digest(DATA/'features.json'),
                    'experiment_config_sha256':digest(CONFIG)})
    if len(artifact['feature_names'])==1:
        artifact['diagnostic_zero_logit_feature']=float(artifact['means'][0]-artifact['scales'][0]*artifact['intercept']/artifact['coefficients'][0])
        artifact['diagnostic_boundary_is_universal_anatomical_threshold']=False
    comparison={'schema_version':'shoulder-model-comparison-v1','selection_policy':config['selection_order'],
                'validation_examples':len(validation),'test_used_for_selection':False,
                'selected_candidate':selected['candidate']['id'],'candidates':comparisons,
                'scope':config['evaluation_scope']}
    write(OUT/'comparison.json',comparison)
    write(OUT/'shoulder_extension_model_v1.json',artifact)
    with (OUT/'comparison.csv').open('w',newline='',encoding='utf8') as stream:
        writer=csv.DictWriter(stream,fieldnames=['candidate','features','validation_accuracy','validation_macro_f1',
            'validation_false_corrections','training_grouped_cv_macro_f1','selected'])
        writer.writeheader()
        for row in comparisons:
            writer.writerow({'candidate':row['candidate']['id'],'features':'; '.join(row['candidate']['features']),
                'validation_accuracy':row['validation_metrics']['accuracy'],
                'validation_macro_f1':row['validation_metrics']['macro_f1'],
                'validation_false_corrections':row['validation_metrics']['false_corrections'],
                'training_grouped_cv_macro_f1':row['grouped_cv']['pooled_oof_metrics']['macro_f1'],
                'selected':row['candidate']['id']==selected['candidate']['id']})
    seal={'schema_version':'shoulder-selection-seal-v1','selected_candidate':selected['candidate']['id'],
          'input_fingerprints':fingerprints(),'model_sha256':digest(OUT/'shoulder_extension_model_v1.json'),
          'comparison_sha256':digest(OUT/'comparison.json'),'test_scored_before_selection':False,
          'test_selection_tuning_prohibited':True}
    write(seal_path,seal)
    print(json.dumps({'status':'model_selected_refitted_exported_and_sealed','selected':seal['selected_candidate'],
                      'fit_examples':len(fitting),'export_verification':artifact['export_verification']},indent=2))


def evaluate():
    seal=json.loads((OUT/'selection-seal.json').read_text())
    assert seal['input_fingerprints']==fingerprints()
    assert seal['model_sha256']==digest(OUT/'shoulder_extension_model_v1.json')
    assert seal['comparison_sha256']==digest(OUT/'comparison.json')
    destination=OUT/'test-evaluation.json'
    if destination.exists():
        previous=json.loads(destination.read_text())
        assert previous['model_sha256']==seal['model_sha256']
        print(json.dumps({'status':'existing_test_evaluation_preserved','raw_metrics':previous['raw_metrics']}))
        return
    config,rows=inputs()
    test=[r for r in rows if r['split']=='test']
    assert len(test)==48
    artifact=json.loads((OUT/'shoulder_extension_model_v1.json').read_text())
    names=artifact['feature_names'];predictions=[]
    for row in test:
        values=[row[n] for n in names]
        score=exported_score(artifact,values)
        state=margin_state(score,config['uncertainty_score_lower'],config['uncertainty_score_upper'])
        predictions.append({'recording_id':row['recording_id'],'source_sha256':row['source_sha256'],
            'rep_index':row['rep_index'],'intended_label_id':row['label_id'],'feature_values':values,
            'uncalibrated_error_score':score,'raw_prediction':int(score>=config['binary_score_threshold']),
            'margin_state':state,'eligible':True})
    selected=[(r,p) for r,p in zip(test,predictions) if p['margin_state']!='UNKNOWN']
    eligible_metrics=metrics(test,[p['raw_prediction'] for p in predictions])
    selective_metrics=metrics([r for r,p in selected],[p['raw_prediction'] for r,p in selected]) if selected else None
    manifest=json.loads((DATA/'manifest.json').read_text())
    observed=sum(len(json.loads((DATA/'recordings'/(r['id']+'.json')).read_text())['reps'])
                 for r in manifest['recordings'] if r['split']=='test')
    excluded=[]
    for r in manifest['recordings']:
        if r['split']!='test':continue
        recording=json.loads((DATA/'recordings'/(r['id']+'.json')).read_text())
        for rep in recording['reps']:
            if not rep['features']['eligible']:
                excluded.append({'recording_id':r['id'],'rep_index':rep['rep_index'],
                    'intended_label_id':r['label_id'],'eligible':False,'raw_prediction':None,
                    'margin_state':'UNKNOWN','reasons':rep['features']['reasons']})
    assert len(predictions)+len(excluded)==observed
    result={'schema_version':'shoulder-held-recording-evaluation-v1','model_sha256':seal['model_sha256'],
        'selected_candidate':seal['selected_candidate'],'selection_seal_sha256':digest(OUT/'selection-seal.json'),
        'scope':config['evaluation_scope'],'independent_live_phone_evaluation_pending':True,
        'test_recordings':sorted({r['recording_id'] for r in test}),'observed_candidate_repetitions':observed,
        'quality_eligible_repetitions':len(test),'quality_excluded_repetitions':len(excluded),
        'quality_eligibility_fraction':len(test)/observed,'raw_metrics':eligible_metrics,
        'fixed_margin_policy':{'lower':config['uncertainty_score_lower'],'upper':config['uncertainty_score_upper'],
            'assessed_repetitions':len(selected),'unassessed_repetitions':observed-len(selected),
            'assessment_fraction_of_observed_candidates':len(selected)/observed,
            'metrics_on_assessed_repetitions':selective_metrics,
            'scope':'classifier margin and prepared-data quality only; not end-to-end mobile coaching'},
        'predictions':predictions,'quality_exclusions':excluded}
    write(destination,result)
    with (OUT/'test-predictions.csv').open('w',newline='',encoding='utf8') as stream:
        writer=csv.DictWriter(stream,fieldnames=['recording_id','rep_index','intended_label_id','eligible',
            'uncalibrated_error_score','raw_prediction','margin_state'])
        writer.writeheader()
        for row in predictions+excluded:
            writer.writerow({key:row.get(key) for key in writer.fieldnames})
    print(json.dumps({'status':'reserved_recordings_evaluated','raw_metrics':eligible_metrics,
                       'quality_eligible':len(test),'observed_candidates':observed,
                       'margin_assessed':len(selected),'independent_phone_test_pending':True},indent=2))


if __name__=='__main__':
    parser=argparse.ArgumentParser()
    parser.add_argument('stage',choices=('compare','evaluate'))
    args=parser.parse_args()
    if args.stage=='compare':compare()
    else:evaluate()
