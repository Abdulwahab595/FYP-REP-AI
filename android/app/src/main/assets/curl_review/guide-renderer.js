/* REP-AI authored reference mannequin. No third-party assets or dependencies.
 * This illustrative motion awaits technique review. It is not a reconstruction
 * of the user's movement and is not evidence of model accuracy.
 */
function createRepAIAvatar() {
  const PI = Math.PI;
  const defaults = { skin: '#c7d3d0', shirt: '#5b7774', pants: '#344d4b', accent: '#13856d', weight: '#344247', shadow: '#10252a' };
  const add = (a,b) => [a[0]+b[0],a[1]+b[1],a[2]+b[2]];
  const sub = (a,b) => [a[0]-b[0],a[1]-b[1],a[2]-b[2]];
  const mul = (a,s) => [a[0]*s,a[1]*s,a[2]*s];
  const dot = (a,b) => a[0]*b[0]+a[1]*b[1]+a[2]*b[2];
  const cross = (a,b) => [a[1]*b[2]-a[2]*b[1],a[2]*b[0]-a[0]*b[2],a[0]*b[1]-a[1]*b[0]];
  const norm = a => {const n=Math.hypot(...a);return n>1e-10?mul(a,1/n):[0,1,0];};
  const clamp=(x,a,b)=>Math.max(a,Math.min(b,x));
  const light=norm([-.55,.75,.9]);
  const meshCache = new Map();

  function poseAt(options={}, durationArg) {
    const o = typeof options==='number' ? {elapsedMs:options,durationMs:durationArg} : options;
    const durationMs=Number.isFinite(o.durationMs)&&o.durationMs>0?o.durationMs:4739;
    const elapsedMs=Number.isFinite(o.elapsedMs)?clamp(o.elapsedMs,0,durationMs):0;
    const phase=elapsedMs/durationMs;
    if(o.exercise==='squat_depth') {
      const depth=Math.sin(PI*phase)**2,shinAngle=30*depth*PI/180,thighAngle=90*depth*PI/180,lean=28*depth*PI/180;
      function leg(sign) {
        const ankle=[sign*.12,.08,0];
        const knee=add(ankle,[0,.42*Math.cos(shinAngle),.42*Math.sin(shinAngle)]);
        const hip=add(knee,[0,.42*Math.cos(thighAngle),-.42*Math.sin(thighAngle)]);
        return {ankle,knee,hip};
      }
      const right=leg(-1),left=leg(1),hipCenter=mul(add(right.hip,left.hip),.5);
      const shoulderCenter=add(hipCenter,[0,.58*Math.cos(lean),.58*Math.sin(lean)]);
      const head=add(shoulderCenter,[0,.26*Math.cos(lean),.26*Math.sin(lean)]);
      function arm(sign) {
        const shoulder=add(shoulderCenter,[sign*.265,0,0]);
        const elbow=add(shoulder,[sign*.015,-.14,.31]);
        const wrist=add(elbow,[-sign*.055,.015,.30]);
        return {shoulder,elbow,wrist};
      }
      const ra=arm(-1),la=arm(1);
      const a=sub(ra.shoulder,ra.elbow),b=sub(ra.wrist,ra.elbow);
      const elbowAngleDeg=Math.acos(clamp(dot(a,b)/Math.hypot(...a)/Math.hypot(...b),-1,1))*180/PI;
      return {elapsedMs,durationMs,phase,exercise:'squat_depth',elbowAngleDeg,
        kneeAngleDeg:180-120*depth,upperArmMotionDeg:0,hipCenter,shoulderCenter,head,
        joints:{rightHip:right.hip,rightKnee:right.knee,rightAnkle:right.ankle,
          leftHip:left.hip,leftKnee:left.knee,leftAnkle:left.ankle,
          rightShoulder:ra.shoulder,rightElbow:ra.elbow,rightWrist:ra.wrist,
          leftShoulder:la.shoulder,leftElbow:la.elbow,leftWrist:la.wrist}};
    }
    if(o.exercise==='shoulder_press') {
      const lift=Math.sin(PI*phase)**2,elbowAngleDeg=90+80*lift;
      const theta=80*lift*PI/180,forearm=theta+(180-elbowAngleDeg)*PI/180;
      function arm(sign) {
        const shoulder=[sign*.265,1.475,.005];
        const elbow=add(shoulder,[sign*.37*Math.cos(theta),.37*Math.sin(theta),0]);
        const wrist=add(elbow,[sign*.335*Math.cos(forearm),.335*Math.sin(forearm),0]);
        return {shoulder,elbow,wrist};
      }
      const right=arm(-1),left=arm(1);
      return {elapsedMs,durationMs,phase,exercise:'shoulder_press',elbowAngleDeg,upperArmMotionDeg:80*lift,
        joints:{rightShoulder:right.shoulder,rightElbow:right.elbow,rightWrist:right.wrist,
          leftShoulder:left.shoulder,leftElbow:left.elbow,leftWrist:left.wrist}};
    }
    const elbowAngleDeg=168-118*Math.sin(PI*phase)**2;
    const flexion=(180-elbowAngleDeg)*PI/180;
    const rightShoulder=[-.265,1.475,.005],rightElbow=[-.285,1.105,.025];
    const rightWrist=add(rightElbow,[0,-.335*Math.cos(flexion),.335*Math.sin(flexion)]);
    return {elapsedMs,durationMs,phase,elbowAngleDeg,upperArmMotionDeg:0,
      joints:{rightShoulder,rightElbow,rightWrist,leftShoulder:[.265,1.475,.005],leftElbow:[.29,1.105,.012],leftWrist:[.285,.775,.045]}};
  }

  function basisBetween(a,b) {
    const axis=norm(sub(b,a)),helper=Math.abs(axis[1])<.94?[0,1,0]:[0,0,1];
    const x=norm(cross(helper,axis)),z=norm(cross(x,axis));
    return {x,y:axis,z,center:mul(add(a,b),.5),length:Math.hypot(...sub(b,a))};
  }

  function ellipsoid(center,radii,material,lat=5,lon=10,basis=null) {
    const vertices=[],tris=[];
    for(let i=0;i<=lat;i++)for(let j=0;j<lon;j++){
      const a=PI*i/lat,b=2*PI*j/lon;
      let p=[radii[0]*Math.sin(a)*Math.cos(b),radii[1]*Math.cos(a),radii[2]*Math.sin(a)*Math.sin(b)];
      if(basis)p=add(add(mul(basis.x,p[0]),mul(basis.y,p[1])),mul(basis.z,p[2]));
      vertices.push(add(center,p));
    }
    function triangle(a,b,c){const points=[vertices[a],vertices[b],vertices[c]],normal=cross(sub(points[1],points[0]),sub(points[2],points[0]));if(Math.hypot(...normal)<1e-9)return;const middle=mul(add(add(points[0],points[1]),points[2]),1/3);if(dot(normal,sub(middle,center))<0)[points[1],points[2]]=[points[2],points[1]];tris.push({points,material});}
    for(let i=0;i<lat;i++)for(let j=0;j<lon;j++){
      const a=i*lon+j,b=i*lon+(j+1)%lon,c=(i+1)*lon+j,d=(i+1)*lon+(j+1)%lon;
      triangle(a,c,b);triangle(b,c,d);
    }
    return tris;
  }

  function limb(a,b,radius,material,lat=5,lon=10) {
    const basis=basisBetween(a,b);
    return ellipsoid(basis.center,[radius,basis.length*.5+radius*.55,radius],material,lat,lon,basis);
  }

  function buildMesh(pose,focus) {
    const key=(pose.exercise||'bicep_curl')+'|'+pose.phase.toFixed(6)+'|'+focus;
    if(meshCache.has(key))return meshCache.get(key);
    const m=[],j=pose.joints;
    const sphere=(c,r,mat,lat,lon)=>m.push(...ellipsoid(c,r,mat,lat,lon));
    const bone=(a,b,r,mat,lat,lon)=>m.push(...limb(a,b,r,mat,lat,lon));
    if(pose.exercise==='squat_depth') {
      const center=mul(add(pose.hipCenter,pose.shoulderCenter),.5);
      m.push(...ellipsoid(center,[.235,.31,.14],'shirt',6,12,basisBetween(pose.hipCenter,pose.shoulderCenter)));
      sphere(pose.hipCenter,[.20,.14,.14],'pants',5,10);
      sphere(pose.head,[.118,.155,.126],'skin',7,12);
      bone(add(pose.shoulderCenter,[0,.045,0]),add(pose.head,[0,-.12,0]),.065,'skin',4,8);
      sphere(add(pose.head,[0,-.015,.124]),[.03,.035,.026],'skin',4,8);
      for(const side of ['left','right']) {
        const shoulder=j[side+'Shoulder'],elbow=j[side+'Elbow'],wrist=j[side+'Wrist'];
        const hip=j[side+'Hip'],knee=j[side+'Knee'],ankle=j[side+'Ankle'];
        sphere(shoulder,[.085,.085,.085],'shirt',4,8);
        bone(shoulder,elbow,.063,'skin',5,10);bone(elbow,wrist,.05,'skin',5,10);
        sphere(elbow,[.055,.055,.055],'skin',4,8);sphere(wrist,[.045,.055,.045],'skin',4,8);
        const selected=side==='right'&&focus==='depth';
        bone(hip,knee,.09,selected?'accent':'pants',5,10);
        bone(knee,ankle,.065,'pants',5,10);sphere(knee,[.07,.07,.07],selected?'accent':'pants',4,8);
        sphere(add(ankle,[0,-.035,.075]),[.075,.045,.155],'weight',5,10);
      }
      if(meshCache.size>100)meshCache.clear();meshCache.set(key,m);return m;
    }
    // Clothing and neutral head give the guide a human silhouette, without a face identity.
    sphere([0,1.335,.015],[.255,.245,.145],'shirt',6,12);
    sphere([0,1.095,.005],[.19,.205,.125],'shirt',5,10);
    sphere([0,.885,.005],[.205,.145,.13],'pants',5,10);
    sphere([-.105,.716,.01],[.105,.16,.112],'pants',4,8);
    sphere([.105,.716,.01],[.105,.16,.112],'pants',4,8);
    sphere([0,1.585,.005],[.072,.105,.072],'skin',4,8);
    sphere([0,1.77,.015],[.118,.155,.126],'skin',7,12);
    sphere([0,1.752,.139],[.033,.039,.029],'skin',4,8); // restrained profile nose
    sphere([-.118,1.774,.011],[.018,.037,.025],'skin',4,8);
    // Far arm remains resting. The right arm is the illustrated working arm.
    sphere(j.leftShoulder,[.088,.09,.088],'shirt',4,8);
    bone(j.leftShoulder,j.leftElbow,.068,'skin',5,10);
    bone(j.leftElbow,j.leftWrist,.054,'skin',5,10);
    sphere(j.leftElbow,[.059,.061,.059],'skin',4,8);
    sphere(add(j.leftWrist,[0,-.035,.014]),[.045,.065,.043],'skin',4,8);
    sphere(j.rightShoulder,[.088,.09,.088],'shirt',4,8);
    bone(j.rightShoulder,j.rightElbow,.071,focus==='extension'?'skin':'accent',5,10);
    bone(j.rightElbow,j.rightWrist,.055,focus==='extension'?'accent':'skin',5,10);
    sphere(j.rightElbow,[.06,.062,.06],'accent',4,8);
    sphere(j.rightWrist,[.049,.058,.048],'skin',4,8);
    // Dumbbell handle and two end plates; the hand stays around the handle.
    const w=j.rightWrist;
    bone(add(w,[-.125,0,0]),add(w,[.125,0,0]),.018,'weight',4,8);
    sphere(add(w,[-.108,0,0]),[.037,.075,.075],'weight',5,10);
    sphere(add(w,[.108,0,0]),[.037,.075,.075],'weight',5,10);
    if(pose.exercise==='shoulder_press') {
      const left=j.leftWrist;
      bone(add(left,[-.125,0,0]),add(left,[.125,0,0]),.018,'weight',4,8);
      sphere(add(left,[-.108,0,0]),[.037,.075,.075],'weight',5,10);
      sphere(add(left,[.108,0,0]),[.037,.075,.075],'weight',5,10);
    }
    if(meshCache.size>100)meshCache.clear();meshCache.set(key,m);return m;
  }

  function rgb(value) {
    if(Array.isArray(value))return value.slice(0,3).map(x=>clamp(Number(x)||0,0,255));
    let h=String(value||'').replace('#','');if(h.length===3)h=[...h].map(x=>x+x).join('');
    return /^[0-9a-f]{6}$/i.test(h)?[0,2,4].map(i=>parseInt(h.slice(i,i+2),16)):[150,170,164];
  }

  function projection(width,height,view,exercise) {
    const yaw=(view==='front'?0:view==='three-quarter'?58:90)*PI/180,pitch=5*PI/180;
    const sy=Math.sin(yaw),cy=Math.cos(yaw),sp=Math.sin(pitch),cp=Math.cos(pitch),distance=5;
    function camera(p){const d=-sy*p[0]+cy*p[2],y=p[1]-1.28;return [cy*p[0]+sy*p[2],cp*y-sp*d,sp*y+cp*d];}
    function raw(p){const c=camera(p),scale=distance/(distance-c[2]);return [c[0]*scale,-c[1]*scale,c[2]];}
    // Fixed framing across the motion: never resize or recenter a changing pose.
    const corners=[];
    for(const x of view==='front'?[-.9,.9]:[-.5,.5])
      for(const y of exercise==='squat_depth'?[-.02,1.98]:view==='front'?[.61,2.4]:[.61,1.98])
        for(const z of exercise==='squat_depth'?[-.6,.72]:[-.18,.45])corners.push(raw([x,y,z]));
    const minX=Math.min(...corners.map(p=>p[0])),maxX=Math.max(...corners.map(p=>p[0])),minY=Math.min(...corners.map(p=>p[1])),maxY=Math.max(...corners.map(p=>p[1]));
    const scale=Math.min((width-30)/(maxX-minX),(height-25)/(maxY-minY)),cx=(minX+maxX)/2,cy2=(minY+maxY)/2;
    return {project:p=>{const q=raw(p);return [width/2+(q[0]-cx)*scale,height/2+(q[1]-cy2)*scale,q[2]];},direction:[-sy*cp,sp,cy*cp]};
  }

  function render(options={}) {
    const width=Number.isFinite(options.width)?Math.max(160,options.width):420,height=Number.isFinite(options.height)?Math.max(160,options.height):265;
    const view=options.exercise==='shoulder_press'?'front':options.view==='three-quarter'||options.view==='angled'?'three-quarter':'side',focus=options.focus==='depth'?'depth':options.focus==='extension'?'extension':'upper-arm';
    const pose=poseAt(options),palette={...defaults,...options.palette},colors=Object.fromEntries(Object.entries(palette).map(([k,v])=>[k,rgb(v)]));
    const p=projection(width,height,view,pose.exercise),mesh=buildMesh(pose,focus),visible=[];
    for(const triangle of mesh){const v=triangle.points,n=norm(cross(sub(v[1],v[0]),sub(v[2],v[0])));if(dot(n,p.direction)<=-.02)continue;const q=v.map(p.project),brightness=.5+.5*Math.max(0,dot(n,light)),base=colors[triangle.material],shadow=colors.shadow;
      const color=base.map((x,i)=>Math.round(x*brightness+shadow[i]*(1-brightness)*.12));
      visible.push({depth:(q[0][2]+q[1][2]+q[2][2])/3,points:q.map(v=>v[0].toFixed(2)+','+v[1].toFixed(2)).join(' '),color:'rgb('+color.join(',')+')'});
    }
    visible.sort((a,b)=>a.depth-b.depth);
    const surface=visible.map(t=>'<polygon points="'+t.points+'" fill="'+t.color+'" stroke="'+t.color+'" stroke-width="0.35" stroke-linejoin="round"/>').join('');
    const showSkeleton=options.showSkeleton===true;
    const boneColor=options.boneColor||'#193f35';
    const guideJoints={shoulder:pose.joints.rightShoulder,elbow:pose.joints.rightElbow,wrist:pose.joints.rightWrist,hip:[-.16,.90,.01],ear:[-.118,1.774,.011]};
    if(pose.exercise==='shoulder_press') Object.assign(guideJoints,{leftShoulder:pose.joints.leftShoulder,
      leftElbow:pose.joints.leftElbow,leftWrist:pose.joints.leftWrist,leftHip:[.16,.90,.01]});
    if(pose.exercise==='squat_depth') Object.assign(guideJoints,{hip:pose.joints.rightHip,knee:pose.joints.rightKnee,
      ankle:pose.joints.rightAnkle,ear:add(pose.head,[-.118,0,0])});
    const projectedJoints=Object.fromEntries(Object.entries(guideJoints).map(([k,v])=>[k,p.project(v).slice(0,2)]));
    const links=[['ear','shoulder'],['shoulder','hip'],['shoulder','elbow'],['elbow','wrist']];
    if(pose.exercise==='shoulder_press') links.push(['shoulder','leftShoulder'],['leftShoulder','leftElbow'],['leftElbow','leftWrist'],['leftShoulder','leftHip'],['hip','leftHip']);
    if(pose.exercise==='squat_depth') links.push(['hip','knee'],['knee','ankle']);
    const skeleton=showSkeleton?'<g stroke="'+boneColor+'" stroke-width="2.8" stroke-linecap="round" fill="'+boneColor+'">'+links.map(([a,b])=>'<line x1="'+projectedJoints[a][0].toFixed(2)+'" y1="'+projectedJoints[a][1].toFixed(2)+'" x2="'+projectedJoints[b][0].toFixed(2)+'" y2="'+projectedJoints[b][1].toFixed(2)+'"/>').join('')+Object.values(projectedJoints).map(q=>'<circle cx="'+q[0].toFixed(2)+'" cy="'+q[1].toFixed(2)+'" r="3.1"/>').join('')+'</g>':'';
    const markup='<g opacity="'+(showSkeleton?.55:1)+'">'+surface+'</g>'+skeleton;
    const allPoints=mesh.flatMap(t=>t.points.map(p.project));
    const bounds={minX:Math.min(...allPoints.map(p=>p[0])),maxX:Math.max(...allPoints.map(p=>p[0])),minY:Math.min(...allPoints.map(p=>p[1])),maxY:Math.max(...allPoints.map(p=>p[1]))};
    const meta={elbowAngleDeg:pose.elbowAngleDeg,...(pose.exercise==='squat_depth'?{kneeAngleDeg:pose.kneeAngleDeg}:{}),phase:pose.phase,triangleCount:mesh.length,visibleTriangles:visible.length,width,height,view,focus,bounds,showSkeleton,projectedJoints,kind:'authored-illustrative-reference-not-user-reconstruction'};
    return {svg:markup,meta,markup,...meta};
  }

  return {render,poseAt};
}
if(typeof module!=='undefined'&&module.exports)module.exports={createRepAIAvatar};
