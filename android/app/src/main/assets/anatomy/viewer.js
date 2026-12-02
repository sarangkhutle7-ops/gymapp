import * as THREE from './vendor/three.module.min.js';
import { OrbitControls } from './vendor/OrbitControls.js';
import { GLTFLoader } from './vendor/GLTFLoader.js';
import { DRACOLoader } from './vendor/DRACOLoader.js';

const MODEL_URL = '../models/human_muscles_draco.glb';
const MANIFEST_URL = './muscle_manifest.json';

const VISUAL_COLORS = {
  recently_trained: 0xff4d5a,        // Red / Muscle Activation & Intensity
  recovering: 0xf59e0b,              // Amber / Recovering
  recovery_window_reached: 0x22c55e, // Green / Ready & Positive Recovery
  not_recently_trained: 0x94a3b8,    // Cool Slate / Untrained
};

// Reusable pooled materials (minimizes GPU shader/material allocations on mobile WebGL)
const STATE_MATERIALS = {};
const DIMMED_STATE_MATERIALS = {};

for (const [stateKey, hex] of Object.entries(VISUAL_COLORS)) {
  STATE_MATERIALS[stateKey] = new THREE.MeshStandardMaterial({
    color: hex,
    roughness: 0.48,
    metalness: 0.1,
  });
  DIMMED_STATE_MATERIALS[stateKey] = new THREE.MeshStandardMaterial({
    color: hex,
    roughness: 0.65,
    metalness: 0.04,
    transparent: true,
    opacity: 0.34,
    depthWrite: false,
  });
}

const SELECTED_MATERIAL = new THREE.MeshStandardMaterial({
  color: 0xa855f7,
  emissive: 0x7c3aed,
  emissiveIntensity: 0.56,
  roughness: 0.34,
  metalness: 0.14,
});

const HOVER_MATERIAL = new THREE.MeshStandardMaterial({
  color: 0xc084fc,
  emissive: 0x6d28d9,
  emissiveIntensity: 0.28,
  roughness: 0.44,
  metalness: 0.1,
});

const container = document.getElementById('canvas-container');
const loadingOverlay = document.getElementById('loading-overlay');
const loadingText = document.getElementById('loading-text');
const errorBanner = document.getElementById('error-banner');
const viewBadge = document.getElementById('view-badge');
const selectionBadge = document.getElementById('selection-badge');

const scene = new THREE.Scene();
scene.background = new THREE.Color(0x0b0d12);
const camera = new THREE.PerspectiveCamera(
  38,
  Math.max(container.clientWidth, 1) / Math.max(container.clientHeight, 1),
  0.05,
  30
);

// Use opaque WebGL (alpha: false) for reliable hardware compositing in Android Compose WebView
const renderer = new THREE.WebGLRenderer({ antialias: true, alpha: false, powerPreference: 'high-performance' });
renderer.setClearColor(0x0b0d12, 1);
renderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
renderer.outputColorSpace = THREE.SRGBColorSpace;
renderer.domElement.style.display = 'block';
renderer.domElement.style.width = '100%';
renderer.domElement.style.height = '100%';
container.appendChild(renderer.domElement);

let lastLayoutW = 0;
let lastLayoutH = 0;
function syncRendererSize() {
  const w = container.clientWidth || window.innerWidth || 0;
  const h = container.clientHeight || window.innerHeight || 0;
  if (w > 0 && h > 0 && (w !== lastLayoutW || h !== lastLayoutH)) {
    lastLayoutW = w;
    lastLayoutH = h;
    camera.aspect = w / h;
    camera.updateProjectionMatrix();
    renderer.setSize(w, h, false);
  }
}
syncRendererSize();
if (typeof ResizeObserver !== 'undefined') {
  new ResizeObserver(syncRendererSize).observe(container);
}

renderer.domElement.addEventListener('webglcontextlost', (e) => {
  e.preventDefault();
  showError('WebGL context lost on device GPU');
});

const controls = new OrbitControls(camera, renderer.domElement);
controls.enableDamping = true;
controls.dampingFactor = 0.09;
controls.enablePan = true;
controls.minDistance = 0.65;
controls.maxDistance = 4.2;

