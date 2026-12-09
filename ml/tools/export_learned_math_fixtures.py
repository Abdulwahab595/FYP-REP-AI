"""Freeze Python reference features/scores for Kotlin; does not train any model."""
from pathlib import Path
import sys
import numpy as np
from diagnose_phone_transfer import read, sha, case_input

ML=Path(__file__).resolve().parents[1]; PROJECT=ML.parent
sys.path.insert(0,str(ML/'src'))
from repai_curl.issue_features import summary_feature
from repai_curl.dataset import write_json


def main():
    report_path=ML/'data/development/issue-feature-probe-v1/report.json'
    report=read(report_path)
    prior=read(ML/'data/development/single-arm-probe-v1/report.json')
    protected={**report['protected_input_hashes'],str(report_path):sha(report_path)}
    for head in report['heads']:protected[head['artifact']]=head['artifact_sha256']
    assert all(sha(Path(p))==digest for p,digest in protected.items())
    with np.load(ML/'data/prepared/v1/sequences.npz',allow_pickle=False) as n:
        X=n['X'];keys=n['rep_key'].tolist()
    models={h['issue']:read(Path(h['artifact'])) for h in report['heads']}
    cases=[]
    def add(name,issue,values):
        feature=summary_feature(values,issue);m=models[issue]
        logit=None if feature is None else (feature-m['mean'])/m['scale']*m['coefficient']+m['intercept']
        cases.append({'name':name,'issue':issue,'values':values.astype(float).tolist(),
                      'expected_feature':feature,'expected_logit':logit,
                      'expected_positive':None if logit is None else bool(logit>0)})
    for i,key in enumerate(keys):
        for issue,columns in [('incomplete_extension',[0,1]),('upper_arm_movement',[2,3])]:
            for side,column in zip(('saved_left','saved_right'),columns):
                add(f'legacy/{key}/{side}',issue,X[i,:,column])
    for case in prior['variants'][0]['development_cases']:
        _,sequences,rows,_=case_input(case)
        for a,row in zip(sequences,rows):
            for issue,column in [('incomplete_extension',0),('upper_arm_movement',1)]:
                add(f"development/{case['name']}/{row['cycle_id']}",issue,a[:,column])
    assert len(cases)==2062
    assert all(sha(Path(p))==digest for p,digest in protected.items())
    target=PROJECT/'android/app/src/test/resources/curl_learned_math_parity.json'
    fixture={'schema':'curl-learned-math-parity-v1','models':models,'cases':cases,
             'source_report_sha256':sha(report_path),'exporter_sha256':sha(Path(__file__)),
             'scope':'Already preprocessed sequences only; not capture, preprocessing, quality, runtime or form-accuracy validation.'}
    write_json(target,fixture)
    print(f'{len(cases)} Python reference cases exported: {target}')


if __name__=='__main__':main()
