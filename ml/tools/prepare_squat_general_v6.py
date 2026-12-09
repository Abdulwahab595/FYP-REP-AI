"""Promote explored pilot clips into a NEW development version; reserve new phone data."""
import hashlib
import json
from pathlib import Path
import sys

ML=Path(__file__).resolve().parents[1]
PROJECT=ML.parent
ROOT=PROJECT.parents[1]
sys.path.insert(0,str(ML/'src'))
from repai_squat.general import bottom_features

def read(path):return json.loads(Path(path).read_text(encoding='utf-8-sig'))
def digest(path):return hashlib.sha256(Path(path).read_bytes()).hexdigest()
def write(path,value):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(value,indent=2,allow_nan=False)+'\n',encoding='utf-8')

def main():
    previous=read(ML/'data/squat/general-v5/development.json')
    seal=read(ML/'models/squat_general/v5/selection-seal.json')
    assert all(digest(ROOT/path)==sha for path,sha in seal['input_fingerprints'].items())
    assert read(ROOT/'work/rep-ai/squat-general-v5/deployment-audit.json')['domain_coverage_passed'] is False
    cfg=read(ML/'config/squat_general_v6.json')
    assert cfg['quality']==read(ML/'config/squat_general_v5.json')['quality']
    rows=previous['rows'][:];sources=previous['sources'][:];exclusions=previous['exclusions'][:]
    batch=ROOT/'work/rep-ai/squat-intake-2026-12-09'
    roles=read(batch/'participant-split.json')['records']
    for rec in roles:
        if rec['participant']!='B':continue
        assert rec['split']=='reserved_validation'
        rid=rec['id'];path=batch/'poses'/f'{rid}.json';pose=read(path)
        signal=read(batch/'signals'/f'{rid}.json');cycles=read(batch/'cycles'/f'{rid}.json')
        assert pose['source_sha256']==rec['source_sha256']==signal['source_sha256']
        sources.append({'id':rid,'source_sha256':rec['source_sha256'],'domain':'new_B','participant':'batch_B',
            'role':'development','previous_role':'explored_geometric_pilot_validation','pose_source':str(path),'pose_sha256':digest(path)})
        events=[e for e in cycles['events'] if e['status']=='COMPLETED']
        assert len(events)==rec['expected_physical_reps']==8
        for number,event in enumerate(events,1):
            feature=bottom_features(pose['frames'],event,signal['selected_leg'],cfg['quality'])
            key=f'{rid}__cycle{number}'
            if not feature['eligible']:
                exclusions.append({'key':key,'reason':feature['reasons']});continue
            rows.append({'key':key,'recording_id':rid,'source_sha256':rec['source_sha256'],'domain':'new_B',
                'participant':'batch_B','target':rec['intended_label'],'role':'development','side':signal['selected_leg'],
                'event':event,'features':feature['features'],'bottom_times_ms':feature['bottom_times_ms'],
                'label_basis':'Owner paired intent and previous actual-frame review for the absolute-depth target; promoted to development only for v6'})
    assert len({row['key'] for row in rows})==len(rows)==92
    assert len({s['source_sha256'] for s in sources})==len(sources)==17
    result={'schema':'squat-general-development-v6','rows':rows,'sources':sources,'exclusions':exclusions,
        'protected_original_artifacts':previous['protected_original_artifacts'],
        'v5_development_sha256':digest(ML/'data/squat/general-v5/development.json'),
        'config_sha256':digest(ML/'config/squat_general_v6.json'),
        'plan_sha256':digest(ROOT/'work/rep-ai/squat-general-v6/EXPERIMENT_PLAN.json'),
        'role_change':cfg['role_change'],'independent_phone_input':'Pending; never used for fitting or selection'}
    destination=ML/'data/squat/general-v6/development.json'
    if destination.exists():assert read(destination)==result,'Inputs changed; create a new experiment'
    else:write(destination,result)
    receipt={'examples':len(rows),'recordings':len(sources),'normal':sum(r['target']==0 for r in rows),
        'shallow':sum(r['target']==1 for r in rows),'promoted_prior_B_examples':16,'all_four_clips_are_development':True,
        'phone_challenge_pending':True,'prior_artifacts_unchanged':True,'development_sha256':digest(destination)}
    write(ML/'data/squat/general-v6/preparation-receipt.json',receipt)
    print(json.dumps(receipt,indent=2))

if __name__=='__main__':main()