// Balanced studio lighting across both anterior (+Z) and posterior (-Z) anatomical faces
const hemiLight = new THREE.HemisphereLight(0xf8fafc, 0x334155, 1.35);
scene.add(hemiLight);

const frontKeyLight = new THREE.DirectionalLight(0xffffff, 1.45);
frontKeyLight.position.set(1.4, 2.2, 2.8);
scene.add(frontKeyLight);

const backFillLight = new THREE.DirectionalLight(0xe2e8f0, 1.35);
backFillLight.position.set(-1.3, 2.0, -2.8);
scene.add(backFillLight);

const rimLight = new THREE.DirectionalLight(0xa855f7, 0.45);
rimLight.position.set(0, 2.8, 0.2);
scene.add(rimLight);

// Subtle anatomical stance reference ring at floor level (no extra skeletal mesh required)
const baseRingGeo = new THREE.RingGeometry(0.28, 0.30, 48);
const baseRingMat = new THREE.MeshBasicMaterial({
  color: 0xa855f7,
  side: THREE.DoubleSide,
  transparent: true,
  opacity: 0.36,
});
const baseRing = new THREE.Mesh(baseRingGeo, baseRingMat);
baseRing.rotation.x = -Math.PI / 2;
baseRing.position.y = 0.005;
scene.add(baseRing);

function setTheme(isDark) {
  const bgHex = isDark ? 0x0b0d12 : 0xeef2f8;
  scene.background = new THREE.Color(bgHex);
  renderer.setClearColor(bgHex, 1);
  baseRingMat.color.setHex(isDark ? 0xa855f7 : 0x7c3aed);
  STATE_MATERIALS.not_recently_trained.color.setHex(isDark ? 0x94a3b8 : 0x64748b);
  DIMMED_STATE_MATERIALS.not_recently_trained.color.setHex(isDark ? 0x94a3b8 : 0x64748b);
  document.body.style.background = isDark ? '#0b0d12' : '#eef2f8';
  const pillBg = isDark ? 'rgba(18, 22, 32, 0.84)' : 'rgba(255, 255, 255, 0.88)';
  const pillText = isDark ? '#e2e8f0' : '#0f172a';
  const pillBorder = isDark ? 'rgba(168, 85, 247, 0.35)' : 'rgba(124, 58, 237, 0.28)';
  for (const el of document.querySelectorAll('.pill')) {
    el.style.background = pillBg;
    el.style.color = pillText;
    el.style.borderColor = pillBorder;
  }
}

// Runtime state
let manifest = null;
const meshByName = new Map();
const meshList = [];
const meshMetaByName = new Map();
const sanitizedToCanonical = new Map();
const muscleStateByName = new Map(); // canonical mesh_name -> stateKey

let currentView = 'front';
let activeSelection = {
  groupSlug: null,
  side: 'both', // left | right | both
  meshName: null,
  selectedNames: new Set(),
};
let hoveredMeshName = null;
let centerPoint = new THREE.Vector3(0, 0.85, 0);
let defaultCamDist = 2.25;
let cameraAnim = null;

function reportToAndroid(method, payload) {
  try {
    if (window.AndroidBridge && typeof window.AndroidBridge[method] === 'function') {
      window.AndroidBridge[method](typeof payload === 'string' ? payload : JSON.stringify(payload));
    }
  } catch (err) {
    console.warn('AndroidBridge call failed:', method, err);
  }
}

function showError(msg) {
  errorBanner.textContent = msg;
  errorBanner.style.display = 'block';
  loadingOverlay.classList.add('hidden');
  reportToAndroid('onViewerError', msg);
}

