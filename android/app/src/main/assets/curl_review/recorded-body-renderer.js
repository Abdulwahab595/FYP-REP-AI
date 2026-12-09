/* Fixed-view body surface for saved REP-AI image landmarks.
 * Joint positions are measured x/y. Volume, thickness and depth ordering are
 * illustrative: this is not reconstructed anatomy or a freely rotatable body.
 * Draw the original skeleton after this surface; apply group opacity outside.
 */
function createRecordedBodyRenderer() {
  const defaults={skin:'#c9d7d1',shirt:'#668d85',accent:'#b07826',shadow:'#153b32'};
  const clamp=(n,a,b)=>Math.max(a,Math.min(b,n));
  const add=(a,b)=>a.map((v,i)=>v+b[i]),sub=(a,b)=>a.map((v,i)=>v-b[i]),mul=(a,n)=>a.map(v=>v*n);
  const dot=(a,b)=>a.reduce((s,v,i)=>s+v*b[i],0),cross=(a,b)=>[a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]];
  const norm=a=>{const n=Math.hypot(...a);return n>1e-8?mul(a,1/n):[0,1,0];};
  const mid=(a,b)=>mul(add(a,b),.5),distance=(a,b)=>Math.hypot(...sub(a,b));
  const light=norm([-.35,-.6,1]);
  function rgb(value){let s=String(value||'').replace('#','');if(s.length===3)s=[...s].map(x=>x+x).join('');return /^[0-9a-f]{6}$/i.test(s)?[0,2,4].map(i=>parseInt(s.slice(i,i+2),16)):[150,170,164];}
  function render(options={}) {
    const width=Number(options.geometry?.width),height=Number(options.geometry?.height),threshold=Number.isFinite(options.confidenceThreshold)?options.confidenceThreshold:.8;
    const kind='fixed-view-illustrative-volume-around-recorded-2d-joints';
    if(!(width>0&&height>0&&Number.isFinite(width)&&Number.isFinite(height)))return {svg:'',meta:{kind,anchors:{},renderedParts:[],omittedParts:['invalid_geometry'],bounds:null,triangleCount:0}};
    const raw=new Map((options.landmarks||[]).map(p=>[p.index,p])),anchors={},renderedParts=[],omittedParts=[],triangles=[];
    for(const [i,p]of raw){if(Number.isFinite(p.x)&&Number.isFinite(p.y)){anchors[i]={x:p.x*width,y:p.y*height,reliable:Number.isFinite(p.visibility)&&Number.isFinite(p.presence)&&p.visibility>=threshold&&p.presence>=threshold};}}
    const good=i=>!!anchors[i]?.reliable,P=i=>[anchors[i].x,anchors[i].y,0];
    const upperLength=Number.isFinite(options.scaleHint?.upperArmLength)?options.scaleHint.upperArmLength:good(12)&&good(14)?distance(P(12),P(14)):80;
    const torsoLength=Number.isFinite(options.scaleHint?.torsoLength)?options.scaleHint.torsoLength:good(11)&&good(12)&&good(23)&&good(24)?distance(mid(P(11),P(12)),mid(P(23),P(24))):upperLength*1.7;
    const armRadius=clamp(upperLength*.105,7,15),foreRadius=armRadius*.82,torsoRadius=clamp(torsoLength*.18,18,40),headRadius=clamp(torsoLength*.115,15,26);
    const palette={...defaults,...options.palette},colors=Object.fromEntries(Object.entries(palette).map(([k,v])=>[k,rgb(v)]));
    const focus=options.focus||'none';
    function surface(part,center,axisRadius,radius,depth,axis,material,layer=0,lat=6,lon=12) {
      const along=norm(axis),across=[-along[1],along[0],0],vertices=[];
      for(let i=0;i<=lat;i++)for(let j=0;j<lon;j++){
        const a=Math.PI*i/lat,b=2*Math.PI*j/lon;
        vertices.push(add(center,add(add(mul(along,axisRadius*Math.cos(a)),mul(across,radius*Math.sin(a)*Math.cos(b))),[0,0,depth*Math.sin(a)*Math.sin(b)])));
      }
      const face=(a,b,c)=>{let points=[vertices[a],vertices[b],vertices[c]],n=cross(sub(points[1],points[0]),sub(points[2],points[0]));if(Math.hypot(...n)<1e-7)return;const centroid=mul(add(add(points[0],points[1]),points[2]),1/3);if(dot(n,sub(centroid,center))<0){[points[1],points[2]]=[points[2],points[1]];n=mul(n,-1);}if(n[2]<=0)return;triangles.push({part,points,normal:n,material,layer,z:centroid[2]});};
      for(let i=0;i<lat;i++)for(let j=0;j<lon;j++){const a=i*lon+j,b=i*lon+(j+1)%lon,c=(i+1)*lon+j,d=(i+1)*lon+(j+1)%lon;face(a,c,b);face(b,c,d);}
    }
    function ellipsoid(part,c,rx,ry,depth,material,layer){surface(part,c,ry,rx,depth,[0,1,0],material,layer);}
    function segment(part,a,b,radius,material,layer){const n=distance(a,b);if(n<1e-5)return false;surface(part,mid(a,b),n*.5,radius,radius,sub(b,a),material,layer);return true;}
    function include(part,required,draw){if(required.every(good)){draw();renderedParts.push(part);}else omittedParts.push(part);}
    // Only high-confidence recorded landmarks anchor body surfaces. No far arm,
    // lower legs, hand-held weight or new anatomical motion is manufactured.
    include('torso',[11,12,23,24],()=>{
      const shoulders=mid(P(11),P(12)),hips=mid(P(23),P(24));
      segment('torso',shoulders,hips,torsoRadius,'shirt',0);
      ellipsoid('waist',hips,torsoRadius*.78,clamp(torsoLength*.08,9,20),torsoRadius*.65,'shirt',0);
    });
    include('neck',[8,11,12],()=>{
      const ear=P(8),shoulders=mid(P(11),P(12)),axis=norm(sub(shoulders,ear));
      const start=add(ear,mul(axis,headRadius*.75));segment('neck',start,shoulders,armRadius*.62,'skin',1);
    });
    include('head',[8,0],()=>{
      const ear=P(8),nose=P(0),direction=norm(sub(nose,ear)),center=add(ear,mul(direction,headRadius*.1));
      ellipsoid('head',center,headRadius*.9,headRadius*1.12,headRadius*.85,'skin',2);
      ellipsoid('nose',nose,headRadius*.16,headRadius*.18,headRadius*.27,'skin',2);
    });
    include('upper_arm',[12,14],()=>{
      segment('upper_arm',P(12),P(14),armRadius,focus==='upper-arm'?'accent':'skin',3);
      ellipsoid('shoulder',P(12),armRadius,armRadius,armRadius,'shirt',3);
      ellipsoid('elbow',P(14),armRadius*.9,armRadius*.9,armRadius*.9,focus==='upper-arm'?'accent':'skin',4);
    });
    include('forearm',[14,16],()=>{
      segment('forearm',P(14),P(16),foreRadius,focus==='extension'?'accent':'skin',5);
      ellipsoid('wrist',P(16),foreRadius*.72,foreRadius*.85,foreRadius*.72,'skin',6);
    });
    triangles.sort((a,b)=>a.layer-b.layer||a.z-b.z);
    const svg=triangles.map(t=>{const n=norm(t.normal),brightness=.57+.43*Math.max(0,dot(n,light)),base=colors[t.material],shadow=colors.shadow;const color=base.map((v,i)=>Math.round(v*brightness+shadow[i]*(1-brightness)*.1));return '<polygon points="'+t.points.map(p=>p[0].toFixed(4)+','+p[1].toFixed(4)).join(' ')+'" fill="rgb('+color.join(',')+')" stroke="rgb('+color.join(',')+')" stroke-width="0.25" stroke-linejoin="round"/>';}).join('');
    const points=triangles.flatMap(t=>t.points),bounds=points.length?{minX:Math.min(...points.map(p=>p[0])),maxX:Math.max(...points.map(p=>p[0])),minY:Math.min(...points.map(p=>p[1])),maxY:Math.max(...points.map(p=>p[1]))}:null;
    return {svg,meta:{kind,anchors,renderedParts,omittedParts,bounds,triangleCount:triangles.length,confidenceThreshold:threshold,scale:{upperArmLength:upperLength,torsoLength},projection:'orthographic-original-image-x-y',recoveredDepth:false}};
  }
  return {render};
}
if(typeof module!=='undefined'&&module.exports)module.exports={createRecordedBodyRenderer};
