"""Prepare a new target-aligned experiment; all earlier squat artifacts stay unchanged."""
from collections import Counter
import hashlib
import json
from pathlib import Path
import re
import sys

ML=Path(__file__).resolve().parents[1]
PROJECT=ML.parent
ROOT=PROJECT.parents[1]
sys.path.insert(0,str(ML/'src'))
from repai_squat.general import bottom_features

OUT=ML/'data/squat/general-v5'
WORK=ROOT/'work/rep-ai/squat-general-v5'
OLD=ML/'data/squat/v1'
BATCH=ROOT/'work/rep-ai/squat-intake-2026-12-09'

def read(path):return json.loads(Path(path).read_text(encoding='utf-8-sig'))
def digest(path):return hashlib.sha256(Path(path).read_bytes()).hexdigest()
def write(path,value):
    path.parent.mkdir(parents=True,exist_ok=True)
    path.write_text(json.dumps(value,indent=2,allow_nan=False)+'\n',encoding='utf-8')

def phone_frames(record):
    return [{'time_ms':f['timestamp_ms'],'width':f['geometry']['processed_width'],
        'height':f['geometry']['processed_height'],
        'landmarks':[[p[k] for k in ('index','x','y','z','visibility','presence')] for p in f['landmarks']]}
        for f in record['frames']]

def main():
    cfg=read(ML/'config/squat_general_v5.json')
    review=read(WORK/'label-review.json')
    assert review['model_fitted_before_this_review'] is False
    frozen=read(OLD/'model/frozen-model.json')
    audit=read(OLD/'features_development.json')
    keys=set(frozen['fitting_rep_keys'])
    normal=set(review['original_normal_keep_keys'])
    rows=[];exclusions=[];sources={};cache={}
    def add(key,rid,sha,domain,participant,target,frames,event,side,pose_path,label_basis,role='development'):
        result=bottom_features(frames,event,side,cfg['quality'])
        if not result['eligible']:
            exclusions.append({'key':key,'reason':result['reasons']});return
        sources[rid]={'id':rid,'source_sha256':sha,'domain':domain,'participant':participant,
            'role':role,'pose_source':str(pose_path),'pose_sha256':digest(pose_path)}
        rows.append({'key':key,'recording_id':rid,'source_sha256':sha,'domain':domain,
            'participant':participant,'target':target,'role':role,'side':side,'event':event,
            'features':result['features'],'bottom_times_ms':result['bottom_times_ms'],'label_basis':label_basis})
    seen=set()
    for r in audit['reps']:
        if r['rep_key'] not in keys:continue
        assert r['split']=='train' and r['eligible']
        seen.add(r['rep_key'])
        if r['target']==0 and r['rep_key'] not in normal:
            exclusions.append({'key':r['rep_key'],'reason':['original_intended_normal_depth_or_view_ambiguous_for_new_target']});continue
        rid=r['recording_id'];path=OLD/'poses'/f'{rid}.json'
        if rid not in cache:cache[rid]=read(path)
        assert cache[rid]['source_sha256']==r['source_sha256']
        add(r['rep_key'],rid,r['source_sha256'],'original_trainer','trainer_01',r['target'],cache[rid]['frames'],
            r['window'],r['selected_leg'],path,'Original intent plus v5 conservative visual target-alignment review')
    assert seen==keys and normal<=keys
    historical=read(ML/'data/squat/general-v3-candidate/fitting-examples.json')['rows']
    historical=[r for r in historical if r['domain']=='phone_development']
    assert len(historical)==9
    phone_path=ROOT/'work/rep-ai/squat-v18/latest-phone-audit/squat_right_1796724174695_d26f76bc-9c4f-48a7-8ef3-fd826dd0e8cf.json'
    phone=read(phone_path);frames=phone_frames(phone)
    for r in historical:
        kind,number=re.search(r'__(setup|working)(\d+)$',r['key']).groups()
        candidates=phone['reference_attempts'] if kind=='setup' else phone['reps']
        rep=next(rep for rep in candidates if rep['number']==int(number))
        event={**rep['motion'],'bottom_ms':rep['motion']['flexion_peak_ms']}
        assert digest(phone_path)==r['source_sha256']
        add(r['key'],phone['session_id'],r['source_sha256'],'historical_phone','historical_phone_identity_unlinked',
            r['target'],frames,event,phone['side'],phone_path,r['label_provenance'])
    roles=read(BATCH/'participant-split.json')['records']
    for record in roles:
        if record['participant']!='A':continue
        assert record['split']=='development'
        rid=record['id'];path=BATCH/'poses'/f'{rid}.json'
        pose=read(path);cycles=read(BATCH/'cycles'/f'{rid}.json');signal=read(BATCH/'signals'/f'{rid}.json')
        assert pose['source_sha256']==record['source_sha256']==signal['source_sha256']
        events=[e for e in cycles['events'] if e['status']=='COMPLETED']
        assert len(events)==record['expected_physical_reps']==8
        for number,event in enumerate(events,1):
            add(f'{rid}__cycle{number}',rid,record['source_sha256'],'new_A','batch_A',record['intended_label'],
                pose['frames'],event,signal['selected_leg'],path,'Owner paired intent plus reviewed actual bottom frames')
    assert len({r['key'] for r in rows})==len(rows)
    reserved={r['source_sha256'] for r in roles if r['participant']=='B'}
    assert not reserved & {r['source_sha256'] for r in rows}
    protected={str(p.relative_to(ROOT)):digest(p) for p in [OLD/'model/frozen-model.json',
        OLD/'features_development.json',BATCH/'participant-split.json',ML/'data/squat/general-v3-candidate/candidate-model.json']}
    result={'schema':'squat-general-development-v5','rows':rows,'sources':list(sources.values()),
        'exclusions':exclusions,'reserved_source_hashes':sorted(reserved),
        'protected_original_artifacts':protected,'label_review_sha256':digest(WORK/'label-review.json'),
        'experiment_plan_sha256':digest(WORK/'EXPERIMENT_PLAN.json'),'config_sha256':digest(ML/'config/squat_general_v5.json'),
        'annotation_scope':'Intent and assisted visual consistency, not clinical or independent labels; uncertain source alignment excluded'}
    destination=OUT/'development.json'
    if destination.exists():assert read(destination)==result,'Prepared inputs changed; use a new version'
    else:write(destination,result)
    receipt={'rows':len(rows),'class_counts':dict(Counter(r['target'] for r in rows)),
        'domain_counts':dict(Counter(r['domain'] for r in rows)),
        'recordings':len(sources),'normal_recordings':len({r['recording_id'] for r in rows if r['target']==0}),
        'excluded_original_target_ambiguities':sum('original_intended_normal_depth_or_view_ambiguous_for_new_target' in r['reason'] for r in exclusions),
        'quality_exclusions':[r for r in exclusions if 'original_intended_normal_depth_or_view_ambiguous_for_new_target' not in r['reason']],
        'reserved_scored':False,'source_data_unchanged':True,'development_sha256':digest(destination)}
    write(OUT/'preparation-receipt.json',receipt)
    print(json.dumps(receipt,indent=2))

if __name__=='__main__':main()