function applyMaterials() {
  const hasSelection = activeSelection.selectedNames.size > 0;
  for (const mesh of meshList) {
    const cName = mesh.userData.canonicalMeshName || mesh.name;
    const stateKey = muscleStateByName.get(cName) || 'not_recently_trained';
    if (activeSelection.selectedNames.has(cName)) {
      mesh.material = SELECTED_MATERIAL;
      mesh.renderOrder = 2;
    } else if (hoveredMeshName && hoveredMeshName === cName) {
      mesh.material = HOVER_MATERIAL;
      mesh.renderOrder = 1;
    } else if (hasSelection) {
      mesh.material = DIMMED_STATE_MATERIALS[stateKey] || DIMMED_STATE_MATERIALS.not_recently_trained;
      mesh.renderOrder = 0;
    } else {
      mesh.material = STATE_MATERIALS[stateKey] || STATE_MATERIALS.not_recently_trained;
      mesh.renderOrder = 0;
    }
  }
}

function setViewBadge(view, labelText) {
  viewBadge.textContent = view === 'back' ? 'BACK VIEW (POSTERIOR)' : 'FRONT VIEW (ANTERIOR)';
  if (labelText !== undefined) {
    selectionBadge.textContent = labelText || 'Tap any muscle to inspect';
  }
}

function setCameraView(view, immediate = false) {
  currentView = view === 'back' ? 'back' : 'front';
  setViewBadge(currentView);
  const zSign = currentView === 'back' ? -1 : 1;
  const targetPos = new THREE.Vector3(centerPoint.x, centerPoint.y + 0.04, centerPoint.z + zSign * defaultCamDist);

  if (immediate) {
    camera.position.copy(targetPos);
    controls.target.copy(centerPoint);
    controls.update();
    cameraAnim = null;
    return;
  }

  cameraAnim = {
    startPos: camera.position.clone(),
    endPos: targetPos,
    startTarget: controls.target.clone(),
    endTarget: centerPoint.clone(),
    startTime: performance.now(),
    durationMs: 360,
  };
}

function resolveMatchingMeshes({ groupSlug = null, side = 'both', meshName = null }) {
  const matched = new Set();
  const normalizedSide = side === 'left' || side === 'right' ? side : 'both';

  if (meshName && meshByName.has(meshName)) {
    const meta = meshMetaByName.get(meshName);
    if (!meta || normalizedSide === 'both' || meta.side === normalizedSide) {
      matched.add(meshName);
      return matched;
    }
  }

  if (!groupSlug || !manifest) {
    return matched;
  }

  // Match either leaf canonical group OR parent group (e.g. chest, back, shoulders)
  const parentInfo = manifest.parent_groups ? manifest.parent_groups[groupSlug] : null;
  const targetLeafSlugs = parentInfo ? new Set(parentInfo.sub_muscles) : new Set([groupSlug]);

  for (const meta of manifest.meshes) {
    const hitsGroup = meta.canonical_groups.some((g) => targetLeafSlugs.has(g));
    if (!hitsGroup) continue;
    if (normalizedSide !== 'both' && meta.side !== normalizedSide) continue;
    if (meshByName.has(meta.mesh_name)) {
      matched.add(meta.mesh_name);
    }
  }
  return matched;
}

function select({ groupSlug = null, side = 'both', meshName = null, focusCamera = false } = {}) {
  const selectedNames = resolveMatchingMeshes({ groupSlug, side, meshName });
  activeSelection = {
    groupSlug,
    side: side || 'both',
    meshName,
    selectedNames,
  };
  applyMaterials();

  let displayLabel = 'Tap any muscle to inspect';
  if (meshName && meshMetaByName.has(meshName) && selectedNames.size > 0) {
    const m = meshMetaByName.get(meshName);
    displayLabel = `${m.sub_muscle_label} (${m.side === 'left' ? 'L' : m.side === 'right' ? 'R' : 'Mid'})`;
  } else if (groupSlug && manifest) {
    const p = manifest.parent_groups?.[groupSlug];
    const l = manifest.leaf_groups?.[groupSlug];
    const baseLabel = p?.name || l?.name || groupSlug;
    const sideLabel = side === 'left' ? ' • Left' : side === 'right' ? ' • Right' : '';
    displayLabel = `${baseLabel}${sideLabel} (${selectedNames.size} meshes)`;
  }
  setViewBadge(currentView, displayLabel);

  // Auto-orient camera only when explicitly requested (e.g. user picks posterior muscle while in front view)
  if (focusCamera && groupSlug && manifest?.leaf_groups?.[groupSlug]) {
    const views = manifest.leaf_groups[groupSlug].views || [];
    if (views.length === 1 && views[0] === 'posterior' && currentView !== 'back') {
      setCameraView('back');
    } else if (views.length === 1 && views[0] === 'anterior' && currentView !== 'front') {
      setCameraView('front');
    }
  }
}

