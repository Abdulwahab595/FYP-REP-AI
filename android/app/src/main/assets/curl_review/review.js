"use strict";

(() => {
  const ui = id => document.getElementById(id);
  const set = JSON.parse(ui("set-data").textContent);
  const isPress = set.exercise === "shoulder_press";
  const isSquat = set.exercise === "squat_depth";
  const guide = createRepAIAvatar();
  const recordedBody = createRecordedBodyRenderer();
  const repPicker = ui("rep");
  const timeline = ui("timeline");
  const playButton = ui("play");
  const video = ui("user-video");
  const videoData = globalThis.repAIVideo;
  const threshold = isPress ? 0.6 : 0.8;
  const referenceMs = 4739;
  const svgNamespace = "http://www.w3.org/2000/svg";
  // The existing renderer uses right-side IDs as slots. For a left rep, route
  // the actual left joints into those slots without mirroring their coordinates.
  const leftSlots = new Map([[0, 0], [7, 8], [11, 12], [12, 11], [13, 14],
    [15, 16], [23, 24], [24, 23]]);
  if(isSquat) for(const [left,right] of [[25,26],[27,28],[29,30],[31,32]]) leftSlots.set(left,right);
  const armBones = [[8, 12], [11, 12], [11, 23], [12, 24], [23, 24], [12, 14], [14, 16]];
  if (isPress) armBones.push([11, 13], [13, 15]);
  if (isSquat) armBones.push([24,26],[26,28],[28,30],[28,32],[30,32]);
  const svg = (name, attributes) => {
    const node = document.createElementNS(svgNamespace, name);
    for (const [key, value] of Object.entries(attributes)) node.setAttribute(key, value);
    return node;
  };
  const label = {PRESENT: "Needs attention", NOT_OBSERVED: "No issue observed", UNKNOWN: "Could not assess", NOT_CHECKED: "Not checked in this saved set"};
  let rep;
  let scene;
  let time = 0;
  let running = false;
  let animationId = 0;
  let previousTick = 0;
  let previousPaint = 0;
  let lastUserKey = "";
  let lastGuideKey = "";
  let videoFailed = false;
  let videoFinished = false;
  let presentedTime = null;
  let playToken = 0;
  let loadingVideo = false;
  let playPending = false;
  let videoObjectUrl = null;
  let firstVideoFrameReported = false;

  const hasVideo = () => !!(set.videoFileName && !videoFailed && rep?.clip?.videoStartMs != null);
  const videoStart = () => rep.clip.videoStartMs / 1000;

  function reportVideo(event, message) {
    if (typeof videoData?.report !== "function") return;
    try {
      videoData.report(JSON.stringify({
        event, message, rep: rep?.number, time: video.currentTime,
        readyState: video.readyState, networkState: video.networkState,
        errorCode: video.error?.code, errorMessage: video.error?.message,
        width: video.videoWidth, height: video.videoHeight,
        userAgent: globalThis.navigator?.userAgent,
        source: video.currentSrc?.startsWith("blob:") ? "local_blob" : "local_url"
      }));
    } catch (_) { }
  }

  function prepareScene(clip) {
    if (!clip) return null;
    const frames = clip.frames.map(frame => ({
      time: frame.timeMs,
      points: frame.points.flatMap(point => {
        const index = set.arm === "left" ? leftSlots.get(point.index) : point.index;
        return index === undefined ? [] : [{
          index, x: point.x, y: point.y, presence: point.confidence, visibility: point.confidence
        }];
      })
    }));
    const geometry = {width: clip.width, height: clip.height};
    const upperLengths = [];
    const torsoLengths = [];
    const xs = [];
    const ys = [];
    for (const frame of frames) {
      const joints = new Map(frame.points.map(p => [p.index, p]));
      for (const index of isSquat ? [0,8,11,12,14,16,23,24,26,28,30,32] : isPress ? [0, 7, 8, 11, 12, 13, 14, 15, 16, 23, 24] : [0, 8, 12, 14, 16, 24]) {
        const point = joints.get(index);
        if (point && point.visibility >= 0.5) {
          xs.push(point.x * clip.width);
          ys.push(point.y * clip.height);
        }
      }
      const shoulder = joints.get(12);
      const lengths = [[joints.get(14), upperLengths], [joints.get(24), torsoLengths]];
      for (const [point, values] of lengths) {
        if (shoulder?.visibility >= threshold && point?.visibility >= threshold) {
          values.push(Math.hypot((shoulder.x - point.x) * clip.width, (shoulder.y - point.y) * clip.height));
        }
      }
    }
    const median = values => values.sort((a, b) => a - b)[Math.floor(values.length / 2)];
    const padding = Math.max(28, Math.min(clip.width, clip.height) * 0.09);
    const left = Math.min(...xs) - padding;
    const top = Math.min(...ys) - padding;
    const width = Math.max(...xs) - left + padding;
    const height = Math.max(...ys) - top + padding;
    ui("user-pose").setAttribute("viewBox", [left, top, width, height].join(" "));
    if (set.videoFileName && !videoFailed && clip.videoStartMs != null) {
      ui("user-pose").setAttribute("viewBox", [0, 0, clip.width, clip.height].join(" "));
    }
    return {frames, geometry, duration: clip.durationMs, scaleHint: {
      upperArmLength: median(upperLengths), torsoLength: median(torsoLengths)
    }};
  }

  function frameAt(frames, position) {
    let low = 0;
    let high = frames.length - 1;
    if (!frames.length || frames[0].time > position) return null;
    while (low < high) {
      const middle = Math.ceil((low + high) / 2);
      if (frames[middle].time <= position) low = middle;
      else high = middle - 1;
    }
    return position - frames[low].time <= 350 ? frames[low] : null;
  }

  function focus() {
    if (isSquat) return rep.straightening === "PRESENT" ? "depth" : "none";
    if (rep.straightening === "PRESENT") return "extension";
    if (isPress && rep.unevenPress === "PRESENT") return "extension";
    if (rep.upperArm === "PRESENT") return "upper-arm";
    return "none";
  }

  function drawUser(showSkeleton) {
    const position = hasVideo() ? presentedTime : time;
    const frame = scene && position != null ? frameAt(scene.frames, Math.min(position, scene.duration)) : null;
    const key = (frame?.time ?? "gap") + "/" + showSkeleton + "/" + hasVideo() + "/" + loadingVideo + "/" + video.seeking;
    if (lastUserKey === key) return;
    lastUserKey = key;
    const body = ui("user-body");
    const skeleton = ui("user-skeleton");
    body.style.display = hasVideo() ? "none" : "";
    skeleton.replaceChildren();
    if (!frame?.points.length) {
      body.innerHTML = "";
      ui("tracking").textContent = loadingVideo ? "Loading your recording"
        : hasVideo() && video.seeking ? "Seeking recording"
        : scene ? "Tracking gap" : "Replay unavailable";
      return;
    }
    const region = focus();
    body.innerHTML = hasVideo() || isPress || isSquat ? "" : recordedBody.render({
      geometry: scene.geometry, landmarks: frame.points, focus: region,
      scaleHint: scene.scaleHint, confidenceThreshold: threshold,
      palette: {accent: "#ffca6f"}
    }).svg;
    body.setAttribute("opacity", showSkeleton ? "0.42" : "0.9");
    const joints = new Map(frame.points.map(p => [p.index, p]));
    const clear = (isSquat ? [24,26,28] : isPress ? [11,12,13,14,15,16,23,24] : [12,14,16,24]).every(index => joints.get(index)?.visibility >= threshold);
    ui("tracking").textContent = clear ? (hasVideo() ? "Your video + recorded pose" : "Recorded pose") : showSkeleton
      ? "Low visibility · dashed estimates" : "Low visibility · parts hidden";
    // If local video is unavailable, retain a clearly labelled bilateral pose
    // replay. Do not substitute the single-arm curl body reconstruction.
    if ((isPress || isSquat) && !hasVideo()) {
      for (const [a,b] of armBones) {
        const start=joints.get(a),end=joints.get(b);
        if (!start || !end || Math.min(start.visibility,end.visibility)<threshold) continue;
        body.append(svg("line",{x1:start.x*scene.geometry.width,y1:start.y*scene.geometry.height,
          x2:end.x*scene.geometry.width,y2:end.y*scene.geometry.height,
          stroke:"#6c858a","stroke-width":14,"stroke-linecap":"round"}));
      }
    }
    if (!showSkeleton) return;
    for (const [a, b] of armBones) {
      const start = joints.get(a), end = joints.get(b);
      if (!start || !end) continue;
      const reliable = start.visibility >= threshold && end.visibility >= threshold;
      const highlighted = (a === 12 && b === 14 && region === "upper-arm") ||
        ((a === 14 && b === 16 || isPress && a === 13 && b === 15) && region === "extension") ||
        (isSquat && region === "depth" && (a===24&&b===26 || a===26&&b===28));
      skeleton.append(svg("line", {
        x1: start.x * scene.geometry.width, y1: start.y * scene.geometry.height,
        x2: end.x * scene.geometry.width, y2: end.y * scene.geometry.height,
        stroke: reliable ? (highlighted ? "#ffca6f" : "#e3eee9") : "#9aabb8",
        "stroke-width": reliable ? 4 : 3, "stroke-dasharray": reliable ? "none" : "4 6"
      }));
    }
    for (const index of isSquat ? [8,12,14,16,24,26,28,30,32] : isPress ? [7,8,11,12,13,14,15,16,23,24] : [8,12,14,16,24]) {
      const point = joints.get(index);
      if (point?.visibility >= threshold) skeleton.append(svg("circle", {
        cx: point.x * scene.geometry.width, cy: point.y * scene.geometry.height, r: 4, fill: "#e3eee9"
      }));
    }
  }

  const duration = () => isSquat && scene ? scene.duration : Math.max(scene?.duration || 0, referenceMs);
  const seconds = ms => (ms / 1000).toFixed(1) + " s";

  function paint() {
    const showSkeleton = ui("skeleton").checked;
    drawUser(showSkeleton);
    let guidePosition=time;
    if(isSquat && scene) {
      const position=Math.max(0,Math.min(scene.duration,hasVideo() && presentedTime!=null ? presentedTime : time));
      const peak=rep.clip?.phasePeakMs;
      guidePosition=Number.isFinite(peak) && peak>0 && peak<scene.duration
        ? position<=peak ? position/peak*referenceMs/2
          : referenceMs/2+(position-peak)/(scene.duration-peak)*referenceMs/2
        : position/scene.duration*referenceMs;
    }
    const guideTime = guidePosition >= referenceMs ? referenceMs : Math.floor(guidePosition / 80) * 80;
    const guideKey = guideTime + "/" + showSkeleton + "/" + focus();
    if (lastGuideKey !== guideKey) {
      lastGuideKey = guideKey;
      ui("guide").innerHTML = guide.render({
        elapsedMs: guideTime,
        durationMs: referenceMs, width: 240, height: 300, focus: focus(),
        exercise: set.exercise,
        showSkeleton, boneColor: "#e3eee9"
      }).svg;
    }
    timeline.value = Math.round(time);
    ui("clock").textContent = seconds(time) + " / " + seconds(duration());
    timeline.setAttribute("aria-valuetext", ui("clock").textContent);
  }

  function pause() {
    playToken++;
    playPending = false;
    running = false;
    cancelAnimationFrame(animationId);
    video.pause();
    playButton.disabled = loadingVideo;
    playButton.textContent = loadingVideo ? "Loading…" : time >= duration() ? "Play again" : "Play";
  }

  function tick(now) {
    if (!running) return;
    if (hasVideo() && !videoFinished) {
      time = Math.max(0, (video.currentTime - videoStart()) * 1000);
      if (typeof video.requestVideoFrameCallback !== "function") presentedTime = time;
      if (time >= scene.duration) {
        time = scene.duration;
        video.pause();
        videoFinished = true;
      }
    } else {
      time = Math.min(duration(), time + (now - previousTick) * Number(ui("speed").value));
    }
    previousTick = now;
    if (now - previousPaint >= 65 || time >= duration()) {
      paint();
      previousPaint = now;
    }
    if (time >= duration()) pause();
    else animationId = requestAnimationFrame(tick);
  }

  function startPlaying() {
    playPending = false;
    running = true;
    playButton.textContent = "Pause";
    previousTick = performance.now();
    previousPaint = previousTick - 65;
    animationId = requestAnimationFrame(tick);
  }

  function play() {
    if (loadingVideo) return;
    if (time >= duration()) {
      time = 0;
      seekVideo();
      paint();
    }
    videoFinished = hasVideo() && time >= scene.duration;
    if (hasVideo() && !videoFinished) {
      const token = ++playToken;
      playPending = true;
      playButton.textContent = "Starting…";
      video.playbackRate = Number(ui("speed").value);
      video.play().then(() => {
        if (token === playToken) startPlaying();
      }).catch(error => {
        if (token === playToken) videoFallback(error.message);
      });
    } else startPlaying();
  }

  function selectRep(number) {
    pause();
    rep = set.reps.find(item => item.number === number);
    scene = prepareScene(rep.clip);
    lastUserKey = "";
    time = 0;
    videoFinished = false;
    video.hidden = !hasVideo();
    ui("user-title").textContent = hasVideo() ? "Your recording" : "Your movement";
    seekVideo();
    timeline.max = duration();
    ui("straightening").textContent = label[rep.straightening];
    ui("upper-arm").textContent = label[rep.upperArm];
    ui("straightening").dataset.state = rep.straightening;
    ui("upper-arm").dataset.state = rep.upperArm;
    const unevenState = rep.unevenPress ?? "NOT_CHECKED";
    ui("uneven-press").textContent = label[unevenState];
    ui("uneven-press").dataset.state = unevenState;
    ui("correction").textContent = rep.correction || "";
    ui("correction").hidden = !rep.correction;
    playButton.textContent = loadingVideo ? "Loading…" : "Play";
    paint();
  }

  function seekVideo() {
    if (!hasVideo()) return;
    presentedTime = null;
    lastUserKey = "";
    videoFinished = time >= scene.duration;
    const target = videoStart() + Math.min(time, scene.duration) / 1000;
    video.currentTime = target;
  }

  function videoFallback(message) {
    reportVideo("fallback", typeof message === "string" ? message : video.error?.message);
    loadingVideo = false;
    pause();
    videoFailed = true;
    selectRep(rep.number);
    ui("tracking").textContent = "Video unavailable · pose replay";
  }

  async function loadVideo() {
    loadingVideo = true;
    pause();
    paint();
    reportVideo("load_started");
    try {
      if (typeof videoData?.size === "function") {
        const total = Number(videoData.size());
        if (!Number.isSafeInteger(total) || total <= 0) throw new Error("The saved video is empty.");
        const parts = [];
        let offset = 0;
        while (offset < total) {
          const encoded = videoData.readChunk(offset);
          if (!encoded) throw new Error("The saved video could not be read completely.");
          const raw = atob(encoded);
          const bytes = new Uint8Array(raw.length);
          for (let index = 0; index < raw.length; index++) bytes[index] = raw.charCodeAt(index);
          parts.push(bytes);
          offset += bytes.length;
          await new Promise(resolve => setTimeout(resolve, 0));
        }
        if (offset !== total) throw new Error("The saved video size changed while loading.");
        videoObjectUrl = URL.createObjectURL(new Blob(parts, {type: "video/mp4"}));
        video.src = videoObjectUrl;
        reportVideo("bytes_loaded", String(total));
      } else video.src = "set-video.mp4";
      video.muted = true;
      video.preload = "auto";
      video.load();
    } catch (error) {
      videoFallback(error.message);
    }
  }

  function watchVideoFrame() {
    if (typeof video.requestVideoFrameCallback !== "function") return;
    video.requestVideoFrameCallback((_, metadata) => {
      if (!firstVideoFrameReported) {
        firstVideoFrameReported = true;
        reportVideo("frame_presented", String(metadata.mediaTime));
      }
      if (hasVideo()) {
        const position = Math.round(metadata.mediaTime * 1000) - rep.clip.videoStartMs;
        presentedTime = position >= -1 && position <= scene.duration + 100
          ? Math.max(0, Math.min(position, scene.duration)) : null;
        paint();
      }
      watchVideoFrame();
    });
  }

  if (isPress) {
    document.title="Shoulder press movement review";
    document.querySelector("h1").textContent="Review your press";
    ui("guide").setAttribute("aria-label","Illustrative shoulder press animation");
    ui("guide").nextElementSibling.textContent="Illustrative shoulder press";
    ui("straightening").previousElementSibling.textContent="Upward extension";
    ui("upper-arm").parentElement.hidden=true;
    ui("uneven-press").parentElement.hidden=false;
  }
  if (isSquat) {
    document.title="Squat movement review";
    document.querySelector("h1").textContent="Review your squat";
    ui("guide").setAttribute("aria-label","Illustrative squat animation");
    ui("guide").nextElementSibling.textContent="Illustrative squat";
    if(set.arm==="left") ui("guide").style.transform="scaleX(-1)";
    ui("straightening").previousElementSibling.textContent="Squat depth";
    ui("upper-arm").parentElement.hidden=true;
    document.querySelector(".note").textContent="Your saved video and pose follow the recorded view. The reference follows the squat phases and illustrates depth; it is not a reconstruction of you.";
  }
  ui("set-info").textContent = (isPress ? "Both arms" : (set.arm === "left" ? "Left" : "Right") + (isSquat ? " side" : " arm")) + " · " + set.count + " reps counted";
  for (const item of set.reps) {
    const option = document.createElement("option");
    option.value = item.number;
    const checks = isPress ? [item.straightening, ...(item.unevenPress == null ? [] : [item.unevenPress])]
      : isSquat ? [item.straightening] : [item.straightening, item.upperArm];
    const outcome = checks.includes("PRESENT") ? "Needs attention"
      : checks.every(state => state === "UNKNOWN") ? "Unassessed"
      : checks.includes("UNKNOWN") ? "Partly assessed" : "No issue found";
    option.textContent = "Rep " + item.number + " · " + outcome + (item.clip ? "" : " · No replay");
    repPicker.append(option);
  }
  repPicker.value = set.initialRep;
  repPicker.addEventListener("change", () => selectRep(Number(repPicker.value)));
  playButton.addEventListener("click", () => running || playPending ? pause() : play());
  ui("restart").addEventListener("click", () => { pause(); time = 0; seekVideo(); paint(); play(); });
  timeline.addEventListener("input", () => { time = Number(timeline.value); pause(); seekVideo(); paint(); });
  ui("speed").addEventListener("change", () => { video.playbackRate = Number(ui("speed").value); });
  video.addEventListener("error", videoFallback);
  video.addEventListener("loadedmetadata", () => {
    loadingVideo = false;
    playButton.disabled = false;
    if (!running && !playPending) playButton.textContent = "Play";
    reportVideo("loadedmetadata");
    seekVideo();
    paint();
  });
  video.addEventListener("loadeddata", () => {
    loadingVideo = false;
    playButton.disabled = false;
    if (!running && !playPending) playButton.textContent = "Play";
    reportVideo("loadeddata");
    paint();
  });
  for (const event of ["playing", "waiting", "stalled", "pause", "seeking"]) {
    video.addEventListener(event, () => reportVideo(event));
  }
  video.addEventListener("seeked", () => {
    reportVideo("seeked");
    if (hasVideo() && typeof video.requestVideoFrameCallback !== "function") {
      presentedTime = Math.max(0, (video.currentTime - videoStart()) * 1000);
      paint();
    }
  });
  video.addEventListener("ended", () => { videoFinished = true; });
  ui("skeleton").addEventListener("change", paint);
  document.addEventListener("visibilitychange", () => { if (document.hidden) pause(); });
  selectRep(set.initialRep);
  if (set.videoFileName) {
    loadVideo();
    watchVideoFrame();
  }
  globalThis.addEventListener?.("unload", () => {
    if (videoObjectUrl) URL.revokeObjectURL(videoObjectUrl);
  });
})();
