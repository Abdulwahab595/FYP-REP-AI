"""Package exactly the frozen experimental parameters; no training or promotion."""
from pathlib import Path
import sys
from diagnose_phone_transfer import read,sha
ML=Path(__file__).resolve().parents[1]; PROJECT=ML.parent
sys.path.insert(0,str(ML/'src'))
from repai_curl.dataset import write_json


def main():
    report_path=ML/'data/development/issue-feature-probe-v1/report.json';report=read(report_path)
    models={}
    for h in report['heads']:
        path=Path(h['artifact']);assert sha(path)==h['artifact_sha256']
        models[h['issue']]=read(path)
        assert models[h['issue']]['deployable'] is False
    bundle={'schema':'curl-issue-model-bundle-v1','id':'iteration2-issue-models-v1',
        'mode':'experimental_logging_only','training_unique_reps':400,'training_unique_sessions':50,
        'training_source_fingerprint':report['source_fingerprint'],'config_sha256':report['config_sha256'],
        'source_report_sha256':sha(report_path),
        'artifact_sha256':{h['issue']:h['artifact_sha256'] for h in report['heads']},'models':models}
    target=PROJECT/'android/app/src/main/assets/curl_issue_models_v1.json'
    write_json(target,bundle)
    # Unit-test resources use exact asset bytes, verified again from the APK.
    fixture=PROJECT/'android/app/src/test/resources/curl_issue_models_v1.json';fixture.write_bytes(target.read_bytes())
    print(f'Bundle SHA256: {sha(target)}')


if __name__=='__main__':main()