function clearSelection() {
  select({ groupSlug: null, side: activeSelection.side, meshName: null });
}

function applyMuscleStates(nodesList) {
  if (!Array.isArray(nodesList) || !manifest) return;
  for (const node of nodesList) {
    const gSlug = node.muscle_group_slug || node.muscleGroupSlug;
    const nodeSide = node.side;
    const stateKey = node.visual_state || node.visualState || 'not_recently_trained';
    for (const meta of manifest.meshes) {
      if (!meta.canonical_groups.includes(gSlug)) continue;
      if (nodeSide === 'left' && meta.side !== 'left') continue;
      if (nodeSide === 'right' && meta.side !== 'right') continue;
      muscleStateByName.set(meta.mesh_name, stateKey);
    }
  }
  applyMaterials();
}

// Tap / raycast picking (distinguishes drag from tap via < 10px travel)
const raycaster = new THREE.Raycaster();
const pointerNDC = new THREE.Vector2();
let pointerStart = null;

function handleTapPick(clientX, clientY) {
  const rect = renderer.domElement.getBoundingClientRect();
  pointerNDC.x = ((clientX - rect.left) / rect.width) * 2 - 1;
  pointerNDC.y = -((clientY - rect.top) / rect.height) * 2 + 1;

  raycaster.setFromCamera(pointerNDC, camera);
  const hits = raycaster.intersectObjects(meshList, false);
  if (!hits.length) {
    clearSelection();
    reportToAndroid('onSelectionCleared', {});
    return;
  }

  const pickedMesh = hits[0].object;
  const canonicalName = pickedMesh.userData.canonicalMeshName || pickedMesh.name;
  const meta = meshMetaByName.get(canonicalName);
  if (!meta) return;

  select({
    groupSlug: meta.canonical_groups[0],
    side: meta.side,
    meshName: meta.mesh_name,
    focusCamera: false,
  });

  reportToAndroid('onMeshTapped', {
    meshName: meta.mesh_name,
    side: meta.side,
    canonicalGroups: meta.canonical_groups,
    parentGroups: meta.parent_groups,
    backendMuscleSlugs: meta.backend_muscle_slugs,
    subMuscleLabel: meta.sub_muscle_label,
    views: meta.views,
  });
}

renderer.domElement.addEventListener('pointerdown', (e) => {
  pointerStart = { x: e.clientX, y: e.clientY };
});

renderer.domElement.addEventListener('pointermove', (e) => {
  if (e.pointerType === 'mouse' && meshList.length) {
    const rect = renderer.domElement.getBoundingClientRect();
    pointerNDC.x = ((e.clientX - rect.left) / rect.width) * 2 - 1;
    pointerNDC.y = -((e.clientY - rect.top) / rect.height) * 2 + 1;
    raycaster.setFromCamera(pointerNDC, camera);
    const hits = raycaster.intersectObjects(meshList, false);
    const nextHover = hits.length ? (hits[0].object.userData.canonicalMeshName || hits[0].object.name) : null;
    if (nextHover !== hoveredMeshName) {
      hoveredMeshName = nextHover;
      applyMaterials();
    }
  }
});

renderer.domElement.addEventListener('pointerup', (e) => {
  if (!pointerStart) return;
  const dx = e.clientX - pointerStart.x;
  const dy = e.clientY - pointerStart.y;
  pointerStart = null;
  if (Math.hypot(dx, dy) < 10) {
    handleTapPick(e.clientX, e.clientY);
  }
});

window.addEventListener('resize', syncRendererSize);

