"""Make upright sampled-frame review sheets from saved cycle timestamps.

No pose inference or video edits. Contact sheets are review aids, not labels.
Original videos are read only. Times and crop are retained in a sidecar index.
"""
from pathlib import Path
import argparse
import json
import cv2
from PIL import Image, ImageDraw, ImageFont


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--replays', type=Path, required=True)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    args.output.mkdir(parents=True, exist_ok=True)
    try:
        font = ImageFont.truetype('C:/Windows/Fonts/arial.ttf', 16)
    except OSError:
        font = ImageFont.load_default()
    review = []
    for replay_file in sorted(args.replays.glob('*.replay.json')):
        record = json.loads(replay_file.read_text())
        source = Path(record['source_metadata']['source_file'])
        cap = cv2.VideoCapture(str(source))
        assert cap.isOpened(), source
        cap.set(cv2.CAP_PROP_ORIENTATION_AUTO, 0)
        rotation = int(cap.get(cv2.CAP_PROP_ORIENTATION_META)) % 360
        cycles = [x for x in record['sides']['right']['cycles'] if x['cycle_observation']['status']=='COMPLETED']
        for offset in range(0, len(cycles), 4):
            sheet = Image.new('RGB', (1080, 4*412+40), '#eeeeee')
            draw = ImageDraw.Draw(sheet)
            draw.text((8, 8), f'{source.name} | sampled frames, cycles {offset+1}-{min(offset+4,len(cycles))}', font=font, fill='black')
            for row, cycle in enumerate(cycles[offset:offset+4]):
                event = cycle['cycle_observation']
                within = [x for x in record['frames'] if event['start_ms'] <= x['timestamp_ms'] <= event['end_ms']]
                peak_shoulder = max(within, key=lambda x: x['pixel_scaled_angles']['right_shoulder'])['timestamp_ms']
                picks = [('Start',event['start_ms']),('Flexion',event['flexion_peak_ms']),('Upper arm',peak_shoulder),('Return',event['end_ms'])]
                entry = dict(file=source.name, cycle=offset+row+1, frames=[])
                for col,(label,time) in enumerate(picks):
                    cap.set(cv2.CAP_PROP_POS_MSEC,time)
                    ok,bgr=cap.read()
                    assert ok, (source,time)
                    decoded_time = cap.get(cv2.CAP_PROP_POS_MSEC)
                    if rotation==90: bgr=cv2.rotate(bgr,cv2.ROTATE_90_CLOCKWISE)
                    elif rotation==270:bgr=cv2.rotate(bgr,cv2.ROTATE_90_COUNTERCLOCKWISE)
                    elif rotation==180:bgr=cv2.rotate(bgr,cv2.ROTATE_180)
                    height,width=bgr.shape[:2]
                    # Fixed upper-body crop for these portrait review sheets; no stretching.
                    bounds=(round(width*.18),round(height*.10),round(width*.95),round(height*.72))
                    x0,y0,x1,y1=bounds
                    crop=Image.fromarray(cv2.cvtColor(bgr[y0:y1,x0:x1],cv2.COLOR_BGR2RGB))
                    crop.thumbnail((266,374))
                    x=col*270;y=40+row*412
                    draw.text((x+4,y),f'#{offset+row+1} {label} {time/1000:.2f}s',font=font,fill='black')
                    sheet.paste(crop,(x+(270-crop.width)//2,y+27))
                    entry['frames'].append(dict(role=label, requested_ms=time, decoded_ms=decoded_time, crop_upright_pixels=bounds))
                review.append(entry)
            out=args.output/f'{source.stem}-cycles-{offset+1}-{min(offset+4,len(cycles))}.jpg'
            sheet.save(out,quality=92)
            print(out)
        cap.release()
    (args.output/'review-frame-index.json').write_text(json.dumps(review,indent=2)+'\n')


if __name__=='__main__':main()
