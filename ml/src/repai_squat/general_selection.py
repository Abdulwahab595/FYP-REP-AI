"""Domain-aware screening layered on the frozen v5 geometry and fitting arithmetic."""
from collections import defaultdict

from .general import margin_state
from .general_training import candidates, evaluate_candidate


def domain_metrics(rows,scores):
    if len(rows)!=len(scores):raise ValueError('Aligned predictions required')
    grouped=defaultdict(list)
    for row,score in zip(rows,scores):grouped[(row['domain'],row['target'])].append((row,margin_state(float(score))))
    reports=[]
    for (domain,target),items in sorted(grouped.items()):
        assessed=[(row,state) for row,state in items if state!='UNKNOWN']
        correct=sum((state=='SHALLOW')==bool(target) for row,state in assessed)
        reports.append({'domain':domain,'target':target,'examples':len(items),'assessed':len(assessed),
            'unknown':len(items)-len(assessed),'coverage':len(assessed)/len(items),
            'assessed_correct':correct,'assessed_incorrect':len(assessed)-correct,
            'assessed_accuracy':correct/len(assessed) if assessed else None})
    return reports


def domain_passes(reports,cfg):
    gate=cfg['domain_screen']
    return bool(reports) and all(r['coverage']>=gate['minimum_assessment_coverage'] and
        r['assessed_accuracy'] is not None and r['assessed_accuracy']>=gate['minimum_assessed_accuracy'] for r in reports)


def select(rows,cfg):
    compared=[]
    for candidate in candidates(cfg):
        result=evaluate_candidate(rows,candidate,cfg)
        if result['valid']:
            result['domain_metrics']=domain_metrics(rows,result['scores'])
            result['aggregate_passed']=result['passed']
            result['passed']=result['passed'] and domain_passes(result['domain_metrics'],cfg)
        compared.append(result)
    valid=[r for r in compared if r['valid']]
    if not valid:raise ValueError('No evaluable source-disjoint candidate')
    def order(r):
        m=r['metrics'];c=r['candidate']
        return (-int(r['passed']),-m['raw_macro_f1'],m['normal_false_corrections'],-m['coverage'],len(c['features']),c['C'])
    return sorted(valid,key=order)[0],compared