async function init() {
  try {
    const resp = await fetch(MANIFEST_URL);
    if (!resp.ok) throw new Error(`Failed to fetch manifest: HTTP ${resp.status}`);
    manifest = await resp.json();
    for (const m of manifest.meshes) {
      meshMetaByName.set(m.mesh_name, m);
      sanitizedToCanonical.set(THREE.PropertyBinding.sanitizeNodeName(m.mesh_name), m.mesh_name);
    }

    const dracoLoader = new DRACOLoader();
    dracoLoader.setDecoderPath('./vendor/draco/');
    const gltfLoader = new GLTFLoader();
    gltfLoader.setDRACOLoader(dracoLoader);

    gltfLoader.load(
      MODEL_URL,
      (gltf) => {
        const root = gltf.scene;
        root.traverse((obj) => {
          if (obj.isMesh) {
            let rawNodeName = null;
            const assoc = gltf.parser?.associations?.get(obj);
            if (assoc && assoc.nodes !== undefined) {
              rawNodeName = gltf.parser.json.nodes[assoc.nodes]?.name || null;
            } else if (obj.parent) {
              const parentAssoc = gltf.parser?.associations?.get(obj.parent);
              if (parentAssoc && parentAssoc.nodes !== undefined) {
                rawNodeName = gltf.parser.json.nodes[parentAssoc.nodes]?.name || null;
              }
            }
            const canonicalName =
              (rawNodeName && meshMetaByName.has(rawNodeName) ? rawNodeName : null) ||
              sanitizedToCanonical.get(obj.name) ||
              obj.name;
            obj.userData.canonicalMeshName = canonicalName;
            meshByName.set(canonicalName, obj);
            meshList.push(obj);
            muscleStateByName.set(canonicalName, 'not_recently_trained');
          }
        });

        // Normalize floor & center around origin horizontally
        const box = new THREE.Box3().setFromObject(root);
        const size = box.getSize(new THREE.Vector3());
        const center = box.getCenter(new THREE.Vector3());
        root.position.x -= center.x;
        root.position.z -= center.z;
        root.position.y -= box.min.y;
        scene.add(root);

        centerPoint = new THREE.Vector3(0, size.y * 0.5, 0);
        const fovRad = THREE.MathUtils.degToRad(camera.fov);
        defaultCamDist = (size.y * 0.52) / Math.tan(fovRad / 2);

        syncRendererSize();
        applyMaterials();
        setCameraView('front', true);
        loadingOverlay.classList.add('hidden');

        reportToAndroid('onModelReady', {
          meshCount: meshList.length,
          manifestMeshCount: manifest.meshes.length,
          views: ['front', 'back'],
        });
      },
      (progress) => {
        if (progress && progress.total > 0) {
          const pct = Math.min(100, Math.round((progress.loaded / progress.total) * 100));
          loadingText.textContent = `Loading 3D Muscular Model (${pct}%)...`;
        }
      },
      (err) => {
        showError(`GLB load error: ${err?.message || err}`);
      }
    );
  } catch (err) {
    showError(`Viewer init failed: ${err?.message || err}`);
  }
}

function animate(now) {
  requestAnimationFrame(animate);
  syncRendererSize();
  if (cameraAnim) {
    const rawT = Math.min(1, (now - cameraAnim.startTime) / cameraAnim.durationMs);
    const t = 1 - Math.pow(1 - rawT, 3);
    camera.position.lerpVectors(cameraAnim.startPos, cameraAnim.endPos, t);
    controls.target.lerpVectors(cameraAnim.startTarget, cameraAnim.endTarget, t);
    if (rawT >= 1) {
      cameraAnim = null;
    }
  }
  controls.update();
  renderer.render(scene, camera);
}

window.AnatomyViewer = {
  setCameraView,
  setTheme,
  select,
  clearSelection,
  applyMuscleStates,
  getDebugState: () => ({
    meshCount: meshList.length,
    currentView,
    selectedCount: activeSelection.selectedNames.size,
    selectedMeshes: Array.from(activeSelection.selectedNames).sort(),
    activeSelection: {
      groupSlug: activeSelection.groupSlug,
      side: activeSelection.side,
      meshName: activeSelection.meshName,
    },
  }),
};

requestAnimationFrame(animate);
init();
