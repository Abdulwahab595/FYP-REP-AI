"""Existing raw-observation cases and Python expected per-issue preprocessing."""
from pathlib import Path
import sys
from diagnose_phone_transfer import case_input, read, sha

ML=Path(__file__).resolve().parents[1]; PROJECT=ML.parent
sys.path.insert(0,str(ML/'src'))
from repai_curl.issue_features import observed_issue_feature
from repai_curl.dataset import write_json


def main():
    report_path=ML/'data/development/issue-feature-probe-v1/report.json'; report=read(report_path)
    prior=read(ML/'data/development/single-arm-probe-v1/report.json')
    assert all(sha(Path(p))==digest for p,digest in report['protected_input_hashes'].items())
    clips=[]
    for case in prior['variants'][0]['development_cases']:
        obs,_,rows,side=case_input(case)
        windows=[{'cycle_id':r['cycle_id'],'status':'RESOLVED','start_ms':r['start_ms'],
                  'end_ms':r['end_ms'],'view_caution':r['recorded_view_caution']} for r in rows]
        if case['excluded']:
            saved=read(ML/'data/development/single-arm-probe-v1/video-windows'/f"{Path(case['name']).stem}.windows.json")
            windows.extend(w for w in saved['windows'] if w['status']!='RESOLVED')
        for w in windows:
            w['expected']={issue:observed_issue_feature(obs,w,side,issue) for issue in report['config']['heads']}
        observations=[{'timestamp_ms':o['timestamp_ms'],'source_image_timestamp_ns':o.get('source_image_timestamp_ns',o['timestamp_ms']*1000000),
            'received_elapsed_realtime_ms':o.get('received_elapsed_realtime_ms',o['timestamp_ms']),
            'geometry':o.get('geometry',{'source_width':360,'source_height':640,'source_rotation_degrees':0,'processed_width':360,'processed_height':640}),
            'normalized_angles':o['normalized_angles'],'pixel_scaled_angles':o['pixel_scaled_angles'],
            'landmarks':[{**j,'z':j.get('z')} for j in o['landmarks'] if j['index'] in [11,12,13,14,15,16,23,24]]} for o in obs]
        last=observations[-1]
        if case['source_type']=='phone':
            saved=read(ML/'data/development/phone-coach'/case['name'])
            finish_elapsed=last['received_elapsed_realtime_ms']+saved['finished_at_model_timestamp_ms']-last['timestamp_ms']
        else:finish_elapsed=last['received_elapsed_realtime_ms']
        clips.append({'name':case['name'],'side':side,'observations':observations,'windows':windows,
                      'finish_elapsed_realtime_ms':finish_elapsed})
    assert sum(len(c['windows'])*2 for c in clips)==80
    target=PROJECT/'android/app/src/test/resources/curl_learned_observation_parity.json'
    write_json(target,{'schema':'curl-learned-observation-parity-v1','source_report_sha256':sha(report_path),
        'exporter_sha256':sha(Path(__file__)),'clips':clips,'scope':'Offline existing-development-input parity, not fresh accuracy or device timing.'})
    print(f'80 per-issue comparisons, six recordings: {target}')


if __name__=='__main__':main()
