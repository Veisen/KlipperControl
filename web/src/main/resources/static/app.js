(() => {
  'use strict';

  const MATERIAL_PRESETS = [
    ['PLA', 210],
    ['PETG', 240],
    ['ABS', 255],
    ['ASA', 255],
    ['TPU', 220],
    ['PC', 275],
    ['PA-CF', 275]
  ];

  const FILAMENT_PALETTE = [
    '#212121', '#F5F5F5', '#9E9E9E', '#E53935', '#FB8C00',
    '#FDD835', '#43A047', '#1E88E5', '#8E24AA', '#6D4C41'
  ];

  function defaultTempForMaterial(mat) {
    const m = String(mat || '').toUpperCase();
    if (m.includes('PC') || m.includes('PA') || m.includes('NYLON')) return 275;
    if (m.includes('ABS') || m.includes('ASA')) return 255;
    if (m.includes('HIPS')) return 245;
    if (m.includes('PETG') || m.includes('PP')) return 240;
    if (m.includes('TPU') || m.includes('TPE')) return 220;
    if (m.includes('PLA+')) return 215;
    return 210;
  }

  function resolveHeadFilament(tool, idx) {
    const slot = (appState.filaments || [])[idx] || {};
    const mat = (tool && tool.filamentMaterial) || slot.material || 'PLA';
    const colorCss = (tool && tool.filamentColorCss) || slot.colorCss || FILAMENT_PALETTE[idx % FILAMENT_PALETTE.length];
    let temp = Number(slot.temp || 210);
    if (tool && tool.filamentOfficial && tool.filamentTemp != null) {
      temp = Number(tool.filamentTemp);
    } else if (tool && tool.filamentMaterial) {
      if (!slot.material || slot.material.toUpperCase() !== mat.toUpperCase()) {
        temp = Number(tool.filamentTemp != null ? tool.filamentTemp : defaultTempForMaterial(mat));
      } else if (!slot.temp && tool.filamentTemp != null) {
        temp = Number(tool.filamentTemp);
      }
    }
    return {
      material: mat,
      subType: (tool && tool.filamentSubType) || '',
      vendor: (tool && tool.filamentVendor) || '',
      colorCss,
      temp,
      loaded: tool ? tool.filamentLoaded : null,
      official: !!(tool && tool.filamentOfficial),
      editable: tool ? (tool.filamentEditable !== false) : true
    };
  }

  function loadDownloadedSet() {
    try {
      const raw = localStorage.getItem('kc_downloaded_files');
      const arr = raw ? JSON.parse(raw) : [];
      return new Set(Array.isArray(arr) ? arr : []);
    } catch {
      return new Set();
    }
  }

  function saveDownloadedSet(set) {
    try {
      localStorage.setItem('kc_downloaded_files', JSON.stringify([...set]));
    } catch {}
  }

  const ALL_DASHBOARD_CARD_IDS = [
    'camera',
    'print_status',
    'heads_bed',
    'power',
    'temp_chart',
    'tuning',
    'sensors',
    'quick_actions',
    'console'
  ];
  const WEB_DASHBOARD_CARD_IDS = new Set([
    'camera',
    'print_status',
    'heads_bed',
    'power',
    'temp_chart',
    'tuning',
    'sensors',
    'quick_actions'
  ]);

  function defaultDashboardCards() {
    return ALL_DASHBOARD_CARD_IDS.map(id => ({ id, enabled: true }));
  }

  function normalizeDashboardCards(raw) {
    const valid = new Set(ALL_DASHBOARD_CARD_IDS);
    const seen = new Set();
    const out = [];
    if (Array.isArray(raw)) {
      for (const item of raw) {
        const id = item && typeof item.id === 'string' ? item.id.trim() : '';
        if (valid.has(id) && !seen.has(id)) {
          seen.add(id);
          out.push({ id, enabled: item.enabled !== false });
        }
      }
    }
    for (const id of ALL_DASHBOARD_CARD_IDS) {
      if (!seen.has(id)) {
        seen.add(id);
        out.push({ id, enabled: true });
      }
    }
    return out;
  }

  function dashboardCardLabel(id, s) {
    switch (id) {
      case 'camera': return s.cardCamera || s.cameraTitle;
      case 'print_status': return s.cardPrintStatus || 'Print progress';
      case 'heads_bed': return s.cardHeadsBed || 'Print heads & Bed';
      case 'power': return s.cardPower || s.powerTitle;
      case 'temp_chart': return s.cardTempChart || s.tempsTitle;
      case 'tuning': return s.cardTuning || s.tuningTitle;
      case 'sensors': return s.cardSensors || s.sensorsTitle;
      case 'quick_actions': return s.cardQuickActions || 'Quick actions';
      case 'console': return s.cardConsole || s.tabConsole;
      default: return id;
    }
  }

  function defaultSlicerSettings() {
    return {
      layerHeight: 0.2,
      firstLayerHeight: 0.25,
      lineWidth: 0.42,
      outerWallLineWidth: 0.42,
      wallGenerator: 'classic',
      seamPosition: 'aligned',
      ironingType: 'no ironing',
      elephantFootComp: 0.15,
      perimeters: 2,
      topSolidLayers: 4,
      bottomSolidLayers: 4,
      wallSequence: 'inner wall/outer wall',
      fillDensity: 0.15,
      fillPattern: 'gyroid',
      printSpeed: 180,
      outerWallSpeedRatio: 0.78,
      travelSpeed: 350,
      firstLayerSpeed: 50,
      retractLength: 0.8,
      retractSpeed: 45,
      zHop: 0.4,
      supportEnabled: false,
      supportType: 'normal',
      supportAngle: 45,
      supportOnBuildPlateOnly: false,
      supportInterfaceTopLayers: 2,
      brimWidth: 0,
      brimType: 'auto',
      skirtLoops: 1,
      wipeTowerEnabled: true,
      wipeTowerWidth: 50,
      flushMultiplier: 1.0,
      labelObjects: true,
      primarySlotIndex: 0,
      useAceChangeToolMacro: false,
      startGcodeTemplate: '',
      endGcodeTemplate: '',
      changeFilamentGcode: '',
      processProfileName: '',
      machineProfileName: ''
    };
  }

  function defaultSlicerState() {
    return {
      initialized: false,
      loading: false,
      loadError: '',
      status: null,
      snapshot: {
        printerName: 'Klipper',
        bedMinX: 0, bedMinY: 0, bedMaxX: 270, bedMaxY: 270,
        bedWidth: 270, bedDepth: 270, maxPrintHeight: 270,
        nozzleDiameter: 0.4, feedMode: 'SINGLE_EXTRUDER', hasChangeToolMacro: false
      },
      slots: [],
      multiExtruderActive: false,
      useAceChangeToolMacro: false,
      primarySlotIndex: 0,
      presets: [],
      selectedPresetId: '',
      activeCategory: 'quality',
      viewportMode: 'model', // 'model' | 'gcode'
      gcodeViewMode: '3D',
      gcodeData: null,
      gcodeLoading: false,
      gcodeError: '',
      gcodeLayerIdx: 0,
      gcodeShowTravel: false,
      gcodeShowGhost: true,
      gcodeColorByZ: false,
      gcodeZoom: 1,
      gcodePanX: 0,
      gcodePanY: 0,
      gcodeYaw: -0.65,
      gcodePitch: 0.68,
      gcodeZoom3d: 1.0,
      settings: defaultSlicerSettings(),
      machineProfile: null,
      processProfile: null,
      filamentProfiles: {},
      file: null,
      fileName: 'calibration_cube_20mm.stl',
      useCalibrationCube: true,
      model3d: null,
      scale: 1.0,
      rotationZDeg: 0,
      mirrorX: false,
      offsetX: 0,
      offsetY: 0,
      copies: 1,
      centerOnBed: true,
      outputName: 'calibration_cube_20mm.gcode',
      yaw: -0.65,
      pitch: 0.65,
      zoom: 1.0,
      wireframe: false,
      slicing: false,
      sliceResult: null,
      sliceError: ''
    };
  }

  const appState = {
    tab: 'printer',
    config: { profiles: [], activeProfileId: '', language: 'auto', snapshotIntervalMs: 600, autoSwitchLanCf: true, mqtt: {}, dashboardCards: defaultDashboardCards() },
    customLanguages: [],
    theme: { presetId: 'default', layoutDensity: 'comfortable', navStyle: 'rail', fontFamily: 'default', vars: {}, customCss: '' },
    plugins: [],
    activeProfile: null,
    printer: {
      connected: false,
      bedTemp: 0,
      bedTarget: 0,
      printState: 'standby',
      filename: '',
      progress: 0,
      printDurationSec: 0,
      estimatedTimeSec: 0,
      filamentUsedMm: 0,
      currentLayer: 0,
      totalLayers: 0,
      zOffset: 0,
      speedFactor: 100,
      extrudeFactor: 100,
      liveVelocity: 0,
      liveExtruderVelocity: 0,
      requestedSpeed: 0,
      maxVelocity: 0,
      maxAccel: 0,
      minCruiseRatio: null,
      maxAccelToDecel: null,
      squareCornerVelocity: 0,
      pressureAdvance: 0,
      smoothTime: 0.04,
      hasFirmwareRetraction: false,
      retractLength: 0,
      retractSpeed: 0,
      unretractExtraLength: 0,
      unretractSpeed: 0,
      toolheadZ: null,
      currentObject: null,
      activeExtruder: 'extruder',
      toolheads: [{ index: 0, objectName: 'extruder', label: 'T0', temp: 0, target: 0 }],
      fans: [],
      lights: [],
      sensors: [],
      webcams: [],
      macros: [],
      macroInfos: [],
      gcodeHelp: {},
      hasBedMesh: false,
      bedMesh: { activeProfile: '', meshMinX: 0, meshMinY: 0, meshMaxX: 0, meshMaxY: 0, minZ: 0, maxZ: 0, variance: 0, profiles: [], probedMatrix: [] },
      hasProbe: false,
      hasInputShaper: false,
      shaperTypeX: '',
      shaperFreqX: 0,
      shaperTypeY: '',
      shaperFreqY: 0,
      moonrakerPowerDevices: [],
      jobQueueState: 'ready',
      jobQueue: [],
      spoolmanConnected: false,
      spoolmanActiveId: null,
      spoolmanSpools: [],
      announcements: [],
      consoleLog: [],
      tempHistory: [],
      excludeObjects: [],
      excludedObjectNames: []
    },
    power: { configured: false, online: false, isOn: false, powerW: 0, voltageV: 0, currentA: 0, totalKwh: 0 },
    autoPowerOff: false,
    filaments: [],
    energySettings: { pricePerKwh: 6, estimatedAvgWatts: 150, currency: 'Kč', maxWattsAlert: 0 },
    // Camera UI state
    camIndex: null,
    camMode: null, // 'WEBRTC' | 'HLS' | 'RTSP' | 'VIDEO' | 'MJPEG' | 'SNAPSHOT' | 'REMOTE_SCREEN'
    camAutoFallback: null,
    camRunning: true,
    camStatus: '',
    sysModalTimer: null,
    // Files state
    filesRoot: 'gcodes',
    filesDir: '',
    filesItems: [],
    filesLoading: false,
    filesError: '',
    filesSearch: '',
    filesSort: 'date', // 'date' | 'name_asc' | 'name_desc' | 'size_desc' | 'size_asc'
    filesTypeFilter: 'ALL', // 'ALL' | 'GCODE' | 'CONFIG' | 'VIDEO' | 'LOG' | 'DOWNLOADED'
    filesHideBackups: true,
    filesSelectionMode: false,
    filesSelected: new Set(),
    filesDownloaded: loadDownloadedSet(),
    // Control state
    jogStep: 10,
    extrudeDist: 10,
    // Console state
    cmdHistory: [],
    cmdHistoryIdx: -1,
    consoleHideTemps: false,
    showHiddenMacros: false,
    // History state
    historyData: null,
    historyLoading: false,
    // Extended FW tab state
    fwPage: 'firmware-config',
    // Settings profile draft
    editingProfileId: null,
    // Active WebRTC / HLS / WS camera connection
    rtcPc: null,
    rtcWs: null,
    hlsInstance: null,
    janusCleanup: null,
    rtcFailCount: 0,
    rtcSessionSeq: 0,
    rtcReconnectTimer: null,
    snapshotTimer: null,
    activeCamKey: '',
    camModalOpen: false,
    gcodeModalRefresh: null,
    draggingSflInput: false,
    slicer: defaultSlicerState()
  };

  function S() {
    return window.resolveWebStrings(appState.config.language);
  }

  function esc(str) {
    return String(str ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#39;');
  }

  function formatDuration(sec) {
    const total = Math.max(0, Math.floor(sec || 0));
    const h = Math.floor(total / 3600);
    const m = Math.floor((total % 3600) / 60);
    const s = total % 60;
    if (h > 0) return `${h}h ${m}m`;
    if (m > 0) return `${m}m ${s}s`;
    return `${s}s`;
  }

  function formatBytes(bytes) {
    if (!bytes) return '0 B';
    if (bytes < 1024) return `${bytes} B`;
    if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
    return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
  }

  function toast(title, message = '', level = 'info') {
    const stack = document.getElementById('toastStack');
    if (!stack) return;
    const el = document.createElement('div');
    el.className = `toast ${level}`;
    el.innerHTML = `<strong>${esc(title)}</strong>${message ? `<div class="subtext" style="margin-top:3px">${esc(message)}</div>` : ''}`;
    stack.appendChild(el);
    setTimeout(() => el.remove(), 4500);
  }

  async function apiJson(url, opts = {}) {
    const res = await fetch(url, {
      headers: opts.body && !(opts.body instanceof FormData) ? { 'Content-Type': 'application/json' } : undefined,
      ...opts
    });
    const text = await res.text();
    let data = {};
    try { data = text ? JSON.parse(text) : {}; } catch { data = { raw: text }; }
    if (!res.ok) throw new Error(data.error || `HTTP ${res.status}`);
    return data;
  }

  async function sendCmd(action, payload = {}) {
    try {
      await apiJson('/api/printer/command', {
        method: 'POST',
        body: JSON.stringify({ action, ...payload })
      });
    } catch (e) {
      toast(S().commandError || 'Command error', e.message, 'error');
    }
  }

  const WEB_THEME_PRESETS = {
    default: {
      name: 'KlipperControl Dark',
      vars: {
        '--bg': '#0b0f17', '--surface': '#131926', '--surface-2': '#1b2335', '--surface-3': '#243049',
        '--border': '#28354d', '--text': '#f1f5f9', '--text-dim': '#94a3b8',
        '--primary': '#60a5fa', '--primary-solid': '#2563eb',
        '--success': '#34d399', '--warning': '#fbbf24', '--danger': '#f87171',
        '--canvas-bg': '#0a0e16', '--radius': '14px', '--radius-sm': '10px'
      }
    },
    midnight: {
      name: 'OLED Midnight',
      vars: {
        '--bg': '#000000', '--surface': '#090b10', '--surface-2': '#111622', '--surface-3': '#1a2234',
        '--border': '#1f293d', '--text': '#f8fafc', '--text-dim': '#94a3b8',
        '--primary': '#38bdf8', '--primary-solid': '#0284c7',
        '--success': '#4ade80', '--warning': '#facc15', '--danger': '#fb7185',
        '--canvas-bg': '#030509', '--radius': '12px', '--radius-sm': '8px'
      }
    },
    slate: {
      name: 'Industrial Slate',
      vars: {
        '--bg': '#121417', '--surface': '#1a1d22', '--surface-2': '#23272f', '--surface-3': '#2e3440',
        '--border': '#373e4c', '--text': '#eceff4', '--text-dim': '#9aa4b2',
        '--primary': '#22d3ee', '--primary-solid': '#0891b2',
        '--success': '#34d399', '--warning': '#fbbf24', '--danger': '#f87171',
        '--canvas-bg': '#101215', '--radius': '10px', '--radius-sm': '7px'
      }
    },
    amber: {
      name: 'Amber Forge',
      vars: {
        '--bg': '#12100e', '--surface': '#1c1815', '--surface-2': '#27211d', '--surface-3': '#342b25',
        '--border': '#44382f', '--text': '#fafaf9', '--text-dim': '#a8a29e',
        '--primary': '#fb923c', '--primary-solid': '#ea580c',
        '--success': '#4ade80', '--warning': '#fbbf24', '--danger': '#f87171',
        '--canvas-bg': '#0e0c0a', '--radius': '12px', '--radius-sm': '8px'
      }
    },
    emerald: {
      name: 'Emerald Lab',
      vars: {
        '--bg': '#08120e', '--surface': '#0f1f19', '--surface-2': '#162d24', '--surface-3': '#1f3d31',
        '--border': '#254a3b', '--text': '#ecfdf5', '--text-dim': '#86efac',
        '--primary': '#34d399', '--primary-solid': '#059669',
        '--success': '#4ade80', '--warning': '#fbbf24', '--danger': '#fb7185',
        '--canvas-bg': '#060e0b', '--radius': '16px', '--radius-sm': '11px'
      }
    },
    daylight: {
      name: 'Daylight Light',
      vars: {
        '--bg': '#f1f5f9', '--surface': '#ffffff', '--surface-2': '#e2e8f0', '--surface-3': '#cbd5e1',
        '--border': '#cbd5e1', '--text': '#0f172a', '--text-dim': '#475569',
        '--primary': '#2563eb', '--primary-solid': '#1d4ed8',
        '--success': '#16a34a', '--warning': '#d97706', '--danger': '#dc2626',
        '--canvas-bg': '#f8fafc', '--radius': '14px', '--radius-sm': '10px'
      }
    }
  };

  function hexToRgba(hex, alpha) {
    const clean = String(hex || '').replace('#', '').trim();
    if (!/^[0-9a-fA-F]{6}$/.test(clean)) return null;
    const r = parseInt(clean.slice(0, 2), 16);
    const g = parseInt(clean.slice(2, 4), 16);
    const b = parseInt(clean.slice(4, 6), 16);
    return `rgba(${r}, ${g}, ${b}, ${alpha})`;
  }

  function applyWebTheme(theme) {
    const t = theme || { presetId: 'default', layoutDensity: 'comfortable', navStyle: 'rail', fontFamily: 'default', vars: {}, customCss: '' };
    const preset = WEB_THEME_PRESETS[t.presetId] || WEB_THEME_PRESETS.default;
    const mergedVars = Object.assign({}, WEB_THEME_PRESETS.default.vars, preset.vars, t.vars || {});
    const rootStyle = document.documentElement.style;
    Object.entries(mergedVars).forEach(([k, v]) => {
      if (k.startsWith('--') && v) rootStyle.setProperty(k, String(v));
    });
    const pBg = hexToRgba(mergedVars['--primary'], 0.16);
    const sBg = hexToRgba(mergedVars['--success'], 0.16);
    const wBg = hexToRgba(mergedVars['--warning'], 0.16);
    const dBg = hexToRgba(mergedVars['--danger'], 0.16);
    if (pBg) rootStyle.setProperty('--primary-bg', pBg);
    if (sBg) rootStyle.setProperty('--success-bg', sBg);
    if (wBg) rootStyle.setProperty('--warning-bg', wBg);
    if (dBg) rootStyle.setProperty('--danger-bg', dBg);

    const fontMap = {
      default: 'Inter, -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
      mono: 'ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, "Liberation Mono", monospace',
      rounded: '"Nunito", "Quicksand", "Segoe UI", system-ui, sans-serif'
    };
    rootStyle.setProperty('--font-family', fontMap[t.fontFamily] || fontMap.default);

    document.body.dataset.density = t.layoutDensity || 'comfortable';
    document.body.dataset.nav = t.navStyle || 'rail';
    const metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme && mergedVars['--bg']) metaTheme.setAttribute('content', mergedVars['--bg']);

    let customStyleEl = document.getElementById('kcCustomThemeCss');
    if (!customStyleEl) {
      customStyleEl = document.createElement('style');
      customStyleEl.id = 'kcCustomThemeCss';
      document.head.appendChild(customStyleEl);
    }
    customStyleEl.textContent = t.customCss || '';
  }

  function applyBootstrap(data) {
    if (data.config) {
      appState.config = data.config;
      appState.config.dashboardCards = normalizeDashboardCards(data.config.dashboardCards);
    }
    if (Array.isArray(data.customLanguages)) {
      appState.customLanguages = data.customLanguages;
      if (window.setCustomLanguagePacks) window.setCustomLanguagePacks(data.customLanguages);
    }
    if (data.theme) {
      appState.theme = data.theme;
      applyWebTheme(appState.theme);
    }
    if (Array.isArray(data.plugins)) {
      appState.plugins = data.plugins;
      syncWebPlugins();
    }
    appState.activeProfile = data.activeProfile || null;
    if (data.printer) appState.printer = data.printer;
    if (data.power) appState.power = data.power;
    if (typeof data.autoPowerOff === 'boolean') appState.autoPowerOff = data.autoPowerOff;
    if (data.filaments) appState.filaments = data.filaments;
    if (data.energySettings) appState.energySettings = data.energySettings;
  }

  // ---- Plugin API (window.KlipperControlAPI) ----
  const pluginRegistry = {
    cards: [],
    tabs: [],
    listeners: new Set(),
    loadedAssets: new Set()
  };

  function notifyPluginListeners() {
    pluginRegistry.listeners.forEach(fn => {
      try { fn(appState.printer, appState.power); } catch (err) { console.error('Plugin listener error:', err); }
    });
  }

  function unregisterPluginRuntime(pluginId) {
    const pid = String(pluginId || '').trim();
    if (!pid) return;
    pluginRegistry.cards = pluginRegistry.cards.filter(c => c.pluginId !== pid);
    pluginRegistry.tabs = pluginRegistry.tabs.filter(t => t.pluginId !== pid);
    const cssEl = document.querySelector(`link[data-plugin-css="${pid}"]`);
    if (cssEl) cssEl.remove();
    const jsEl = document.querySelector(`script[data-plugin-js="${pid}"]`);
    if (jsEl) jsEl.remove();
    pluginRegistry.loadedAssets.delete(`css:${pid}`);
    pluginRegistry.loadedAssets.delete(`js:${pid}`);
  }

  window.KlipperControlAPI = {
    version: '1.0',
    getState: () => appState.printer,
    getPower: () => appState.power,
    getConfig: () => appState.config,
    getStrings: () => S(),
    getLanguage: () => appState.config.language,
    getPlugins: () => appState.plugins || [],
    subscribe: (listener) => {
      if (typeof listener === 'function') pluginRegistry.listeners.add(listener);
      return () => pluginRegistry.listeners.delete(listener);
    },
    sendGcode: (script) => sendCmd('gcode', { script }),
    command: (action, payload = {}) => sendCmd(action, payload),
    moonrakerGet: (path) => apiJson(`/api/moonraker/proxy?path=${encodeURIComponent(path)}`),
    moonrakerPost: (path, body = {}) => apiJson('/api/moonraker/proxy', { method: 'POST', body: JSON.stringify({ path, body }) }),
    toast: (title, message = '', type = 'info') => toast(title, message, type),
    registerDashboardCard: (card) => {
      if (!card || !card.id || typeof card.render !== 'function') return;
      const entry = {
        pluginId: String(card.pluginId || card.id),
        id: String(card.id),
        title: String(card.title || card.id),
        render: card.render,
        onUpdate: typeof card.onUpdate === 'function' ? card.onUpdate : null
      };
      pluginRegistry.cards = pluginRegistry.cards.filter(c => !(c.pluginId === entry.pluginId && c.id === entry.id));
      pluginRegistry.cards.push(entry);
      if (appState.tab === 'printer') renderPrinterTab(false);
    },
    registerTab: (tab) => {
      if (!tab || !tab.id || typeof tab.render !== 'function') return;
      const entry = {
        pluginId: String(tab.pluginId || tab.id),
        id: String(tab.id),
        label: String(tab.label || tab.id),
        icon: typeof tab.icon === 'string' && tab.icon.trim() ? tab.icon : '<polygon points="12 2 15 8.5 22 9.3 17 14 18.2 21 12 17.7 5.8 21 7 14 2 9.3 9 8.5 12 2"/>',
        render: tab.render
      };
      pluginRegistry.tabs = pluginRegistry.tabs.filter(t => !(t.pluginId === entry.pluginId && t.id === entry.id));
      pluginRegistry.tabs.push(entry);
      renderChrome();
    },
    unregisterPlugin: (pluginId) => {
      unregisterPluginRuntime(pluginId);
      renderChrome();
      if (appState.tab === 'printer') renderPrinterTab(false);
    }
  };

  function syncWebPlugins() {
    const plugins = appState.plugins || [];
    const enabledMap = new Map(plugins.filter(p => p.enabled).map(p => [p.id, p]));

    document.querySelectorAll('link[data-plugin-css]').forEach(el => {
      const pid = el.getAttribute('data-plugin-css');
      const p = enabledMap.get(pid);
      if (!p || !p.hasCss) unregisterPluginRuntime(pid);
    });
    document.querySelectorAll('script[data-plugin-js]').forEach(el => {
      const pid = el.getAttribute('data-plugin-js');
      const p = enabledMap.get(pid);
      if (!p || !p.hasJs) unregisterPluginRuntime(pid);
    });
    [...new Set([...pluginRegistry.cards.map(c => c.pluginId), ...pluginRegistry.tabs.map(t => t.pluginId)])].forEach(pid => {
      if (!enabledMap.has(pid)) unregisterPluginRuntime(pid);
    });

    plugins.filter(p => p.enabled).forEach(p => {
      if (p.hasCss && !pluginRegistry.loadedAssets.has(`css:${p.id}`)) {
        const link = document.createElement('link');
        link.rel = 'stylesheet';
        link.href = `/plugins/${encodeURIComponent(p.id)}/style.css?v=${encodeURIComponent(p.version || '1')}&t=${Date.now()}`;
        link.setAttribute('data-plugin-css', p.id);
        document.head.appendChild(link);
        pluginRegistry.loadedAssets.add(`css:${p.id}`);
      }
      if (p.hasJs && !pluginRegistry.loadedAssets.has(`js:${p.id}`)) {
        const script = document.createElement('script');
        script.src = `/plugins/${encodeURIComponent(p.id)}/index.js?v=${encodeURIComponent(p.version || '1')}&t=${Date.now()}`;
        script.setAttribute('data-plugin-js', p.id);
        script.onerror = () => toast(S().pluginLoadError || 'Plugin load error', p.name || p.id, 'error');
        document.body.appendChild(script);
        pluginRegistry.loadedAssets.add(`js:${p.id}`);
      }
    });
  }

  // ---- Modals ----
  function openModal(html, wide = false) {
    const backdrop = document.getElementById('modalBackdrop');
    const box = document.getElementById('modalBox');
    box.className = wide ? 'modal-box modal-wide' : 'modal-box';
    box.innerHTML = html;
    backdrop.classList.remove('hidden');
  }

  function closeModal() {
    const wasCamModal = appState.camModalOpen;
    appState.camModalOpen = false;
    appState.gcodeModalRefresh = null;
    if (appState.sysModalTimer) {
      clearInterval(appState.sysModalTimer);
      appState.sysModalTimer = null;
    }
    document.getElementById('modalBackdrop').classList.add('hidden');
    document.getElementById('modalBox').innerHTML = '';
    applyWebTheme(appState.theme);
    if (wasCamModal) {
      stopCameraMedia(true);
      if (appState.tab === 'printer') renderPrinterTab(false);
    }
  }

  document.getElementById('modalBackdrop').addEventListener('click', (e) => {
    if (e.target.id === 'modalBackdrop') closeModal();
  });

  // ---- Topbar & Navigation ----
  function renderChrome() {
    const s = S();
    const p = appState.printer;
    const prof = appState.activeProfile;

    document.getElementById('connDot').className = `status-dot ${p.connected ? 'online' : 'offline'}`;
    const pill = document.getElementById('connStatusPill');
    pill.textContent = p.connected ? s.online : s.offline;
    pill.className = `chip ${p.connected ? 'chip-success' : 'chip-danger'}`;

    const sel = document.getElementById('profileSelect');
    const profiles = appState.config.profiles || [];
    if (profiles.length === 0) {
      sel.innerHTML = `<option value="">${esc(s.noProfile)}</option>`;
    } else {
      sel.innerHTML = profiles.map(pr =>
        `<option value="${esc(pr.id)}" ${pr.id === (prof?.id || appState.config.activeProfileId) ? 'selected' : ''}>${esc(pr.name)}</option>`
      ).join('');
    }

    const modeBtn = document.getElementById('btnModeToggle');
    if (prof && prof.remote_url) {
      modeBtn.classList.remove('hidden');
      modeBtn.textContent = prof.use_remote ? 'CF' : 'LAN';
      modeBtn.className = `chip ${prof.use_remote ? 'active' : ''}`;
    } else {
      modeBtn.classList.add('hidden');
    }

    document.getElementById('btnFleet').textContent = `${s.fleet} (${profiles.length})`;

    // Nav items
    const items = [
      { id: 'printer', label: s.tabPrinter, icon: '<path d="M3 10.5L12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/>' },
      { id: 'files', label: s.tabFiles, icon: '<path d="M4 6h16M4 12h16M4 18h10"/>' },
      { id: 'slicer', label: s.tabSlicer || 'Slicer', icon: '<path d="M12 2L2 7l10 5 10-5-10-5z"/><path d="M2 17l10 5 10-5"/><path d="M2 12l10 5 10-5"/>' },
      { id: 'control', label: s.tabControl, icon: '<circle cx="12" cy="12" r="3"/><path d="M12 2v3m0 14v3M2 12h3m14 0h3M4.9 4.9l2.1 2.1m9.9 9.9l2.1 2.1m0-14.1l-2.1 2.1M7 17l-2.1 2.1"/>' },
      { id: 'console', label: s.tabConsole, icon: '<polyline points="4 17 10 11 4 5"/><line x1="12" y1="19" x2="20" y2="19"/>' },
      { id: 'heads', label: s.tabHeads, icon: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M8 4v16M16 4v16"/>' },
      ...(p.hasExtendedFw ? [{ id: 'fw', label: s.tabFw, icon: '<rect x="2" y="4" width="20" height="14" rx="2"/><path d="M8 21h8M12 18v3"/>' }] : []),
      { id: 'history', label: s.tabHistory, icon: '<circle cx="12" cy="12" r="9"/><polyline points="12 7 12 12 15 15"/>' },
      ...pluginRegistry.tabs.map(pt => ({ id: `plugin:${pt.id}`, label: pt.label, icon: pt.icon })),
      { id: 'settings', label: s.tabSettings, icon: '<path d="M12 15.5A3.5 3.5 0 1 0 12 8.5a3.5 3.5 0 0 0 0 7z"/><path d="M19.4 15a1.6 1.6 0 0 0 .3 1.8l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.6 1.6 0 0 0-1.8-.3 1.6 1.6 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.6 1.6 0 0 0-1-1.5 1.6 1.6 0 0 0-1.8.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.6 1.6 0 0 0 .3-1.8 1.6 1.6 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.6 1.6 0 0 0 1.5-1 1.6 1.6 0 0 0-.3-1.8l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.6 1.6 0 0 0 1.8.3h.1a1.6 1.6 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.6 1.6 0 0 0 1 1.5 1.6 1.6 0 0 0 1.8-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.6 1.6 0 0 0-.3 1.8v.1a1.6 1.6 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.6 1.6 0 0 0-1.5 1z"/>' }
    ];

    if (appState.tab === 'fw' && !p.hasExtendedFw) appState.tab = 'printer';
    if (appState.tab.startsWith('plugin:') && !pluginRegistry.tabs.some(pt => `plugin:${pt.id}` === appState.tab)) {
      appState.tab = 'printer';
    }

    const navHtml = items.map(it => `
      <button class="nav-item ${appState.tab === it.id ? 'active' : ''}" data-tab="${it.id}" type="button">
        <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">${it.icon}</svg>
        <span>${esc(it.label)}</span>
      </button>
    `).join('');

    document.getElementById('navRail').innerHTML = navHtml;
    document.getElementById('bottomNav').innerHTML = navHtml;

    document.querySelectorAll('[data-tab]').forEach(btn => {
      btn.onclick = () => {
        const nextTab = btn.dataset.tab;
        if (nextTab !== appState.tab) {
          stopCameraMedia();
          appState.tab = nextTab;
          renderChrome();
          renderActiveTab();
        }
      };
    });
  }

  // ---- Camera helpers ----
  function getEffectiveCams() {
    const cams = appState.printer.webcams || [];
    if (cams.length > 0) return cams;
    const prof = appState.activeProfile;
    if (prof && prof.cam_url) {
      const mode = prof.cam_mode || 'CAMERA_STREAMER';
      const svc = (mode === 'WHEP' || mode === 'GO2RTC_WS') ? 'webrtc-go2rtc'
        : mode === 'JANUS' ? 'webrtc-janus'
        : mode === 'UV4L' ? 'webrtc-uv4l'
        : 'webrtc-camerastreamer';
      const lower = prof.cam_url.toLowerCase();
      const detectedProtocol = (lower.startsWith('rtsp://') || lower.startsWith('rtsps://')) ? 'RTSP'
        : lower.includes('.m3u8') ? 'HLS'
        : (lower.includes('.mp4') || lower.includes('.webm') || lower.includes('.mkv')) ? 'VIDEO_STREAM'
        : (lower.includes('action=stream') || lower.endsWith('.mjpg') || lower.endsWith('.mjpeg')) ? 'MJPEG'
        : 'WEBRTC';
      return [{
        name: 'Camera',
        streamUrl: prof.cam_url,
        service: svc,
        snapshotUrl: '',
        flipHorizontal: false,
        flipVertical: false,
        rotation: 0,
        targetFps: 15,
        isRemoteScreen: false,
        detectedProtocol,
        isWebRtc: detectedProtocol === 'WEBRTC',
        webrtcMode: mode
      }];
    }
    return [];
  }

  function availableCamModes(cam) {
    if (!cam) return ['SNAPSHOT'];
    if (cam.isRemoteScreen) return ['REMOTE_SCREEN'];
    const proto = cam.detectedProtocol || (cam.isWebRtc ? 'WEBRTC' : 'MJPEG');
    const out = [];
    if (cam.isWebRtc || proto === 'WEBRTC') out.push('WEBRTC');
    if (proto === 'HLS') out.push('HLS');
    if (proto === 'RTSP') out.push('RTSP');
    if (proto === 'VIDEO_STREAM') out.push('VIDEO');
    if (proto !== 'RTSP') out.push('MJPEG');
    out.push('SNAPSHOT');
    return out;
  }

  function camModeLabel(m) {
    switch (m) {
      case 'WEBRTC': return 'WebRTC';
      case 'HLS': return 'HLS';
      case 'RTSP': return 'RTSP';
      case 'VIDEO': return 'Video';
      case 'MJPEG': return 'MJPEG';
      case 'SNAPSHOT': return 'Snapshot';
      case 'REMOTE_SCREEN': return S().remoteScreen || 'Screen';
      default: return m;
    }
  }

  function camTransformStyle(cam) {
    if (!cam) return '';
    const sx = cam.flipHorizontal ? -1 : 1;
    const sy = cam.flipVertical ? -1 : 1;
    const rot = ((Number(cam.rotation) || 0) % 360 + 360) % 360;
    if (sx === 1 && sy === 1 && rot === 0) return '';
    return `transform:scale(${sx},${sy}) rotate(${rot}deg);`;
  }

  function resolveCamSelection() {
    const cams = getEffectiveCams();
    if (cams.length === 0) return { cams, idx: 0, cam: null, mode: 'SNAPSHOT', modes: ['SNAPSHOT'] };
    let idx = appState.camIndex;
    if (idx === null || idx < 0 || idx >= cams.length) {
      const realIdx = cams.findIndex(c => !c.isRemoteScreen);
      idx = realIdx >= 0 ? realIdx : 0;
    }
    const cam = cams[idx];
    const prof = appState.activeProfile;
    const proto = cam.detectedProtocol || (cam.isWebRtc ? 'WEBRTC' : 'MJPEG');
    let defMode;
    if (cam.isRemoteScreen) {
      defMode = 'REMOTE_SCREEN';
    } else if (prof?.use_remote && proto !== 'WEBRTC' && proto !== 'HLS') {
      defMode = 'SNAPSHOT';
    } else if (proto === 'WEBRTC') {
      defMode = 'WEBRTC';
    } else if (proto === 'HLS') {
      defMode = 'HLS';
    } else if (proto === 'RTSP') {
      defMode = 'RTSP';
    } else if (proto === 'VIDEO_STREAM') {
      defMode = 'VIDEO';
    } else if (proto === 'SNAPSHOT' || proto === 'ADAPTIVE_MJPEG') {
      defMode = 'SNAPSHOT';
    } else {
      defMode = 'MJPEG';
    }
    const modes = availableCamModes(cam);
    let mode = appState.camMode || appState.camAutoFallback || defMode;
    if (!modes.includes(mode)) mode = defMode;
    return { cams, idx, cam, mode, modes };
  }

  function stopCameraMedia(clearKey = true) {
    appState.rtcSessionSeq += 1;
    if (appState.snapshotTimer) {
      clearInterval(appState.snapshotTimer);
      appState.snapshotTimer = null;
    }
    if (appState.rtcReconnectTimer) {
      clearTimeout(appState.rtcReconnectTimer);
      appState.rtcReconnectTimer = null;
    }
    if (appState.janusCleanup) {
      try { appState.janusCleanup(); } catch {}
      appState.janusCleanup = null;
    }
    if (appState.rtcWs) {
      const oldWs = appState.rtcWs;
      appState.rtcWs = null;
      try {
        oldWs.onopen = null;
        oldWs.onmessage = null;
        oldWs.onclose = null;
        oldWs.onerror = null;
        oldWs.close();
      } catch {}
    }
    if (appState.hlsInstance) {
      const oldHls = appState.hlsInstance;
      appState.hlsInstance = null;
      try { oldHls.destroy(); } catch {}
    }
    if (appState.rtcPc) {
      const oldPc = appState.rtcPc;
      appState.rtcPc = null;
      try {
        oldPc.ontrack = null;
        oldPc.onicecandidate = null;
        oldPc.oniceconnectionstatechange = null;
        oldPc.onconnectionstatechange = null;
        oldPc.onicegatheringstatechange = null;
        oldPc.close();
      } catch {}
    }
    document.querySelectorAll('#camViewport video, #modalCamViewport video').forEach(v => {
      try { v.srcObject = null; v.removeAttribute('src'); } catch {}
    });
    if (clearKey) {
      appState.activeCamKey = '';
    }
  }

  function triggerCamFallback(nextMode, reason) {
    appState.camAutoFallback = nextMode;
    appState.camStatus = reason;
    appState.activeCamKey = '';
    if (appState.tab === 'printer' && !appState.camModalOpen) {
      const camSlot = document.querySelector('#printerGrid [data-card-id="camera"]');
      if (camSlot) camSlot.dataset.controlsKey = '';
      renderPrinterTab(false);
    } else if (appState.camModalOpen) {
      const vp = document.getElementById('modalCamViewport');
      if (vp) mountCameraViewport(vp, null);
    }
  }

  function loadHlsScript() {
    if (window.Hls) return Promise.resolve(window.Hls);
    if (loadHlsScript._promise) return loadHlsScript._promise;
    loadHlsScript._promise = new Promise((resolve, reject) => {
      const s = document.createElement('script');
      s.src = 'https://cdn.jsdelivr.net/npm/hls.js@1.5.18/dist/hls.min.js';
      s.async = true;
      s.onload = () => (window.Hls ? resolve(window.Hls) : reject(new Error('Hls not loaded')));
      s.onerror = () => reject(new Error('Failed to load hls.js'));
      document.head.appendChild(s);
    });
    return loadHlsScript._promise;
  }

  async function startHlsStream(videoEl, idx, cam, statusEl) {
    stopCameraMedia(false);
    const sessionId = ++appState.rtcSessionSeq;
    const hlsUrl = `/api/cam/hls?index=${idx}`;
    const setStatus = (msg) => {
      if (sessionId !== appState.rtcSessionSeq || !videoEl.isConnected) return;
      appState.camStatus = msg;
      if (statusEl && statusEl.isConnected) statusEl.textContent = msg;
    };
    const fallbackOnErr = (reason) => {
      if (sessionId !== appState.rtcSessionSeq || !videoEl.isConnected) return;
      triggerCamFallback(cam?.detectedProtocol === 'HLS' && cam?.snapshotUrl ? 'SNAPSHOT' : 'MJPEG', reason);
    };

    setStatus('HLS: connecting...');
    if (videoEl.canPlayType('application/vnd.apple.mpegurl')) {
      videoEl.src = hlsUrl;
      videoEl.onplaying = () => setStatus('HLS OK');
      videoEl.onerror = () => fallbackOnErr('HLS error → fallback');
      videoEl.play().catch(() => {});
      return;
    }
    try {
      const Hls = await loadHlsScript();
      if (sessionId !== appState.rtcSessionSeq || !videoEl.isConnected) return;
      if (!Hls || !Hls.isSupported()) {
        fallbackOnErr('HLS unsupported → fallback');
        return;
      }
      const hls = new Hls({ lowLatencyMode: true, enableWorker: true });
      appState.hlsInstance = hls;
      hls.loadSource(hlsUrl);
      hls.attachMedia(videoEl);
      hls.on(Hls.Events.MANIFEST_PARSED, () => {
        if (sessionId !== appState.rtcSessionSeq) return;
        videoEl.play().catch(() => {});
        setStatus('HLS OK');
      });
      hls.on(Hls.Events.ERROR, (_, data) => {
        if (data && data.fatal) {
          fallbackOnErr('HLS error → fallback');
        }
      });
    } catch {
      fallbackOnErr('HLS error → fallback');
    }
  }

  async function startWebRtcStream(videoEl, idx, cam, modeOverride, statusEl) {
    stopCameraMedia(false);
    const sessionId = ++appState.rtcSessionSeq;
    const mode = modeOverride || cam?.webrtcMode || 'CAMERA_STREAMER';
    const useRemote = !!appState.activeProfile?.use_remote;
    const pc = new RTCPeerConnection({
      iceServers: useRemote ? [{ urls: 'stun:stun.l.google.com:19302' }] : [{ urls: 'stun:stun.l.google.com:19302' }]
    });
    appState.rtcPc = pc;

    const isStale = () => sessionId !== appState.rtcSessionSeq || appState.rtcPc !== pc || !videoEl.isConnected;
    const setStatus = (msg) => {
      if (isStale()) return;
      appState.camStatus = msg;
      if (statusEl && statusEl.isConnected) statusEl.textContent = msg;
    };

    let disconnectTimer = null;
    const clearDisconnectTimer = () => {
      if (disconnectTimer) {
        clearTimeout(disconnectTimer);
        disconnectTimer = null;
      }
    };

    const scheduleReconnect = (delayMs, msg) => {
      if (isStale() || !appState.camRunning) return;
      appState.rtcFailCount = (appState.rtcFailCount || 0) + 1;
      if (appState.rtcFailCount >= 2) {
        const fb = useRemote ? 'SNAPSHOT' : 'MJPEG';
        appState.rtcFailCount = 0;
        triggerCamFallback(fb, `${msg} → ${camModeLabel(fb)}`);
        return;
      }
      if (appState.rtcReconnectTimer) return;
      setStatus(msg);
      appState.rtcReconnectTimer = setTimeout(() => {
        appState.rtcReconnectTimer = null;
        if (isStale() || !appState.camRunning) return;
        const container = videoEl.parentElement;
        if (!container || !container.isConnected) return;
        startWebRtcStream(videoEl, idx, cam, mode, statusEl);
      }, delayMs);
    };

    setStatus(S().webrtcConnecting || 'WebRTC: connecting...');

    pc.ontrack = (ev) => {
      if (isStale()) return;
      clearDisconnectTimer();
      appState.rtcFailCount = 0;
      const stream = (ev.streams && ev.streams[0]) ? ev.streams[0] : new MediaStream([ev.track]);
      if (videoEl.srcObject !== stream) {
        videoEl.srcObject = stream;
      }
      videoEl.play().catch(() => {});
      setStatus('WebRTC OK');
    };

    pc.oniceconnectionstatechange = () => {
      if (isStale()) return;
      const st = pc.iceConnectionState;
      if (st === 'connected' || st === 'completed') {
        clearDisconnectTimer();
        appState.rtcFailCount = 0;
        if (appState.rtcReconnectTimer) {
          clearTimeout(appState.rtcReconnectTimer);
          appState.rtcReconnectTimer = null;
        }
        setStatus('WebRTC OK');
      } else if (st === 'disconnected') {
        setStatus(S().webrtcDisconnectedWait || 'WebRTC: disconnected (waiting...)');
        if (!disconnectTimer) {
          disconnectTimer = setTimeout(() => {
            disconnectTimer = null;
            if (!isStale() && pc.iceConnectionState === 'disconnected') {
              scheduleReconnect(500, S().webrtcDisconnected || 'WebRTC: disconnected, reconnecting...');
            }
          }, 2500);
        }
      } else if (st === 'failed' || st === 'closed') {
        clearDisconnectTimer();
        scheduleReconnect(2500, (S().webrtcReconnecting || 'WebRTC: {state} (reconnecting...)').replace('{state}', st));
      } else {
        setStatus(`WebRTC: ${st}`);
      }
    };

    pc.onconnectionstatechange = () => {
      if (isStale()) return;
      const st = pc.connectionState;
      if (st === 'failed') {
        clearDisconnectTimer();
        scheduleReconnect(2500, S().webrtcFailed || 'WebRTC: connection failed (reconnecting...)');
      }
    };

    try {
      if (mode === 'WHEP') {
        pc.addTransceiver('video', { direction: 'recvonly' });
        const offer = await pc.createOffer();
        if (isStale()) return;
        await pc.setLocalDescription(offer);
        await waitIceGathering(pc, useRemote ? 1500 : 500);
        if (isStale()) return;
        const res = await apiJson(`/api/cam/webrtc/whep?index=${idx}`, {
          method: 'POST',
          body: JSON.stringify({ sdp: pc.localDescription.sdp })
        });
        if (isStale()) return;
        if (res.error || !res.sdp) {
          const u = String(cam?.streamUrl || '').toLowerCase();
          if (u.includes('go2rtc') || u.includes(':1984') || u.includes('webrtc.html') || u.includes('stream.html') || u.includes('/api/webrtc')) {
            return startWebRtcStream(videoEl, idx, cam, 'GO2RTC_WS', statusEl);
          }
          throw new Error(res.error || S().webrtcMissingSdp || 'Missing WHEP SDP answer');
        }
        await pc.setRemoteDescription({ type: 'answer', sdp: res.sdp });
      } else if (mode === 'GO2RTC_WS' || mode === 'UV4L') {
        const wsProto = location.protocol === 'https:' ? 'wss:' : 'ws:';
        const ws = new WebSocket(`${wsProto}//${location.host}/api/cam/ws?index=${idx}`);
        appState.rtcWs = ws;
        if (mode === 'GO2RTC_WS') {
          pc.addTransceiver('video', { direction: 'recvonly' });
          pc.onicecandidate = (ev) => {
            if (!isStale() && ev.candidate && ws.readyState === WebSocket.OPEN) {
              ws.send(JSON.stringify({ type: 'webrtc/candidate', value: ev.candidate.candidate }));
            }
          };
          ws.onopen = async () => {
            if (isStale()) return;
            const offer = await pc.createOffer();
            await pc.setLocalDescription(offer);
            if (!isStale() && ws.readyState === WebSocket.OPEN) {
              ws.send(JSON.stringify({ type: 'webrtc/offer', value: offer.sdp }));
            }
          };
          ws.onmessage = async (ev) => {
            if (isStale()) return;
            try {
              const msg = JSON.parse(ev.data);
              if (msg.type === 'webrtc/answer' && msg.value) {
                await pc.setRemoteDescription({ type: 'answer', sdp: msg.value });
              } else if (msg.type === 'webrtc/candidate' && msg.value) {
                await pc.addIceCandidate({ candidate: msg.value, sdpMid: '0', sdpMLineIndex: 0 }).catch(() => {});
              } else if (msg.type === 'error') {
                scheduleReconnect(2500, `go2rtc: ${msg.value || 'error'}`);
              }
            } catch {}
          };
        } else {
          pc.onicecandidate = (ev) => {
            if (!isStale() && ev.candidate && ws.readyState === WebSocket.OPEN) {
              ws.send(JSON.stringify({
                what: 'addIceCandidate',
                data: JSON.stringify({
                  candidate: ev.candidate.candidate,
                  sdpMid: ev.candidate.sdpMid || '0',
                  sdpMLineIndex: ev.candidate.sdpMLineIndex ?? 0
                })
              }));
            }
          };
          ws.onopen = () => {
            if (!isStale()) {
              ws.send(JSON.stringify({ what: 'call', options: { force_hw_vcodec: false, vformat: 60 } }));
            }
          };
          ws.onmessage = async (ev) => {
            if (isStale()) return;
            try {
              const msg = JSON.parse(ev.data);
              if (msg.what === 'offer' && msg.data) {
                const j = typeof msg.data === 'string' ? JSON.parse(msg.data) : msg.data;
                await pc.setRemoteDescription({ type: 'offer', sdp: j.sdp });
                const ans = await pc.createAnswer();
                await pc.setLocalDescription(ans);
                ws.send(JSON.stringify({ what: 'answer', data: JSON.stringify({ type: 'answer', sdp: ans.sdp }) }));
              } else if (msg.what === 'iceCandidate' && msg.data) {
                const c = typeof msg.data === 'string' ? JSON.parse(msg.data) : msg.data;
                if (c?.candidate) await pc.addIceCandidate(c).catch(() => {});
              }
            } catch {}
          };
        }
        ws.onerror = () => scheduleReconnect(2500, 'WebRTC WS error');
      } else if (mode === 'JANUS') {
        const janusPost = (suffix, bodyObj) => apiJson(`/api/cam/webrtc/janus?index=${idx}`, {
          method: 'POST',
          body: JSON.stringify({ method: 'POST', suffix, body: bodyObj })
        });
        const janusGet = (suffix) => apiJson(`/api/cam/webrtc/janus?index=${idx}`, {
          method: 'POST',
          body: JSON.stringify({ method: 'GET', suffix })
        });
        const tx = () => Math.random().toString(36).slice(2, 12);
        const created = await janusPost('', { janus: 'create', transaction: tx() });
        if (isStale()) return;
        const janusSessionId = created?.data?.id;
        if (!janusSessionId) throw new Error('Janus session error');
        const attached = await janusPost(`${janusSessionId}`, { janus: 'attach', plugin: 'janus.plugin.streaming', transaction: tx() });
        if (isStale()) return;
        const handleId = attached?.data?.id;
        if (!handleId) throw new Error('Janus plugin attach error');

        let janusStopped = false;
        const keepAlive = setInterval(() => {
          if (!janusStopped && !isStale()) {
            janusPost(`${janusSessionId}`, { janus: 'keepalive', transaction: tx() }).catch(() => {});
          }
        }, 25000);
        appState.janusCleanup = () => {
          janusStopped = true;
          clearInterval(keepAlive);
          janusPost(`${janusSessionId}`, { janus: 'destroy', transaction: tx() }).catch(() => {});
        };

        pc.onicecandidate = (ev) => {
          if (!isStale() && ev.candidate) {
            janusPost(`${janusSessionId}/${handleId}`, {
              janus: 'trickle',
              transaction: tx(),
              candidate: { candidate: ev.candidate.candidate, sdpMid: ev.candidate.sdpMid, sdpMLineIndex: ev.candidate.sdpMLineIndex }
            }).catch(() => {});
          }
        };

        const streamIdMatch = String(cam?.streamUrl || '').match(/[?&]id=(\d+)/);
        const streamId = streamIdMatch ? Number(streamIdMatch[1]) : 1;
        await janusPost(`${janusSessionId}/${handleId}`, {
          janus: 'message',
          transaction: tx(),
          body: { request: 'watch', id: streamId }
        });

        let jsepOffer = null;
        for (let attempt = 0; attempt < 15 && !jsepOffer && !isStale() && !janusStopped; attempt++) {
          const ev = await janusGet(`${janusSessionId}?rid=${Date.now()}&maxev=5`).catch(() => null);
          const list = Array.isArray(ev) ? ev : (ev ? [ev] : []);
          for (const item of list) {
            if (item?.jsep?.type === 'offer') jsepOffer = item.jsep;
          }
        }
        if (isStale()) return;
        if (!jsepOffer?.sdp) throw new Error('Janus missing JSEP offer');
        await pc.setRemoteDescription({ type: 'offer', sdp: jsepOffer.sdp });
        if (isStale()) return;
        const ans = await pc.createAnswer();
        await pc.setLocalDescription(ans);
        if (isStale()) return;
        await janusPost(`${janusSessionId}/${handleId}`, {
          janus: 'message',
          transaction: tx(),
          body: { request: 'start' },
          jsep: { type: 'answer', sdp: ans.sdp }
        });
      } else {
        const offerJson = await apiJson(`/api/cam/webrtc/request?index=${idx}`, { method: 'POST', body: '{}' });
        if (isStale()) return;
        if (offerJson.error || !offerJson.sdp) {
          throw new Error(offerJson.error || S().webrtcNoOffer || 'Server returned no SDP offer');
        }
        await pc.setRemoteDescription({ type: 'offer', sdp: offerJson.sdp });
        if (isStale()) return;
        const answer = await pc.createAnswer();
        if (isStale()) return;
        await pc.setLocalDescription(answer);
        await waitIceGathering(pc, useRemote ? 1500 : 500);
        if (isStale()) return;
        const ansRes = await apiJson(`/api/cam/webrtc/answer?index=${idx}`, {
          method: 'POST',
          body: JSON.stringify({ id: offerJson.id, sdp: pc.localDescription.sdp })
        });
        if (isStale()) return;
        if (ansRes && ansRes.error) {
          throw new Error(ansRes.error);
        }
      }
    } catch (e) {
      if (isStale()) return;
      clearDisconnectTimer();
      const msg = e?.message || S().unknownError || 'unknown error';
      const delay = /max clients|503/i.test(msg) ? 4500 : 2500;
      scheduleReconnect(delay, `${S().webrtcError || 'WebRTC error'}: ${msg}`);
    }
  }

  function waitIceGathering(pc, timeoutMs) {
    if (pc.iceGatheringState === 'complete') return Promise.resolve();
    return new Promise((resolve) => {
      let done = false;
      const finish = () => {
        if (done) return;
        done = true;
        clearTimeout(timer);
        pc.removeEventListener('icegatheringstatechange', onState);
        resolve();
      };
      const onState = () => {
        if (pc.iceGatheringState === 'complete') finish();
      };
      const timer = setTimeout(finish, timeoutMs);
      pc.addEventListener('icegatheringstatechange', onState);
    });
  }

  function mountCameraViewport(containerEl, statusEl) {
    const { cam, idx, mode } = resolveCamSelection();
    const profId = appState.activeProfile?.id || '';
    const tfCss = camTransformStyle(cam);
    const key = `${profId}|${idx}|${mode}|${appState.camRunning}|${appState.activeProfile?.use_remote}|${tfCss}`;
    if (appState.activeCamKey === key && containerEl.childElementCount > 0) return;

    stopCameraMedia();
    appState.activeCamKey = key;

    if (!cam) {
      containerEl.innerHTML = `<span class="subtext">${esc(S().offline)}</span>`;
      if (statusEl) statusEl.textContent = S().offline;
      return;
    }
    if (!appState.camRunning) {
      containerEl.innerHTML = `<span class="subtext">${esc(S().cameraInactive)}</span>`;
      if (statusEl) statusEl.textContent = S().cameraInactive;
      return;
    }

    if (mode === 'REMOTE_SCREEN') {
      const src = `/proxy/screen/${encodeURIComponent(profId)}/screen/`;
      containerEl.innerHTML = `<iframe src="${src}" allowfullscreen></iframe>`;
      if (statusEl) statusEl.textContent = S().remoteScreen;
    } else if (mode === 'WEBRTC') {
      containerEl.innerHTML = `<video autoplay muted playsinline style="${tfCss}"></video>`;
      const video = containerEl.querySelector('video');
      startWebRtcStream(video, idx, cam, cam.webrtcMode, statusEl);
    } else if (mode === 'HLS') {
      containerEl.innerHTML = `<video autoplay muted playsinline controls style="${tfCss}"></video>`;
      const video = containerEl.querySelector('video');
      startHlsStream(video, idx, cam, statusEl);
    } else if (mode === 'VIDEO') {
      containerEl.innerHTML = `<video src="/api/cam/video?index=${idx}" autoplay muted playsinline loop controls style="${tfCss}"></video>`;
      const video = containerEl.querySelector('video');
      if (statusEl) statusEl.textContent = 'Video';
      video.onplaying = () => { if (statusEl) statusEl.textContent = 'Video OK'; };
      video.onerror = () => triggerCamFallback('SNAPSHOT', 'Video error → Snapshot');
    } else if (mode === 'RTSP') {
      containerEl.innerHTML = `<img src="/api/cam/stream?index=${idx}&mode=rtsp&_t=${Date.now()}" alt="RTSP" style="${tfCss}" />`;
      const img = containerEl.querySelector('img');
      if (statusEl) statusEl.textContent = 'RTSP (ffmpeg)...';
      img.onload = () => { if (statusEl) statusEl.textContent = 'RTSP OK'; };
      img.onerror = () => triggerCamFallback('SNAPSHOT', 'RTSP error → Snapshot');
    } else if (mode === 'MJPEG') {
      containerEl.innerHTML = `<img src="/api/cam/stream?index=${idx}&_t=${Date.now()}" alt="Camera" style="${tfCss}" />`;
      const img = containerEl.querySelector('img');
      if (statusEl) statusEl.textContent = 'MJPEG';
      img.onload = () => { if (statusEl) statusEl.textContent = 'MJPEG OK'; };
      img.onerror = () => triggerCamFallback('SNAPSHOT', 'MJPEG error → Snapshot');
    } else {
      containerEl.innerHTML = `<img alt="Snapshot" style="${tfCss}" />`;
      const img = containerEl.querySelector('img');
      const loadSnap = () => {
        const nextUrl = `/api/cam/snapshot?index=${idx}&_t=${Date.now()}`;
        const tmp = new Image();
        tmp.onload = () => {
          img.src = nextUrl;
          if (statusEl) statusEl.textContent = 'Snapshot OK';
        };
        tmp.onerror = () => {
          if (statusEl) statusEl.textContent = 'Snapshot error';
        };
        tmp.src = nextUrl;
      };
      loadSnap();
      const fpsInterval = cam?.targetFps > 0 ? Math.round(1000 / Math.min(30, Math.max(1, cam.targetFps))) : 0;
      const interval = cam?.detectedProtocol === 'ADAPTIVE_MJPEG' && fpsInterval > 0
        ? Math.max(200, fpsInterval)
        : Math.max(250, Number(appState.config.snapshotIntervalMs || 600));
      appState.snapshotTimer = setInterval(loadSnap, interval);
    }
  }

  // ---- Temperature SVG chart ----
  function renderTempChartSvg() {
    const history = appState.printer.tempHistory || [];
    if (history.length < 2) {
      return `<svg class="temp-chart" viewBox="0 0 400 130"><text x="200" y="68" text-anchor="middle" fill="#64748b" font-size="12">${esc(S().waitingTempHistory || 'Waiting for temperature history...')}</text></svg>`;
    }
    const w = 400, h = 130, pad = 10;
    let maxT = 100;
    history.forEach(pt => {
      maxT = Math.max(maxT, pt.bed || 0, ...(pt.tools || []));
    });
    maxT = Math.ceil(maxT / 20) * 20;

    const toPath = (values) => values.map((v, i) => {
      const x = pad + (i / (history.length - 1)) * (w - pad * 2);
      const y = h - pad - ((v / maxT) * (h - pad * 2));
      return `${i === 0 ? 'M' : 'L'}${x.toFixed(1)},${y.toFixed(1)}`;
    }).join(' ');

    const toolColors = ['#f87171', '#fb923c', '#facc15', '#c084fc'];
    const toolPaths = (appState.printer.toolheads || []).map((t, idx) => {
      const vals = history.map(s => (s.tools && s.tools[idx]) || 0);
      return `<path d="${toPath(vals)}" fill="none" stroke="${toolColors[idx % toolColors.length]}" stroke-width="2"/>`;
    }).join('');

    const bedPath = `<path d="${toPath(history.map(s => s.bed || 0))}" fill="none" stroke="#60a5fa" stroke-width="2"/>`;

    return `
      <svg class="temp-chart" viewBox="0 0 ${w} ${h}" preserveAspectRatio="none">
        <line x1="0" y1="${h - pad}" x2="${w}" y2="${h - pad}" stroke="#1e293b" stroke-width="1"/>
        <line x1="0" y1="${h / 2}" x2="${w}" y2="${h / 2}" stroke="#1e293b" stroke-dasharray="4 4" stroke-width="1"/>
        <text x="6" y="14" fill="#64748b" font-size="10">${maxT}°C</text>
        <text x="6" y="${h / 2 - 3}" fill="#64748b" font-size="10">${Math.round(maxT / 2)}°C</text>
        ${bedPath}
        ${toolPaths}
      </svg>
    `;
  }

  // ---- Tab 0: Printer ----
  function printStateLabel(state) {
    const s = S();
    switch (state) {
      case 'printing': return [s.printing, 'chip-success'];
      case 'paused': return [s.paused, 'chip-warning'];
      case 'complete': return [s.complete, 'chip-success'];
      case 'error': return [s.error, 'chip-danger'];
      case 'cancelled': return [s.cancelled, 'chip-muted'];
      default: return [s.standby, ''];
    }
  }

  function renderPrinterTab(fullRebuild = true) {
    const main = document.getElementById('mainContent');
    if (fullRebuild || !document.getElementById('printerTabRoot')) {
      main.innerHTML = `
        <div id="printerTabRoot" class="col-stack">
          <div id="klipperBannerSlot"></div>
          <div class="grid-2">
            <div id="printerColLeft" class="col-stack"></div>
            <div id="printerColRight" class="col-stack"></div>
          </div>
          <div id="pluginDashboardCardsRow" class="grid-2"></div>
          <div id="printerHiddenSlots" class="hidden">
            <div id="cameraCardSlot"></div>
            <div id="printCardSlot"></div>
            <div id="headsBedCardSlot"></div>
            <div id="powerCardSlot"></div>
            <div id="tempChartCardSlot"></div>
            <div id="tuningCardSlot"></div>
            <div id="sensorsFansLightsSlot"></div>
            <div id="quickActionsCardSlot"></div>
          </div>
        </div>
      `;
      appState.activeCamKey = '';
    }

    const s = S();
    const p = appState.printer;
    const pwr = appState.power;

    // Distribute enabled & applicable cards across the 2 columns according to dashboardCards order
    const hasExtras = (p.sensors?.length || 0) + (p.fans?.length || 0) + (p.lights?.length || 0) > 0;
    const visibleIds = normalizeDashboardCards(appState.config.dashboardCards)
      .filter(c => c.enabled && WEB_DASHBOARD_CARD_IDS.has(c.id))
      .map(c => c.id)
      .filter(id => {
        if (id === 'power') return !!pwr.configured;
        if (id === 'sensors') return hasExtras;
        return true;
      });
    const visibleSet = new Set(visibleIds);
    const slotMap = {
      camera: document.getElementById('cameraCardSlot'),
      print_status: document.getElementById('printCardSlot'),
      heads_bed: document.getElementById('headsBedCardSlot'),
      power: document.getElementById('powerCardSlot'),
      temp_chart: document.getElementById('tempChartCardSlot'),
      tuning: document.getElementById('tuningCardSlot'),
      sensors: document.getElementById('sensorsFansLightsSlot'),
      quick_actions: document.getElementById('quickActionsCardSlot')
    };
    const estimateCardHeight = (id) => {
      switch (id) {
        case 'camera': return 320;
        case 'print_status': return 235;
        case 'heads_bed': {
          const count = (p.toolheads?.length || 1) + 1;
          return 90 + Math.ceil(count / 3) * 84;
        }
        case 'power': return 115;
        case 'temp_chart': return 275;
        case 'tuning': return 330;
        case 'sensors': {
          let h = 0;
          if (p.fans?.length) h += 68 + p.fans.length * 46;
          if (p.lights?.length) h += 68 + p.lights.length * 46;
          if (p.sensors?.length) h += 68 + p.sensors.length * 36;
          return Math.max(120, h);
        }
        case 'quick_actions': return 185;
        default: return 180;
      }
    };
    const leftIds = [];
    const rightIds = [];
    let leftH = 0;
    let rightH = 0;
    visibleIds.forEach(id => {
      const h = estimateCardHeight(id);
      if (leftH <= rightH) {
        leftIds.push(id);
        leftH += h;
      } else {
        rightIds.push(id);
        rightH += h;
      }
    });

    const rootEl = document.getElementById('printerTabRoot');
    const layoutKey = `${leftIds.join(',')}|${rightIds.join(',')}`;
    if (rootEl.dataset.layoutKey !== layoutKey) {
      rootEl.dataset.layoutKey = layoutKey;
      const colLeft = document.getElementById('printerColLeft');
      const colRight = document.getElementById('printerColRight');
      const hiddenHolder = document.getElementById('printerHiddenSlots');
      leftIds.forEach(id => {
        const slot = slotMap[id];
        if (slot) colLeft.appendChild(slot);
      });
      rightIds.forEach(id => {
        const slot = slotMap[id];
        if (slot) colRight.appendChild(slot);
      });
      Object.entries(slotMap).forEach(([id, slot]) => {
        if (slot && !visibleSet.has(id)) hiddenHolder.appendChild(slot);
      });
      // Resume WebRTC <video> if DOM move paused playback
      const movedVideo = slotMap.camera?.querySelector('video');
      if (movedVideo && movedVideo.paused && appState.camRunning) {
        movedVideo.play().catch(() => {});
      }
    }

    // 1. Klipper Error Banner & Moonraker Announcements
    const kState = (p.klippyState || '').toLowerCase();
    const bannerSlot = document.getElementById('klipperBannerSlot');
    const bannersHtml = [];
    if (p.connected && kState && kState !== 'ready') {
      bannersHtml.push(`
        <div class="banner-error">
          <div>
            <strong>Klipper: ${esc(p.klippyState.toUpperCase())}</strong>
            <div class="subtext" style="color:#fecaca">${esc((p.klippyMessage || '').split('\n')[0])}</div>
          </div>
          <button class="btn btn-sm btn-danger" id="btnBannerFwRestart">${esc(s.fwRestart)}</button>
        </div>
      `);
    }
    const thrFlags = p.throttledFlags || [];
    const thrBits = Number(p.throttledBits || 0);
    if (p.connected && (thrFlags.length > 0 || thrBits !== 0)) {
      bannersHtml.push(`
        <div class="banner-error">
          <div>
            <strong>⚠ ${esc(s.throttleAlertTitle || 'Power / Thermal Throttle Warning')} (0x${thrBits.toString(16)})</strong>
            ${thrFlags.length ? `<div class="subtext" style="color:#fecaca">${esc(thrFlags.join(', '))}</div>` : ''}
            <div class="subtext" style="color:#fecaca;opacity:0.9">${esc(s.throttleAlertDesc || '')}</div>
          </div>
        </div>
      `);
    }
    const announcements = (p.announcements || []).filter(a => !a.dismissed).slice(0, 3);
    announcements.forEach(ann => {
      const isHigh = /^(high|critical)$/i.test(ann.priority || '');
      bannersHtml.push(`
        <div class="${isHigh ? 'banner-warning' : 'banner-info'}">
          <div style="min-width:0;flex:1">
            <strong>${esc(s.announcementsTitle || 'Moonraker')}: ${esc(ann.title)}</strong>
            ${ann.description ? `<div class="subtext" style="color:inherit;opacity:0.9">${esc(ann.description)}</div>` : ''}
            ${ann.url ? `<a href="${esc(ann.url)}" target="_blank" rel="noopener" class="subtext" style="color:var(--primary)">${esc(ann.url)} ↗</a>` : ''}
          </div>
          <button class="btn btn-sm" data-dismiss-ann="${esc(ann.entryId)}">${esc(s.dismissLabel || 'Skrýt')}</button>
        </div>
      `);
    });
    bannerSlot.innerHTML = bannersHtml.length ? `<div class="col-stack">${bannersHtml.join('')}</div>` : '';
    document.getElementById('btnBannerFwRestart')?.addEventListener('click', () => sendCmd('firmware_restart'));
    bannerSlot.querySelectorAll('[data-dismiss-ann]').forEach(btn => {
      btn.onclick = async () => {
        try {
          await apiJson('/api/announcements/dismiss', { method: 'POST', body: JSON.stringify({ entryId: btn.dataset.dismissAnn }) });
          appState.printer.announcements = (appState.printer.announcements || []).filter(a => a.entryId !== btn.dataset.dismissAnn);
          renderPrinterTab(false);
        } catch (e) {
          toast(S().errorTitle || 'Error', e.message, 'error');
        }
      };
    });

    // 2. Power Card
    const powerSlot = slotMap.power;
    if (visibleSet.has('power') && pwr.configured) {
      powerSlot.innerHTML = `
        <div class="card">
          <div class="card-header">
            <div>
              <h3 class="card-title">${esc(s.powerTitle)}</h3>
              <div class="subtext">${esc(pwr.statusText)} • ${pwr.powerW.toFixed(1)} W • ${pwr.voltageV.toFixed(0)} V • ${pwr.totalKwh.toFixed(3)} kWh</div>
            </div>
            <button class="btn btn-sm ${pwr.isOn ? 'btn-danger-soft' : 'btn-success'}" id="btnPlugToggle" ${pwr.online ? '' : 'disabled'}>
              ${esc(pwr.isOn ? s.powerOff : s.powerOn)}
            </button>
          </div>
          <label class="switch">
            <input type="checkbox" id="chkAutoOff" ${appState.autoPowerOff ? 'checked' : ''}/>
            <span>${esc(s.autoOff)}</span>
          </label>
        </div>
      `;
      document.getElementById('btnPlugToggle').onclick = async () => {
        if (pwr.isOn && !confirm(S().confirmPowerOff || 'Turn off printer power?')) return;
        await apiJson('/api/power/toggle', { method: 'POST', body: JSON.stringify({ on: !pwr.isOn }) });
      };
      document.getElementById('chkAutoOff').onchange = async (e) => {
        const res = await apiJson('/api/power/auto-off', { method: 'POST', body: JSON.stringify({ enabled: e.target.checked }) });
        appState.autoPowerOff = !!res.autoPowerOff;
      };
    } else {
      powerSlot.innerHTML = '';
    }

    // 3. Print Status Card
    const printSlot = slotMap.print_status;
    if (visibleSet.has('print_status')) {
      const [stLabel, stChip] = printStateLabel(p.printState);
      const pct = Math.round((p.progress || 0) * 100);
      let remSec = 0;
      if (p.printState === 'printing' || p.printState === 'paused') {
        if ((p.estimatedTimeSec || 0) > 0 && (p.printDurationSec || 0) > 0) {
          remSec = Math.max(0, p.estimatedTimeSec - p.printDurationSec);
        } else if ((p.progress || 0) > 0.02 && (p.printDurationSec || 0) > 10) {
          remSec = Math.max(0, (p.printDurationSec * (1 - p.progress)) / p.progress);
        }
      }
      let etaStr = '';
      if (remSec > 0) {
        const endClock = new Date(Date.now() + remSec * 1000).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
        etaStr = ` • ETA ${formatDuration(remSec)} (${endClock})`;
      }
      const layerStr = (p.totalLayers || 0) > 0 ? `${esc(s.layerLabel || 'Vrstva')} ${p.currentLayer}/${p.totalLayers}` : '';
      const fileShort = (p.filename || '').split('/').pop() || '—';

      printSlot.innerHTML = `
        <div class="card">
          <div class="card-header">
            <div style="min-width:0; flex:1">
              <h3 class="card-title" style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap">${esc(fileShort)}</h3>
              <div class="subtext">${formatDuration(p.printDurationSec || 0)}${etaStr}${layerStr ? ' • ' + layerStr : ''}</div>
              ${p.currentObject ? `<div class="subtext" style="color:var(--primary);margin-top:2px">${esc(s.currentObject || 'Právě se tiskne')}: <strong>${esc(p.currentObject)}</strong></div>` : ''}
            </div>
            <span class="chip ${stChip}">${esc(stLabel)}</span>
          </div>
          <div class="row-between" style="margin-bottom:6px">
            <span class="subtext">${(p.filamentUsedMm || 0) > 0 ? `${((p.filamentUsedMm || 0) / 1000).toFixed(2)} ${esc(s.filamentUsedSuffix || 'm filament')}` : ''}</span>
            <strong>${pct}%</strong>
          </div>
          <div class="progress-track" style="margin-bottom:12px">
            <div class="progress-fill" style="width:${pct}%"></div>
          </div>
          <div class="row">
            ${p.printState === 'printing' ? `<button class="btn btn-warning btn-sm" id="btnPause">${esc(s.pause)}</button>` : ''}
            ${p.printState === 'paused' ? `<button class="btn btn-success btn-sm" id="btnResume">${esc(s.resume)}</button>` : ''}
            ${(p.printState === 'printing' || p.printState === 'paused') ? `<button class="btn btn-danger-soft btn-sm" id="btnCancel">${esc(s.cancelPrint || s.cancel)}</button>` : ''}
            ${(p.excludeObjects && p.excludeObjects.length > 0) ? `<button class="btn btn-tonal btn-sm" id="btnExclude">${esc(s.excludeObjects)} (${p.excludeObjects.length})</button>` : ''}
            ${p.filename ? `<button class="btn btn-tonal btn-sm" id="btnGcodePreview">${esc(s.gcodePreviewBtn || '2D Preview')}</button>` : ''}
          </div>
        </div>
      `;
      document.getElementById('btnPause')?.addEventListener('click', () => sendCmd('pause'));
      document.getElementById('btnResume')?.addEventListener('click', () => sendCmd('resume'));
      document.getElementById('btnCancel')?.addEventListener('click', () => {
        if (confirm(S().confirmCancelPrint || 'Cancel print?')) sendCmd('cancel');
      });
      document.getElementById('btnExclude')?.addEventListener('click', openExcludeObjectsModal);
      document.getElementById('btnGcodePreview')?.addEventListener('click', () => openGcodePreviewModal(p.filename));
    } else {
      printSlot.innerHTML = '';
    }

    // 4a. Temperature Chart Card
    const tempChartSlot = slotMap.temp_chart;
    if (visibleSet.has('temp_chart')) {
      tempChartSlot.innerHTML = `
        <div class="card">
          <div class="card-header">
            <h3 class="card-title">${esc(s.cardTempChart || s.tempsTitle)}</h3>
            <div class="row">
              <button class="btn btn-sm" data-preset="pla">PLA</button>
              <button class="btn btn-sm" data-preset="petg">PETG</button>
              <button class="btn btn-sm" data-preset="abs">ABS</button>
              <button class="btn btn-sm" data-preset="tpu">TPU</button>
              <button class="btn btn-sm btn-tonal" id="btnCooldown">${esc(s.cooldown)}</button>
            </div>
          </div>
          ${renderTempChartSvg()}
        </div>
      `;
      document.getElementById('btnCooldown').onclick = () => sendCmd('cooldown');
      tempChartSlot.querySelectorAll('[data-preset]').forEach(b => {
        b.onclick = () => {
          if (b.dataset.preset === 'pla') sendCmd('preheat', { nozzle: 210, bed: 60 });
          if (b.dataset.preset === 'petg') sendCmd('preheat', { nozzle: 240, bed: 80 });
          if (b.dataset.preset === 'abs') sendCmd('preheat', { nozzle: 260, bed: 100 });
          if (b.dataset.preset === 'tpu') sendCmd('preheat', { nozzle: 225, bed: 50 });
        };
      });
    } else {
      tempChartSlot.innerHTML = '';
    }

    // 4b. Print Heads & Bed Card
    const headsBedSlot = slotMap.heads_bed;
    if (visibleSet.has('heads_bed')) {
      const isMultiTool = (p.toolheads?.length || 0) > 1;
      headsBedSlot.innerHTML = `
        <div class="card">
          <div class="card-header">
            <h3 class="card-title">${esc(s.cardHeadsBed || s.tempsTitle)}</h3>
            <div class="row">
              <button class="btn btn-sm" data-hb-preset="pla">PLA</button>
              <button class="btn btn-sm" data-hb-preset="petg">PETG</button>
              <button class="btn btn-sm" data-hb-preset="abs">ABS</button>
              <button class="btn btn-sm" data-hb-preset="tpu">TPU</button>
              <button class="btn btn-sm btn-tonal" id="btnHeadsCooldown">${esc(s.cooldown)}</button>
            </div>
          </div>
          <div class="metric-grid">
            ${(p.toolheads || []).map((t, idx) => {
              const hf = resolveHeadFilament(t, t.index != null ? t.index : idx);
              const isActive = p.activeExtruder === t.objectName;
              return `
              <div class="metric-box" data-edit-temp="${esc(t.objectName)}" data-cur-target="${t.target || 0}" style="${isActive && isMultiTool ? 'border-color:var(--primary)' : ''}">
                <div class="row-between" style="gap:4px">
                  <div class="metric-label" style="display:flex;align-items:center;gap:6px">
                    <span style="width:9px;height:9px;border-radius:50%;background:${esc(hf.colorCss)};display:inline-block;flex-shrink:0;border:1px solid rgba(255,255,255,.25)"></span>
                    <span>${esc(t.label)} ${isActive ? '★' : ''} ${esc(hf.material)}</span>
                  </div>
                  ${isMultiTool ? `<button type="button" class="btn btn-sm" style="padding:1px 6px;font-size:11px" data-pick-head="${t.index}">${esc(s.select)}</button>` : ''}
                </div>
                <div class="metric-value">${(Number(t.temp) || 0).toFixed(1)}°C</div>
                <div class="metric-sub">${esc(s.targetLabel || 'Target')}: ${(Number(t.target) || 0).toFixed(0)}°C</div>
              </div>
            `;
            }).join('')}
            <div class="metric-box" data-edit-temp="heater_bed" data-cur-target="${p.bedTarget || 0}">
              <div class="metric-label">Bed</div>
              <div class="metric-value">${(Number(p.bedTemp) || 0).toFixed(1)}°C</div>
              <div class="metric-sub">${esc(s.targetLabel || 'Target')}: ${(Number(p.bedTarget) || 0).toFixed(0)}°C</div>
            </div>
            ${(() => {
              const pb = p.pandaBreath || {};
              const ghs = p.genericHeaters || [];
              const primaryGh = ghs.find(g => g.isBreath || (pb.heaterObjectName && g.objectName === pb.heaterObjectName));
              const boxes = [];
              if (pb.detected) {
                const ct = pb.chamberTemp != null ? Number(pb.chamberTemp) : (primaryGh ? Number(primaryGh.temp) : null);
                const tg = (pb.targetTemp > 0 || !primaryGh) ? Number(pb.targetTemp || 0) : Number(primaryGh.target || 0);
                const subBits = [
                  `${esc(s.targetLabel || 'Target')}: ${tg.toFixed(0)}°C`,
                  pb.ptcTemp != null ? `PTC ${Number(pb.ptcTemp).toFixed(0)}°` : null,
                  pb.fanPercent != null ? `Fan ${pb.fanPercent}%` : null
                ].filter(Boolean).join(' • ');
                boxes.push(`
                  <div class="metric-box" data-edit-chamber="${esc(pb.heaterName || '')}" data-chamber-label="${esc(pb.backend || s.pandaBreathTitle || 'Panda Breath')}" data-cur-target="${tg}" style="${pb.fault || pb.connected === false ? 'border-color:var(--danger)' : ''}">
                    <div class="metric-label">${esc(pb.backend || s.pandaBreathTitle || 'Panda Breath')}</div>
                    <div class="metric-value">${ct != null ? ct.toFixed(1) + '°C' : '—'}</div>
                    <div class="metric-sub">${subBits}</div>
                  </div>
                `);
              }
              ghs.filter(g => !pb.detected || (g.objectName !== pb.heaterObjectName && !g.isBreath)).forEach(g => {
                boxes.push(`
                  <div class="metric-box" data-edit-chamber="${esc(g.heaterName)}" data-chamber-label="${esc(g.label)}" data-cur-target="${g.target || 0}">
                    <div class="metric-label">${esc(g.label)}</div>
                    <div class="metric-value">${(Number(g.temp) || 0).toFixed(1)}°C</div>
                    <div class="metric-sub">${esc(s.targetLabel || 'Target')}: ${(Number(g.target) || 0).toFixed(0)}°C</div>
                  </div>
                `);
              });
              return boxes.join('');
            })()}
          </div>
        </div>
      `;
      document.getElementById('btnHeadsCooldown').onclick = () => sendCmd('cooldown');
      headsBedSlot.querySelectorAll('[data-hb-preset]').forEach(b => {
        b.onclick = () => {
          if (b.dataset.hbPreset === 'pla') sendCmd('preheat', { nozzle: 210, bed: 60 });
          if (b.dataset.hbPreset === 'petg') sendCmd('preheat', { nozzle: 240, bed: 80 });
          if (b.dataset.hbPreset === 'abs') sendCmd('preheat', { nozzle: 260, bed: 100 });
          if (b.dataset.hbPreset === 'tpu') sendCmd('preheat', { nozzle: 225, bed: 50 });
        };
      });
      headsBedSlot.querySelectorAll('[data-pick-head]').forEach(btn => {
        btn.onclick = (e) => {
          e.stopPropagation();
          sendCmd('select_tool', { index: Number(btn.dataset.pickHead) });
        };
      });
      headsBedSlot.querySelectorAll('[data-edit-temp]').forEach(box => {
        box.onclick = () => {
          const obj = box.dataset.editTemp;
          const val = prompt((S().promptTargetTemp || 'Target temp for {obj} (°C):').replace('{obj}', obj), String(Math.round(Number(box.dataset.curTarget || 0))));
          if (val === null) return;
          const num = parseInt(val, 10);
          if (Number.isNaN(num)) return;
          if (obj === 'heater_bed') sendCmd('bed_temp', { temp: num });
          else sendCmd('tool_temp', { objectName: obj, temp: num });
        };
      });
      headsBedSlot.querySelectorAll('[data-edit-chamber]').forEach(box => {
        box.onclick = () => {
          const hn = box.dataset.editChamber;
          const lbl = box.dataset.chamberLabel || hn || 'Chamber';
          const val = prompt((S().promptTargetTemp || 'Target temp for {obj} (°C):').replace('{obj}', lbl), String(Math.round(Number(box.dataset.curTarget || 0))));
          if (val === null) return;
          const num = parseInt(val, 10);
          if (Number.isNaN(num)) return;
          sendCmd('chamber_temp', { heaterName: hn, target: num });
        };
      });
    } else {
      headsBedSlot.innerHTML = '';
    }

    // 5. Sensors / Fans / Lights
    const sflSlot = slotMap.sensors;
    if (visibleSet.has('sensors') && hasExtras) {
      if (!appState.draggingSflInput) {
        sflSlot.innerHTML = `
          ${(p.fans?.length) ? `
            <div class="card" style="margin-bottom:14px">
              <div class="card-header"><h3 class="card-title">${esc(s.fansTitle)}</h3></div>
              <div class="col-stack">
                ${p.fans.map(f => {
                  const pctVal = Math.round((f.speed || 0) * 100);
                  const rpmStr = (f.rpm != null && f.rpm > 0) ? ` <span class="subtext">(${Math.round(f.rpm)} RPM)</span>` : '';
                  const autoBadge = f.controllable === false ? ' <span class="chip" style="padding:1px 6px;font-size:10px;margin-left:4px">AUTO</span>' : '';
                  return `
                    <div>
                      <div class="row-between">
                        <span class="subtext">${esc(f.label)}${autoBadge}</span>
                        <span><strong>${pctVal}%</strong>${rpmStr}</span>
                      </div>
                      ${f.controllable !== false ? `
                        <div class="slider-row">
                          <input type="range" min="0" max="100" value="${pctVal}" data-fan="${esc(f.objectName)}"/>
                        </div>
                      ` : `
                        <div class="progress-track" style="margin-top:6px">
                          <div class="progress-fill" style="width:${pctVal}%"></div>
                        </div>
                      `}
                    </div>
                  `;
                }).join('')}
              </div>
            </div>
          ` : ''}
          ${(p.lights?.length) ? `
            <div class="card" style="margin-bottom:14px">
              <div class="card-header"><h3 class="card-title">${esc(s.lightsTitle)}</h3></div>
              <div class="col-stack">
                ${p.lights.map(l => `
                  <div>
                    <div class="row-between"><span class="subtext">${esc(l.label)}</span><strong>${Math.round(l.brightness * 100)}%</strong></div>
                    <div class="slider-row">
                      <input type="range" min="0" max="100" value="${Math.round(l.brightness * 100)}" data-light="${esc(l.objectName)}"/>
                      <button class="btn btn-sm" data-light-toggle="${esc(l.objectName)}" data-cur="${l.brightness}">${l.brightness > 0.05 ? 'Off' : 'On'}</button>
                    </div>
                  </div>
                `).join('')}
              </div>
            </div>
          ` : ''}
          ${(p.sensors?.length) ? `
            <div class="card">
              <div class="card-header"><h3 class="card-title">${esc(s.sensorsTitle)}</h3></div>
              <div class="metric-grid">
                ${p.sensors.map(sn => `
                  <div class="metric-box static">
                    <div class="metric-label">${esc(sn.label)}</div>
                    <div class="metric-value">${sn.temp.toFixed(1)}°C</div>
                  </div>
                `).join('')}
              </div>
            </div>
          ` : ''}
        `;
        sflSlot.querySelectorAll('input[type="range"]').forEach(inp => {
          const endDrag = () => { appState.draggingSflInput = false; };
          inp.onpointerdown = () => { appState.draggingSflInput = true; };
          inp.ontouchstart = () => { appState.draggingSflInput = true; };
          inp.onpointerup = endDrag;
          inp.ontouchend = endDrag;
          inp.onblur = endDrag;
        });
        sflSlot.querySelectorAll('[data-fan]').forEach(inp => {
          inp.onchange = () => {
            appState.draggingSflInput = false;
            sendCmd('fan', { objectName: inp.dataset.fan, speed: Number(inp.value) / 100 });
          };
        });
        sflSlot.querySelectorAll('[data-light]').forEach(inp => {
          inp.onchange = () => {
            appState.draggingSflInput = false;
            sendCmd('light', { objectName: inp.dataset.light, brightness: Number(inp.value) / 100 });
          };
        });
        sflSlot.querySelectorAll('[data-light-toggle]').forEach(btn => {
          btn.onclick = () => sendCmd('light', { objectName: btn.dataset.lightToggle, brightness: Number(btn.dataset.cur) > 0.05 ? 0 : 1 });
        });
      }
    } else {
      sflSlot.innerHTML = '';
    }

    // 6. Camera Card (keep viewport intact unless controls/cam changed)
    const camSlot = slotMap.camera;
    if (visibleSet.has('camera')) {
      const { cams, idx, cam, mode, modes } = resolveCamSelection();
      const camControlsKey = `${cams.map(c => `${c.name}:${c.detectedProtocol || ''}:${c.flipHorizontal}:${c.flipVertical}:${c.rotation}`).join(',')}|${idx}|${mode}|${appState.camRunning}`;
      if (camSlot.dataset.controlsKey !== camControlsKey) {
        camSlot.dataset.controlsKey = camControlsKey;
        camSlot.innerHTML = `
          <div class="card">
            <div class="cam-viewport" id="camViewport"></div>
            <div class="row-between" style="margin-top:10px">
              <div>
                <div style="font-weight:700;font-size:14px">${esc(cam ? cam.name : s.cameraTitle)}</div>
                <div class="subtext" id="camStatusLine">${esc(appState.camStatus || '')}</div>
              </div>
              <div class="row">
                <button class="btn btn-sm" id="btnCamToggle">${appState.camRunning ? esc(s.camPause || 'Pause') : esc(s.camPlay || 'Play')}</button>
                <button class="btn btn-sm" id="btnCamFullscreen">${esc(s.camFullscreen || 'Fullscreen')}</button>
              </div>
            </div>
            ${(cams.length > 1 || modes.length > 1) ? `
              <div class="row" style="margin-top:8px">
                ${cams.length > 1 ? cams.map((c, i) => `
                  <button class="chip ${i === idx ? 'active' : ''}" data-cam-idx="${i}">${esc(c.name)}</button>
                `).join('') : ''}
                ${modes.length > 1 ? modes.map(m => `
                  <button class="chip ${m === mode ? 'active' : ''}" data-cam-mode="${m}">${esc(camModeLabel(m))}</button>
                `).join('') : ''}
              </div>
            ` : ''}
          </div>
        `;
        document.getElementById('btnCamToggle').onclick = () => {
          appState.camRunning = !appState.camRunning;
          renderPrinterTab(false);
        };
        document.getElementById('btnCamFullscreen').onclick = openCameraFullscreenModal;
        camSlot.querySelectorAll('[data-cam-idx]').forEach(b => {
          b.onclick = () => {
            appState.camIndex = Number(b.dataset.camIdx);
            appState.camMode = null;
            appState.camAutoFallback = null;
            appState.rtcFailCount = 0;
            renderPrinterTab(false);
          };
        });
        camSlot.querySelectorAll('[data-cam-mode]').forEach(b => {
          b.onclick = () => {
            appState.camMode = b.dataset.camMode;
            appState.camAutoFallback = null;
            appState.rtcFailCount = 0;
            renderPrinterTab(false);
          };
        });
      }
      const vp = document.getElementById('camViewport');
      const stLine = document.getElementById('camStatusLine');
      if (vp && !appState.camModalOpen) mountCameraViewport(vp, stLine);
    } else if (camSlot.dataset.controlsKey) {
      stopCameraMedia(true);
      camSlot.dataset.controlsKey = '';
      camSlot.innerHTML = '';
    }

    // 7. Live Tuning Card
    const tuningSlot = slotMap.tuning;
    const activeEl = document.activeElement;
    const editingTuning = activeEl && tuningSlot.contains(activeEl) && (activeEl.tagName === 'INPUT');
    if (visibleSet.has('tuning') && !editingTuning) {
      const zOff = Number(p.zOffset) || 0;
      const spdPct = Number(p.speedFactor) || 100;
      const flowPct = Number(p.extrudeFactor) || 100;
      const liveVel = Number(p.liveVelocity) || 0;
      const reqSpd = Number(p.requestedSpeed) || 0;
      const liveExt = Number(p.liveExtruderVelocity) || 0;
      const volFlow = Math.max(0, liveExt * Math.PI * (1.75 / 2) * (1.75 / 2));
      const maxVel = Number(p.maxVelocity) || 0;
      const maxAcc = Number(p.maxAccel) || 0;
      const scv = Number(p.squareCornerVelocity) || 0;
      const pa = Number(p.pressureAdvance) || 0;
      const smooth = Number(p.smoothTime) || 0.04;
      const cruiseSub = p.minCruiseRatio != null
        ? ` • Cruise: ${Number(p.minCruiseRatio).toFixed(2)}`
        : (p.maxAccelToDecel != null && p.maxAccelToDecel > 0 ? ` • ATD: ${Number(p.maxAccelToDecel).toFixed(0)}` : '');

      let remSecT = 0;
      if (p.printState === 'printing' || p.printState === 'paused') {
        if ((p.estimatedTimeSec || 0) > 0 && (p.printDurationSec || 0) > 0) {
          remSecT = Math.max(0, p.estimatedTimeSec - p.printDurationSec);
        } else if ((p.progress || 0) > 0.02 && (p.printDurationSec || 0) > 10) {
          remSecT = Math.max(0, (p.printDurationSec * (1 - p.progress)) / p.progress);
        }
      }
      const etaTileText = remSecT > 0
        ? `${formatDuration(remSecT)} (${new Date(Date.now() + remSecT * 1000).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })})`
        : '—';

      tuningSlot.innerHTML = `
        <div class="card">
          <div class="card-header">
            <h3 class="card-title">${esc(s.cardTuning || s.tuningTitle)}</h3>
            <span class="subtext">Z-Offset: <strong style="color:var(--primary)">${zOff >= 0 ? '+' : ''}${zOff.toFixed(3)} mm</strong></span>
          </div>
          <div class="col-stack">
            <div class="metric-grid">
              <div class="metric-box static">
                <div class="metric-label">${esc(s.layerLabel || 'Vrstva')}</div>
                <div class="metric-value" style="font-size:15px">${(p.totalLayers || 0) > 0 ? `${p.currentLayer} / ${p.totalLayers}` : '—'}</div>
              </div>
              <div class="metric-box static">
                <div class="metric-label">${esc(s.filamentLabel || 'Filament')}</div>
                <div class="metric-value" style="font-size:15px">${(p.filamentUsedMm || 0) > 5 ? `${((p.filamentUsedMm || 0) / 1000).toFixed(2)} m` : '—'}</div>
              </div>
              <div class="metric-box static">
                <div class="metric-label">${esc(s.etaLabel || 'ETA')}</div>
                <div class="metric-value" style="font-size:14px">${esc(etaTileText)}</div>
              </div>
            </div>

            <div class="metric-grid">
              <div class="metric-box static">
                <div class="metric-label">${esc(s.speedLabel || 'Rychlost')}</div>
                <div class="metric-value" style="font-size:15px">${liveVel.toFixed(0)} mm/s</div>
                <div class="metric-sub">${reqSpd > 0.5 ? `req ${reqSpd.toFixed(0)} mm/s` : '—'}</div>
              </div>
              <div class="metric-box static">
                <div class="metric-label">${esc(s.flowLabel || 'Průtok')}</div>
                <div class="metric-value" style="font-size:15px">${volFlow.toFixed(1)} mm³/s</div>
                <div class="metric-sub">${liveExt > 0.05 ? `${liveExt.toFixed(1)} mm/s` : '—'}</div>
              </div>
              <div class="metric-box static">
                <div class="metric-label">Z</div>
                <div class="metric-value" style="font-size:15px">${p.toolheadZ != null ? `${Number(p.toolheadZ).toFixed(2)} mm` : '—'}</div>
              </div>
            </div>

            <div>
              <div class="subtext" style="margin-bottom:6px">Z-Offset (Baby stepping)</div>
              <div class="row">
                <button class="btn btn-sm" data-z="-0.05">-0.05</button>
                <button class="btn btn-sm" data-z="-0.01">-0.01</button>
                <button class="btn btn-sm" data-z="0.01">+0.01</button>
                <button class="btn btn-sm" data-z="0.05">+0.05</button>
              </div>
            </div>
            <div>
              <div class="row-between">
                <span class="subtext">${esc(s.speedLabel || 'Rychlost')} (M220)</span>
                <div class="row" style="gap:6px"><strong>${spdPct}%</strong><button type="button" class="btn btn-sm" id="btnResetSpeed" style="padding:1px 6px;font-size:11px">100%</button></div>
              </div>
              <div class="slider-row">
                <input type="range" min="10" max="300" value="${spdPct}" id="rngSpeed"/>
              </div>
            </div>
            <div>
              <div class="row-between">
                <span class="subtext">${esc(s.flowLabel || 'Průtok')} (M221)</span>
                <div class="row" style="gap:6px"><strong>${flowPct}%</strong><button type="button" class="btn btn-sm" id="btnResetFlow" style="padding:1px 6px;font-size:11px">100%</button></div>
              </div>
              <div class="slider-row">
                <input type="range" min="50" max="200" value="${flowPct}" id="rngFlow"/>
              </div>
            </div>

            <div class="subtext" style="font-weight:700;margin-top:2px">${esc(s.motionLimitsTitle || 'Limity pohybu & PA')}</div>
            <div class="metric-grid">
              <div class="metric-box" id="btnEditLimits" title="${esc(s.edit)}">
                <div class="row-between">
                  <div class="metric-label">Max Vel / Accel</div>
                  <span class="subtext" style="font-size:11px">✎ ${esc(s.edit)}</span>
                </div>
                <div class="metric-value">${maxVel.toFixed(0)} / ${maxAcc.toFixed(0)}</div>
                <div class="metric-sub">SCV: ${scv.toFixed(1)}${cruiseSub}</div>
              </div>
              <div class="metric-box" id="btnEditPA" title="${esc(s.edit)}">
                <div class="row-between">
                  <div class="metric-label">Pressure Advance</div>
                  <span class="subtext" style="font-size:11px">✎ ${esc(s.edit)}</span>
                </div>
                <div class="metric-value">${pa.toFixed(4)}</div>
                <div class="metric-sub">Smooth: ${smooth.toFixed(3)} s</div>
              </div>
            </div>
            ${p.hasFirmwareRetraction ? `
              <div class="metric-box" id="btnEditRetract" title="${esc(s.edit)}">
                <div class="row-between">
                  <div class="metric-label">Firmware Retraction</div>
                  <span class="subtext" style="font-size:11px">✎ ${esc(s.edit)}</span>
                </div>
                <div class="metric-value">${(Number(p.retractLength) || 0).toFixed(2)} mm @ ${(Number(p.retractSpeed) || 0).toFixed(0)} mm/s</div>
                <div class="metric-sub">Unretract +${(Number(p.unretractExtraLength) || 0).toFixed(2)} mm @ ${(Number(p.unretractSpeed) || 0).toFixed(0)}</div>
              </div>
            ` : ''}
          </div>
        </div>
      `;
      tuningSlot.querySelectorAll('[data-z]').forEach(b => {
        b.onclick = () => sendCmd('z_offset', { delta: Number(b.dataset.z) });
      });
      document.getElementById('rngSpeed').onchange = (e) => sendCmd('speed_factor', { percent: Number(e.target.value) });
      document.getElementById('rngFlow').onchange = (e) => sendCmd('extrude_factor', { percent: Number(e.target.value) });
      document.getElementById('btnResetSpeed').onclick = () => sendCmd('speed_factor', { percent: 100 });
      document.getElementById('btnResetFlow').onclick = () => sendCmd('extrude_factor', { percent: 100 });
      document.getElementById('btnEditLimits').onclick = () => openVelocityLimitsModal();
      document.getElementById('btnEditPA').onclick = () => openPressureAdvanceModal();
      document.getElementById('btnEditRetract')?.addEventListener('click', openRetractionModal);
    } else if (!visibleSet.has('tuning')) {
      tuningSlot.innerHTML = '';
    }

    // 8. Quick Actions Card
    const quickSlot = slotMap.quick_actions;
    if (visibleSet.has('quick_actions')) {
      const isPrinting = p.printState === 'printing';
      const disAttr = isPrinting ? 'disabled' : '';
      quickSlot.innerHTML = `
        <div class="card">
          <div class="card-header">
            <h3 class="card-title">${esc(s.cardQuickActions || 'Rychlé akce')}</h3>
          </div>
          <div class="row" style="gap:8px;flex-wrap:wrap">
            <button type="button" class="btn btn-sm" id="qaHome" ${disAttr}>Home (G28)</button>
            ${(p.toolheads?.length || 0) > 1 ? `<button type="button" class="btn btn-sm" id="qaDetach" ${disAttr}>${esc(s.detachHead)}</button>` : ''}
            <button type="button" class="btn btn-sm" id="qaMotorsOff" ${disAttr}>${esc(s.motorsOff)}</button>
          </div>
        </div>
      `;
      document.getElementById('qaHome').onclick = () => sendCmd('home', { axes: '' });
      document.getElementById('qaDetach')?.addEventListener('click', () => sendCmd('detach_tool'));
      document.getElementById('qaMotorsOff').onclick = () => sendCmd('motors_off');
    } else {
      quickSlot.innerHTML = '';
    }

    const pluginCardsRow = document.getElementById('pluginDashboardCardsRow');
    if (pluginCardsRow) {
      const cardsKey = pluginRegistry.cards.map(c => `${c.pluginId}:${c.id}:${c.title}`).join('|');
      if (pluginCardsRow.dataset.pluginCardsKey !== cardsKey || fullRebuild) {
        pluginCardsRow.dataset.pluginCardsKey = cardsKey;
        pluginCardsRow.innerHTML = '';
        pluginRegistry.cards.forEach(c => {
          const cardEl = document.createElement('div');
          cardEl.className = 'card col-stack plugin-card';
          cardEl.innerHTML = `<div class="card-header"><h3 class="card-title">${esc(c.title)}</h3></div><div class="plugin-card-body"></div>`;
          pluginCardsRow.appendChild(cardEl);
          const bodyEl = cardEl.querySelector('.plugin-card-body');
          try { c.render(bodyEl, window.KlipperControlAPI); } catch (err) {
            bodyEl.innerHTML = `<div class="banner-error">${esc(err.message || String(err))}</div>`;
          }
        });
      } else {
        const bodies = pluginCardsRow.querySelectorAll('.plugin-card-body');
        pluginRegistry.cards.forEach((c, i) => {
          const bodyEl = bodies[i];
          if (bodyEl && c.onUpdate) {
            try { c.onUpdate(bodyEl, window.KlipperControlAPI); } catch {}
          }
        });
      }
    }
  }

  function openVelocityLimitsModal() {
    const s = S();
    const p = appState.printer;
    const hasCruise = p.minCruiseRatio != null;
    const hasAtd = !hasCruise && p.maxAccelToDecel != null && p.maxAccelToDecel > 0;
    openModal(`
      <div class="card-header"><h3 class="card-title">${esc(s.motionLimitsTitle || 'Velocity Limits')}</h3><button class="btn btn-sm" id="mClose">✕</button></div>
      <div class="col-stack">
        <div class="field"><label>Max Velocity (mm/s)</label><input id="mVel" class="input" type="number" value="${Number(p.maxVelocity) || 0}"/></div>
        <div class="field"><label>Max Accel (mm/s²)</label><input id="mAcc" class="input" type="number" value="${Number(p.maxAccel) || 0}"/></div>
        ${hasCruise ? `<div class="field"><label>${esc(s.minCruiseRatio || 'Min Cruise Ratio')}</label><input id="mCruise" class="input" type="number" step="0.05" min="0" max="0.95" value="${Number(p.minCruiseRatio).toFixed(2)}"/></div>` : ''}
        ${hasAtd ? `<div class="field"><label>${esc(s.accelToDecel || 'Max Accel to Decel (mm/s²)')}</label><input id="mAtd" class="input" type="number" step="100" value="${Number(p.maxAccelToDecel).toFixed(0)}"/></div>` : ''}
        <div class="field"><label>Square Corner Velocity (mm/s)</label><input id="mScv" class="input" type="number" step="0.5" value="${Number(p.squareCornerVelocity) || 0}"/></div>
        <div class="row" style="justify-content:flex-end">
          <button class="btn btn-primary" id="mSave">${esc(s.save)}</button>
        </div>
      </div>
    `);
    document.getElementById('mClose').onclick = closeModal;
    document.getElementById('mSave').onclick = () => {
      const payload = {
        velocity: Number(document.getElementById('mVel').value),
        accel: Number(document.getElementById('mAcc').value),
        scv: Number(document.getElementById('mScv').value)
      };
      const cruiseEl = document.getElementById('mCruise');
      if (cruiseEl) payload.minCruiseRatio = Number(cruiseEl.value);
      const atdEl = document.getElementById('mAtd');
      if (atdEl) payload.accelToDecel = Number(atdEl.value);
      sendCmd('velocity_limit', payload);
      closeModal();
    };
  }

  function openPressureAdvanceModal() {
    const p = appState.printer;
    openModal(`
      <div class="card-header"><h3 class="card-title">Pressure Advance</h3><button class="btn btn-sm" id="mClose">✕</button></div>
      <div class="col-stack">
        <div class="field"><label>Advance</label><input id="mPa" class="input" type="number" step="0.002" value="${p.pressureAdvance}"/></div>
        <div class="field"><label>Smooth Time (s)</label><input id="mSt" class="input" type="number" step="0.005" value="${p.smoothTime}"/></div>
        <div class="row" style="justify-content:flex-end">
          <button class="btn btn-primary" id="mSave">${esc(S().save)}</button>
        </div>
      </div>
    `);
    document.getElementById('mClose').onclick = closeModal;
    document.getElementById('mSave').onclick = () => {
      sendCmd('pressure_advance', {
        advance: Number(document.getElementById('mPa').value),
        smoothTime: Number(document.getElementById('mSt').value),
        extruder: p.activeExtruder
      });
      closeModal();
    };
  }

  function openRetractionModal() {
    const p = appState.printer;
    openModal(`
      <div class="card-header"><h3 class="card-title">Firmware Retraction</h3><button class="btn btn-sm" id="mClose">✕</button></div>
      <div class="col-stack">
        <div class="field"><label>Retract Length (mm)</label><input id="mRl" class="input" type="number" step="0.1" value="${p.retractLength}"/></div>
        <div class="field"><label>Retract Speed (mm/s)</label><input id="mRs" class="input" type="number" value="${p.retractSpeed}"/></div>
        <div class="field"><label>Unretract Extra (mm)</label><input id="mUe" class="input" type="number" step="0.05" value="${p.unretractExtraLength}"/></div>
        <div class="field"><label>Unretract Speed (mm/s)</label><input id="mUs" class="input" type="number" value="${p.unretractSpeed}"/></div>
        <div class="row" style="justify-content:flex-end">
          <button class="btn btn-primary" id="mSave">${esc(S().save)}</button>
        </div>
      </div>
    `);
    document.getElementById('mClose').onclick = closeModal;
    document.getElementById('mSave').onclick = () => {
      sendCmd('retraction', {
        retractLength: Number(document.getElementById('mRl').value),
        retractSpeed: Number(document.getElementById('mRs').value),
        unretractExtra: Number(document.getElementById('mUe').value),
        unretractSpeed: Number(document.getElementById('mUs').value)
      });
      closeModal();
    };
  }

  function openExcludeObjectsModal() {
    const p = appState.printer;
    const minX = p.bedMinX || 0, minY = p.bedMinY || 0;
    const w = Math.max(50, (p.bedMaxX || 270) - minX);
    const h = Math.max(50, (p.bedMaxY || 270) - minY);
    const excluded = new Set(p.excludedObjectNames || []);

    const shapes = (p.excludeObjects || []).map(obj => {
      const isEx = excluded.has(obj.name);
      const isCur = p.currentObject === obj.name;
      const fill = isEx ? 'rgba(248,113,113,0.35)' : (isCur ? 'rgba(52,211,153,0.45)' : 'rgba(96,165,250,0.35)');
      const stroke = isEx ? '#f87171' : (isCur ? '#34d399' : '#60a5fa');
      if (obj.polygon && obj.polygon.length >= 3) {
        const pts = obj.polygon.map(([x, y]) => `${x - minX},${h - (y - minY)}`).join(' ');
        return `<polygon points="${pts}" fill="${fill}" stroke="${stroke}" stroke-width="2" data-ex-name="${esc(obj.name)}" style="cursor:pointer"/>`;
      }
      if (obj.centerX != null && obj.centerY != null) {
        return `<circle cx="${obj.centerX - minX}" cy="${h - (obj.centerY - minY)}" r="8" fill="${fill}" stroke="${stroke}" stroke-width="2" data-ex-name="${esc(obj.name)}" style="cursor:pointer"/>`;
      }
      return '';
    }).join('');

    openModal(`
      <div class="card-header"><h3 class="card-title">${esc(S().excludeObjects)}</h3><button class="btn btn-sm" id="mClose">✕</button></div>
      <div class="grid-2">
        <svg viewBox="0 0 ${w} ${h}" style="width:100%;aspect-ratio:1;background:#0a0f18;border:1px solid var(--border);border-radius:10px">
          ${shapes}
        </svg>
        <div class="col-stack">
          ${(p.excludeObjects || []).map(o => {
            const isEx = excluded.has(o.name);
            return `
              <div class="row-between card" style="padding:8px 10px">
                <span style="font-size:13px">${esc(o.name)} ${p.currentObject === o.name ? '★' : ''}</span>
                ${isEx ? `<span class="chip chip-danger">${esc(S().excludedBadge || 'Excluded')}</span>` : `<button class="btn btn-sm btn-danger-soft" data-ex-btn="${esc(o.name)}">${esc(S().excludeAction || 'Exclude')}</button>`}
              </div>
            `;
          }).join('')}
        </div>
      </div>
    `, true);
    document.getElementById('mClose').onclick = closeModal;
    document.querySelectorAll('[data-ex-btn],[data-ex-name]').forEach(el => {
      el.onclick = () => {
        const name = el.dataset.exBtn || el.dataset.exName;
        if (name && !excluded.has(name) && confirm((S().confirmExcludeObj || 'Exclude object "{name}"?').replace('{name}', name))) {
          sendCmd('exclude_object', { name });
          closeModal();
        }
      };
    });
  }

  async function openGcodePreviewModal(filename, customPreviewUrl = null, init3D = false) {
    const s = S();
    const shortName = String(filename || '').split('/').pop();
    openModal(`
      <div class="card-header">
        <div style="min-width:0;flex:1">
          <h3 class="card-title" id="gcModalTitle">${esc(s.gcodePreviewTitle || 'G-Code Toolpath Preview')}</h3>
          <div class="subtext" style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap">${esc(shortName)}</div>
        </div>
        <button class="btn btn-sm" id="mClose">✕</button>
      </div>
      <div id="gcodePreviewBody" class="col-stack">
        <div class="card subtext" style="text-align:center;padding:36px">${esc(s.gcodeLoading || 'Loading & parsing G-code...')}</div>
      </div>
    `, true);
    document.getElementById('mClose').onclick = closeModal;

    try {
      const fetchUrl = customPreviewUrl || `/api/files/gcode-preview?path=${encodeURIComponent(filename)}`;
      const data = await apiJson(fetchUrl);
      const body = document.getElementById('gcodePreviewBody');
      if (!body) return;
      const layers = data.layers || [];
      if (layers.length === 0) {
        body.innerHTML = `<div class="subtext">${esc(s.gcodeEmpty || 'No printable toolpaths found.')}</div>`;
        return;
      }

      const isPrintingSame = () => {
        if (customPreviewUrl) return false;
        const p = appState.printer;
        const pf = String(p.filename || '');
        if (!pf || (p.printState !== 'printing' && p.printState !== 'paused')) return false;
        return pf === filename || pf.split('/').pop() === shortName;
      };

      let viewMode = init3D ? '3D' : '2D';
      let layerIdx = viewMode === '3D' ? layers.length - 1 : 0;
      let zoom = 1;
      let panX = 0;
      let panY = 0;
      let yaw3d = -0.65;
      let pitch3d = 0.68;
      let zoom3d = 1.0;
      let colorByZ = false;
      let showTravel = false;
      let showGhost = true;
      let autoFollow = isPrintingSame();

      body.innerHTML = `
        <div style="position:relative;background:#0a0f18;border:1px solid var(--border);border-radius:10px;overflow:hidden">
          <canvas id="gcodeCanvas" width="760" height="460" style="width:100%;height:430px;display:block;cursor:grab;touch-action:none"></canvas>
          <div class="row" style="position:absolute;top:8px;left:8px;gap:4px">
            <button class="chip ${viewMode === '2D' ? 'active' : ''}" id="gcMode2D">${esc(s.gcodeView2D || '2D')}</button>
            <button class="chip ${viewMode === '3D' ? 'active' : ''}" id="gcMode3D">${esc(s.gcodeView3D || '3D')}</button>
          </div>
          <div class="row" style="position:absolute;top:8px;right:8px;gap:4px">
            <button class="btn btn-sm" id="gcZoomIn">+</button>
            <button class="btn btn-sm" id="gcZoomOut">−</button>
            <button class="btn btn-sm" id="gcZoomReset">↺</button>
          </div>
        </div>
        <div class="row-between">
          <strong id="gcLayerInfo" style="font-size:13px"></strong>
          <span class="subtext" id="gcNozzleInfo"></span>
        </div>
        ${layers.length > 1 ? `
          <div class="row" style="gap:8px">
            <button class="btn btn-sm" id="gcLayerPrev">−</button>
            <input type="range" id="gcLayerSlider" min="0" max="${layers.length - 1}" value="${layerIdx}" style="flex:1;accent-color:var(--primary)"/>
            <button class="btn btn-sm" id="gcLayerNext">+</button>
          </div>
        ` : ''}
        <div class="row" style="gap:6px;flex-wrap:wrap">
          <button class="chip" id="gcToggleTravel">${esc(s.gcodeShowTravel || 'Travel')}</button>
          <button class="chip active" id="gcToggleGhost">${esc(s.gcodeGhostLayers || 'All layers')}</button>
          <button class="chip ${colorByZ ? 'active' : ''} ${viewMode === '3D' ? '' : 'hidden'}" id="gcToggleColorZ">${esc(s.gcodeColorByZ || 'Color by Z')}</button>
          ${isPrintingSame() ? `<button class="chip ${autoFollow ? 'active' : ''}" id="gcToggleAuto">${esc(s.gcodeAutoFollow || 'Follow live')}</button>` : ''}
        </div>
        ${data.truncated ? `<div class="subtext" style="color:var(--warning)">${esc(s.gcodeTruncated || 'Large file truncated for fast preview')}</div>` : ''}
      `;

      const canvas = document.getElementById('gcodeCanvas');
      const ctx = canvas.getContext('2d');
      const slider = document.getElementById('gcLayerSlider');
      const layerInfo = document.getElementById('gcLayerInfo');
      const nozzleInfo = document.getElementById('gcNozzleInfo');
      const toolColors = ['#38bdf8', '#fb923c', '#34d399', '#c084fc', '#facc15', '#f472b6'];

      const zColorForRatio = (t) => {
        const r = Math.max(0, Math.min(1, t));
        if (r < 0.33) {
          const k = r / 0.33;
          return `rgb(${Math.round(56 + k * 20)},${Math.round(189 + k * 40)},${Math.round(248 - k * 80)})`;
        }
        if (r < 0.66) {
          const k = (r - 0.33) / 0.33;
          return `rgb(${Math.round(76 + k * 174)},${Math.round(229 - k * 35)},${Math.round(168 - k * 140)})`;
        }
        const k = (r - 0.66) / 0.34;
        return `rgb(${Math.round(250 - k * 6)},${Math.round(194 - k * 100)},${Math.round(28 + k * 154)})`;
      };

      const syncLiveLayer = () => {
        if (!autoFollow || !isPrintingSame()) return;
        const p = appState.printer;
        if ((p.currentLayer || 0) > 0) {
          layerIdx = Math.max(0, Math.min(layers.length - 1, p.currentLayer - 1));
        } else if (p.toolheadZ != null) {
          let best = 0;
          let bestDiff = Infinity;
          for (let i = 0; i < layers.length; i++) {
            const d = Math.abs(layers[i].z - p.toolheadZ);
            if (d < bestDiff) { bestDiff = d; best = i; }
          }
          layerIdx = best;
        }
      };

      const draw3D = (p, bedMinX, bedMaxX, bedMinY, bedMaxY, worldW, worldH) => {
        const bMinX = p.bedMinX ?? 0, bMaxX = p.bedMaxX ?? 220;
        const bMinY = p.bedMinY ?? 0, bMaxY = p.bedMaxY ?? 220;
        const maxZ = Math.max(20, Number(layers[layers.length - 1]?.z || 20));
        const midX = (bMinX + bMaxX) / 2;
        const midY = (bMinY + bMaxY) / 2;
        const midZ = Math.min(maxZ * 0.4, 80);
        const span = Math.max(bMaxX - bMinX, bMaxY - bMinY, maxZ, 80);
        const effScale = (Math.min(canvas.width, canvas.height) * 0.62 / span) * zoom3d;

        const cy = Math.cos(yaw3d), sy_ = Math.sin(yaw3d);
        const cp = Math.cos(pitch3d), sp = Math.sin(pitch3d);
        const camDist = span * 2.8;

        const proj = (wx, wy, wz) => {
          const dx = wx - midX;
          const dy = wy - midY;
          const dz = wz - midZ;
          const x1 = dx * cy - dy * sy_;
          const y1 = dx * sy_ + dy * cy;
          const y2 = y1 * cp - dz * sp;
          const z2 = y1 * sp + dz * cp;
          const persp = camDist / Math.max(20, camDist + y2);
          return [
            canvas.width / 2 + x1 * effScale * persp,
            canvas.height * 0.56 - z2 * effScale * persp
          ];
        };

        // Bed polygon
        const [p0x, p0y] = proj(bMinX, bMinY, 0);
        const [p1x, p1y] = proj(bMaxX, bMinY, 0);
        const [p2x, p2y] = proj(bMaxX, bMaxY, 0);
        const [p3x, p3y] = proj(bMinX, bMaxY, 0);
        ctx.fillStyle = 'rgba(20, 30, 48, 0.72)';
        ctx.beginPath();
        ctx.moveTo(p0x, p0y); ctx.lineTo(p1x, p1y); ctx.lineTo(p2x, p2y); ctx.lineTo(p3x, p3y);
        ctx.closePath();
        ctx.fill();
        ctx.strokeStyle = '#334155';
        ctx.lineWidth = 1.4;
        ctx.stroke();

        // Bed grid at Z=0
        ctx.strokeStyle = 'rgba(51,65,85,0.45)';
        ctx.lineWidth = 1;
        ctx.beginPath();
        for (let gx = Math.ceil(bMinX / 50) * 50; gx < bMaxX; gx += 50) {
          const [ax, ay] = proj(gx, bMinY, 0);
          const [bx, by] = proj(gx, bMaxY, 0);
          ctx.moveTo(ax, ay); ctx.lineTo(bx, by);
        }
        for (let gy = Math.ceil(bMinY / 50) * 50; gy < bMaxY; gy += 50) {
          const [ax, ay] = proj(bMinX, gy, 0);
          const [bx, by] = proj(bMaxX, gy, 0);
          ctx.moveTo(ax, ay); ctx.lineTo(bx, by);
        }
        ctx.stroke();

        // Origin axes
        const [ox, oy] = proj(bMinX, bMinY, 0);
        const [xx, xy] = proj(bMinX + 35, bMinY, 0);
        const [yx, yy] = proj(bMinX, bMinY + 35, 0);
        const [zx, zy] = proj(bMinX, bMinY, 35);
        ctx.lineWidth = 2;
        ctx.strokeStyle = '#ef4444'; ctx.beginPath(); ctx.moveTo(ox, oy); ctx.lineTo(xx, xy); ctx.stroke();
        ctx.strokeStyle = '#22c55e'; ctx.beginPath(); ctx.moveTo(ox, oy); ctx.lineTo(yx, yy); ctx.stroke();
        ctx.strokeStyle = '#3b82f6'; ctx.beginPath(); ctx.moveTo(ox, oy); ctx.lineTo(zx, zy); ctx.stroke();

        // Extrusion layers up to layerIdx
        const startLi = showGhost ? 0 : layerIdx;
        let estSegs = 0;
        for (let li = startLi; li < layerIdx; li++) estSegs += Math.floor((layers[li].segs || []).length / 6);
        const maxBgSegs = 16000;
        const segSkip = estSegs > maxBgSegs ? Math.ceil(estSegs / maxBgSegs) * 6 : 6;

        for (let li = startLi; li <= layerIdx; li++) {
          const lyr = layers[li];
          const segs = lyr.segs || [];
          const lz = Number(lyr.z || 0);
          const isCur = li === layerIdx;
          const step = isCur ? 6 : segSkip;
          if (colorByZ) {
            ctx.strokeStyle = zColorForRatio(lz / maxZ);
            ctx.lineWidth = isCur ? 2.2 : 1.15;
            ctx.beginPath();
            for (let i = 0; i + 5 < segs.length; i += step) {
              if (segs[i + 5] === 0) {
                const [ax, ay] = proj(segs[i], segs[i + 1], lz);
                const [bx, by] = proj(segs[i + 2], segs[i + 3], lz);
                ctx.moveTo(ax, ay); ctx.lineTo(bx, by);
              }
            }
            ctx.stroke();
          } else {
            for (let t = 0; t < toolColors.length; t++) {
              let started = false;
              for (let i = 0; i + 5 < segs.length; i += step) {
                if (segs[i + 5] === 0 && (segs[i + 4] % toolColors.length) === t) {
                  if (!started) {
                    ctx.strokeStyle = toolColors[t];
                    ctx.globalAlpha = isCur ? 1.0 : 0.72;
                    ctx.lineWidth = isCur ? 2.2 : 1.15;
                    ctx.beginPath();
                    started = true;
                  }
                  const [ax, ay] = proj(segs[i], segs[i + 1], lz);
                  const [bx, by] = proj(segs[i + 2], segs[i + 3], lz);
                  ctx.moveTo(ax, ay); ctx.lineTo(bx, by);
                }
              }
              if (started) ctx.stroke();
            }
            ctx.globalAlpha = 1.0;
          }
        }

        if (showTravel) {
          const curSegs = layers[layerIdx].segs || [];
          const lz = Number(layers[layerIdx].z || 0);
          ctx.strokeStyle = 'rgba(148,163,184,0.35)';
          ctx.lineWidth = 1;
          ctx.beginPath();
          for (let i = 0; i + 5 < curSegs.length; i += 6) {
            if (curSegs[i + 5] === 1) {
              const [ax, ay] = proj(curSegs[i], curSegs[i + 1], lz);
              const [bx, by] = proj(curSegs[i + 2], curSegs[i + 3], lz);
              ctx.moveTo(ax, ay); ctx.lineTo(bx, by);
            }
          }
          ctx.stroke();
        }

        if (isPrintingSame() && p.toolheadX != null && p.toolheadY != null) {
          const nz = p.toolheadZ != null ? p.toolheadZ : Number(layers[layerIdx].z || 0);
          const [nx, ny] = proj(p.toolheadX, p.toolheadY, nz);
          ctx.strokeStyle = '#ef4444';
          ctx.lineWidth = 2.2;
          ctx.beginPath(); ctx.arc(nx, ny, 7, 0, Math.PI * 2); ctx.stroke();
          ctx.fillStyle = '#fca5a5';
          ctx.beginPath(); ctx.arc(nx, ny, 3, 0, Math.PI * 2); ctx.fill();
        }
      };

      const draw = () => {
        if (!canvas.isConnected) return;
        const rect = canvas.getBoundingClientRect();
        if (rect.width > 0 && rect.height > 0 && (canvas.width !== Math.round(rect.width) || canvas.height !== Math.round(rect.height))) {
          canvas.width = Math.round(rect.width);
          canvas.height = Math.round(rect.height);
        }
        const p = appState.printer;
        const bedMinX = Math.min(p.bedMinX ?? 0, data.minX ?? 0);
        const bedMaxX = Math.max(p.bedMaxX ?? 220, data.maxX ?? 220);
        const bedMinY = Math.min(p.bedMinY ?? 0, data.minY ?? 0);
        const bedMaxY = Math.max(p.bedMaxY ?? 220, data.maxY ?? 220);
        const worldW = Math.max(50, bedMaxX - bedMinX);
        const worldH = Math.max(50, bedMaxY - bedMinY);

        ctx.clearRect(0, 0, canvas.width, canvas.height);

        const cur = layers[layerIdx];
        const segs = cur.segs || [];

        if (viewMode === '3D') {
          draw3D(p, bedMinX, bedMaxX, bedMinY, bedMaxY, worldW, worldH);
        } else {
          const pad = 18;
          const baseScale = Math.min((canvas.width - pad * 2) / worldW, (canvas.height - pad * 2) / worldH);
          const effScale = baseScale * zoom;
          const cx = canvas.width / 2 + panX;
          const cy = canvas.height / 2 + panY;
          const midX = (bedMinX + bedMaxX) / 2;
          const midY = (bedMinY + bedMaxY) / 2;
          const sx = (wx) => cx + (wx - midX) * effScale;
          const sy = (wy) => cy - (wy - midY) * effScale;

          const bMinX = p.bedMinX ?? 0, bMaxX = p.bedMaxX ?? 220;
          const bMinY = p.bedMinY ?? 0, bMaxY = p.bedMaxY ?? 220;
          ctx.strokeStyle = '#141c2b';
          ctx.lineWidth = 1;
          for (let gx = Math.ceil(bMinX / 50) * 50; gx < bMaxX; gx += 50) {
            ctx.beginPath(); ctx.moveTo(sx(gx), sy(bMaxY)); ctx.lineTo(sx(gx), sy(bMinY)); ctx.stroke();
          }
          for (let gy = Math.ceil(bMinY / 50) * 50; gy < bMaxY; gy += 50) {
            ctx.beginPath(); ctx.moveTo(sx(bMinX), sy(gy)); ctx.lineTo(sx(bMaxX), sy(gy)); ctx.stroke();
          }
          ctx.strokeStyle = '#334155';
          ctx.lineWidth = 1.5;
          ctx.strokeRect(sx(bMinX), sy(bMaxY), sx(bMaxX) - sx(bMinX), sy(bMinY) - sy(bMaxY));

          const exSet = new Set(p.excludedObjectNames || []);
          (p.excludeObjects || []).forEach(obj => {
            if (!obj.polygon || obj.polygon.length < 3) return;
            ctx.beginPath();
            obj.polygon.forEach(([x, y], i) => {
              if (i === 0) ctx.moveTo(sx(x), sy(y)); else ctx.lineTo(sx(x), sy(y));
            });
            ctx.closePath();
            ctx.fillStyle = exSet.has(obj.name) ? 'rgba(248,113,113,0.3)' : (p.currentObject === obj.name ? 'rgba(52,211,153,0.22)' : 'rgba(96,165,250,0.14)');
            ctx.fill();
          });

          if (showGhost && layerIdx > 0) {
            ctx.strokeStyle = 'rgba(148,163,184,0.16)';
            ctx.lineWidth = 1;
            const stepLayer = Math.max(1, Math.floor(layerIdx / 25));
            for (let li = 0; li < layerIdx; li += stepLayer) {
              const bSegs = layers[li].segs || [];
              const segStep = Math.max(1, Math.floor((bSegs.length / 6) / 300)) * 6;
              ctx.beginPath();
              for (let i = 0; i + 5 < bSegs.length; i += segStep) {
                if (bSegs[i + 5] === 0) {
                  ctx.moveTo(sx(bSegs[i]), sy(bSegs[i + 1]));
                  ctx.lineTo(sx(bSegs[i + 2]), sy(bSegs[i + 3]));
                }
              }
              ctx.stroke();
            }
          }

          if (showTravel) {
            ctx.strokeStyle = 'rgba(100,116,139,0.32)';
            ctx.lineWidth = 1;
            ctx.beginPath();
            for (let i = 0; i + 5 < segs.length; i += 6) {
              if (segs[i + 5] === 1) {
                ctx.moveTo(sx(segs[i]), sy(segs[i + 1]));
                ctx.lineTo(sx(segs[i + 2]), sy(segs[i + 3]));
              }
            }
            ctx.stroke();
          }
          for (let t = 0; t < toolColors.length; t++) {
            let started = false;
            for (let i = 0; i + 5 < segs.length; i += 6) {
              if (segs[i + 5] === 0 && (segs[i + 4] % toolColors.length) === t) {
                if (!started) {
                  ctx.strokeStyle = toolColors[t];
                  ctx.lineWidth = Math.min(3.5, 1.5 * Math.max(1, Math.min(2.5, zoom)));
                  ctx.lineCap = 'round';
                  ctx.beginPath();
                  started = true;
                }
                ctx.moveTo(sx(segs[i]), sy(segs[i + 1]));
                ctx.lineTo(sx(segs[i + 2]), sy(segs[i + 3]));
              }
            }
            if (started) ctx.stroke();
          }

          if (isPrintingSame() && p.toolheadX != null && p.toolheadY != null) {
            const nx = sx(p.toolheadX), ny = sy(p.toolheadY);
            ctx.strokeStyle = '#ef4444';
            ctx.lineWidth = 2;
            ctx.beginPath();
            ctx.arc(nx, ny, 6, 0, Math.PI * 2);
            ctx.stroke();
            ctx.fillStyle = '#fca5a5';
            ctx.beginPath();
            ctx.arc(nx, ny, 2.5, 0, Math.PI * 2);
            ctx.fill();
          }
        }

        if (slider) slider.value = String(layerIdx);
        if (layerInfo) layerInfo.textContent = `${s.layerLabel || 'Vrstva'} ${layerIdx + 1}/${layers.length} • Z ${Number(cur.z).toFixed(2)} mm`;
        if (nozzleInfo) {
          nozzleInfo.textContent = (isPrintingSame() && p.toolheadX != null && p.toolheadY != null)
            ? `X:${p.toolheadX.toFixed(1)} Y:${p.toolheadY.toFixed(1)}`
            : `${Math.round(segs.length / 6)} seg`;
        }
      };

      syncLiveLayer();
      draw();

      appState.gcodeModalRefresh = () => {
        if (!canvas.isConnected) { appState.gcodeModalRefresh = null; return; }
        syncLiveLayer();
        draw();
      };

      const updateModeUi = () => {
        document.getElementById('gcMode2D')?.classList.toggle('active', viewMode === '2D');
        document.getElementById('gcMode3D')?.classList.toggle('active', viewMode === '3D');
        document.getElementById('gcToggleColorZ')?.classList.toggle('hidden', viewMode !== '3D');
        const titleEl = document.getElementById('gcModalTitle');
        if (titleEl) titleEl.textContent = `${viewMode} ${s.gcodePreviewTitle || 'G-Code Toolpath Preview'}`;
      };
      updateModeUi();

      let dragging = false, lastX = 0, lastY = 0;
      canvas.onpointerdown = (e) => { dragging = true; lastX = e.clientX; lastY = e.clientY; canvas.setPointerCapture(e.pointerId); canvas.style.cursor = 'grabbing'; };
      canvas.onpointermove = (e) => {
        if (!dragging) return;
        const dx = e.clientX - lastX;
        const dy = e.clientY - lastY;
        lastX = e.clientX;
        lastY = e.clientY;
        if (viewMode === '3D') {
          yaw3d -= dx * 0.008;
          pitch3d = Math.max(-0.2, Math.min(1.5, pitch3d + dy * 0.008));
        } else {
          panX += dx;
          panY += dy;
        }
        draw();
      };
      canvas.onpointerup = () => { dragging = false; canvas.style.cursor = 'grab'; };
      canvas.onwheel = (e) => {
        e.preventDefault();
        const f = e.deltaY < 0 ? 1.15 : 0.87;
        if (viewMode === '3D') zoom3d = Math.max(0.4, Math.min(8, zoom3d * f));
        else zoom = Math.max(0.6, Math.min(14, zoom * f));
        draw();
      };

      document.getElementById('gcMode2D').onclick = () => { viewMode = '2D'; updateModeUi(); draw(); };
      document.getElementById('gcMode3D').onclick = () => { viewMode = '3D'; if (layerIdx === 0 && layers.length > 1) layerIdx = layers.length - 1; updateModeUi(); draw(); };
      document.getElementById('gcZoomIn').onclick = () => {
        if (viewMode === '3D') zoom3d = Math.min(8, zoom3d * 1.3); else zoom = Math.min(14, zoom * 1.35);
        draw();
      };
      document.getElementById('gcZoomOut').onclick = () => {
        if (viewMode === '3D') zoom3d = Math.max(0.4, zoom3d / 1.3); else zoom = Math.max(0.6, zoom / 1.35);
        draw();
      };
      document.getElementById('gcZoomReset').onclick = () => {
        if (viewMode === '3D') { yaw3d = -0.65; pitch3d = 0.68; zoom3d = 1.0; }
        else { zoom = 1; panX = 0; panY = 0; }
        draw();
      };
      if (slider) {
        slider.oninput = () => {
          autoFollow = false;
          document.getElementById('gcToggleAuto')?.classList.remove('active');
          layerIdx = Number(slider.value);
          draw();
        };
      }
      document.getElementById('gcLayerPrev')?.addEventListener('click', () => {
        autoFollow = false;
        document.getElementById('gcToggleAuto')?.classList.remove('active');
        layerIdx = Math.max(0, layerIdx - 1);
        draw();
      });
      document.getElementById('gcLayerNext')?.addEventListener('click', () => {
        autoFollow = false;
        document.getElementById('gcToggleAuto')?.classList.remove('active');
        layerIdx = Math.min(layers.length - 1, layerIdx + 1);
        draw();
      });
      document.getElementById('gcToggleTravel').onclick = (e) => {
        showTravel = !showTravel;
        e.currentTarget.classList.toggle('active', showTravel);
        draw();
      };
      document.getElementById('gcToggleGhost').onclick = (e) => {
        showGhost = !showGhost;
        e.currentTarget.classList.toggle('active', showGhost);
        draw();
      };
      document.getElementById('gcToggleColorZ').onclick = (e) => {
        colorByZ = !colorByZ;
        e.currentTarget.classList.toggle('active', colorByZ);
        draw();
      };
      document.getElementById('gcToggleAuto')?.addEventListener('click', (e) => {
        autoFollow = !autoFollow;
        e.currentTarget.classList.toggle('active', autoFollow);
        syncLiveLayer();
        draw();
      });
    } catch (e) {
      const body = document.getElementById('gcodePreviewBody');
      if (body) body.innerHTML = `<div class="banner-error">${esc(e.message || String(e))}</div>`;
    }
  }

  function buildCalibrationCubeStlModel(sizeMm = 20) {
    const h = sizeMm / 2;
    const v = [
      [-h, -h, 0], [h, -h, 0], [h, h, 0], [-h, h, 0],
      [-h, -h, sizeMm], [h, -h, sizeMm], [h, h, sizeMm], [-h, h, sizeMm]
    ];
    const quads = [
      [[0, 2, 1], [0, 3, 2], [0, 0, -1]],
      [[4, 5, 6], [4, 6, 7], [0, 0, 1]],
      [[0, 1, 5], [0, 5, 4], [0, -1, 0]],
      [[1, 2, 6], [1, 6, 5], [1, 0, 0]],
      [[2, 3, 7], [2, 7, 6], [0, 1, 0]],
      [[3, 0, 4], [3, 4, 7], [-1, 0, 0]]
    ];
    const tris = new Float32Array(12 * 12);
    let o = 0;
    quads.forEach(([t1, t2, n]) => {
      [t1, t2].forEach(tri => {
        tris[o++] = n[0]; tris[o++] = n[1]; tris[o++] = n[2];
        tri.forEach(vi => { tris[o++] = v[vi][0]; tris[o++] = v[vi][1]; tris[o++] = v[vi][2]; });
      });
    });
    return {
      tris,
      triCount: 12,
      minX: -h, maxX: h,
      minY: -h, maxY: h,
      minZ: 0, maxZ: sizeMm,
      sizeX: sizeMm, sizeY: sizeMm, sizeZ: sizeMm
    };
  }

  function parseStlBuffer(arrayBuffer) {
    const MAX_TRIS = 12000;
    const len = arrayBuffer.byteLength;
    const dv = new DataView(arrayBuffer);
    let isBinary = false;
    if (len >= 84) {
      const count = dv.getUint32(80, true);
      if (84 + count * 50 === len || (count > 0 && count < 5000000 && 84 + count * 50 <= len)) {
        isBinary = true;
      }
    }

    const raw = [];
    if (isBinary) {
      const count = dv.getUint32(80, true);
      const step = Math.max(1, Math.ceil(count / MAX_TRIS));
      for (let i = 0; i < count; i += step) {
        const off = 84 + i * 50;
        if (off + 48 > len) break;
        const nx = dv.getFloat32(off, true);
        const ny = dv.getFloat32(off + 4, true);
        const nz = dv.getFloat32(off + 8, true);
        const x1 = dv.getFloat32(off + 12, true), y1 = dv.getFloat32(off + 16, true), z1 = dv.getFloat32(off + 20, true);
        const x2 = dv.getFloat32(off + 24, true), y2 = dv.getFloat32(off + 28, true), z2 = dv.getFloat32(off + 32, true);
        const x3 = dv.getFloat32(off + 36, true), y3 = dv.getFloat32(off + 40, true), z3 = dv.getFloat32(off + 44, true);
        raw.push(nx, ny, nz, x1, y1, z1, x2, y2, z2, x3, y3, z3);
      }
    } else {
      const text = new TextDecoder('utf-8').decode(arrayBuffer);
      const lines = text.split(/\r?\n/);
      let n = [0, 0, 1];
      let verts = [];
      for (let i = 0; i < lines.length; i++) {
        const line = lines[i].trim();
        if (line.startsWith('facet normal')) {
          const p = line.split(/\s+/);
          n = [parseFloat(p[2]) || 0, parseFloat(p[3]) || 0, parseFloat(p[4]) || 1];
          verts = [];
        } else if (line.startsWith('vertex')) {
          const p = line.split(/\s+/);
          verts.push([parseFloat(p[1]) || 0, parseFloat(p[2]) || 0, parseFloat(p[3]) || 0]);
          if (verts.length === 3) {
            raw.push(n[0], n[1], n[2], ...verts[0], ...verts[1], ...verts[2]);
            verts = [];
          }
        }
      }
    }

    const totalTris = Math.floor(raw.length / 12);
    if (totalTris === 0) return null;

    let minX = Infinity, maxX = -Infinity, minY = Infinity, maxY = -Infinity, minZ = Infinity, maxZ = -Infinity;
    for (let i = 0; i < totalTris; i++) {
      const b = i * 12;
      for (let k = 0; k < 3; k++) {
        const x = raw[b + 3 + k * 3];
        const y = raw[b + 4 + k * 3];
        const z = raw[b + 5 + k * 3];
        if (x < minX) minX = x; if (x > maxX) maxX = x;
        if (y < minY) minY = y; if (y > maxY) maxY = y;
        if (z < minZ) minZ = z; if (z > maxZ) maxZ = z;
      }
    }
    const cx = (minX + maxX) / 2;
    const cy = (minY + maxY) / 2;
    const step = Math.max(1, Math.ceil(totalTris / MAX_TRIS));
    const kept = [];
    for (let i = 0; i < totalTris; i += step) {
      const b = i * 12;
      kept.push(
        raw[b], raw[b + 1], raw[b + 2],
        raw[b + 3] - cx, raw[b + 4] - cy, raw[b + 5] - minZ,
        raw[b + 6] - cx, raw[b + 7] - cy, raw[b + 8] - minZ,
        raw[b + 9] - cx, raw[b + 10] - cy, raw[b + 11] - minZ
      );
    }
    return {
      tris: new Float32Array(kept),
      triCount: Math.floor(kept.length / 12),
      minX: minX - cx, maxX: maxX - cx,
      minY: minY - cy, maxY: maxY - cy,
      minZ: 0, maxZ: maxZ - minZ,
      sizeX: maxX - minX, sizeY: maxY - minY, sizeZ: maxZ - minZ
    };
  }

  async function openOrcaProfileBrowserModal(category, onSelect) {
    const s = S();
    const host = document.createElement('div');
    host.className = 'modal-backdrop';
    host.style.zIndex = '115';
    host.innerHTML = `
      <div class="modal-box" style="max-width:780px">
        <div class="card-header">
          <h3 class="card-title">GitHub OrcaSlicer Profily (${esc(category)})</h3>
          <button class="btn btn-sm" id="obClose">✕</button>
        </div>
        <div id="obBody" class="col-stack">
          <div class="subtext">${esc(s.loading || 'Načítám...')}</div>
        </div>
      </div>
    `;
    document.body.appendChild(host);
    const closeSub = () => host.remove();
    host.querySelector('#obClose').onclick = closeSub;

    try {
      const vData = await apiJson('/api/slicer/profiles/vendors');
      const vendors = vData.vendors || [];
      let curVendor = vendors.includes('Snapmaker') ? 'Snapmaker' : (vendors.includes('Generic') ? 'Generic' : (vendors[0] || ''));
      let bundle = null;
      let search = '';
      let showBase = false;

      const body = host.querySelector('#obBody');
      const renderBrowser = () => {
        const listRaw = !bundle ? [] : (
          category === 'MACHINE' ? (bundle.machines || []) :
          category === 'PROCESS' ? (bundle.processes || []) :
          (bundle.filaments || [])
        );
        const filtered = listRaw.filter(it => {
          if (!showBase && it.isBase) return false;
          if (search.trim() && !it.name.toLowerCase().includes(search.trim().toLowerCase())) return false;
          return true;
        });

        body.innerHTML = `
          <div class="row">
            <div class="field"><label>Vendor</label>
              <select class="select" id="obVendor">
                ${vendors.map(v => `<option value="${esc(v)}" ${v === curVendor ? 'selected' : ''}>${esc(v)}</option>`).join('')}
              </select>
            </div>
            <div class="field"><label>${esc(s.searchFilePlaceholder || 'Hledat')}</label>
              <input class="input" id="obSearch" value="${esc(search)}" placeholder="PLA, 0.20mm, Snapmaker..."/>
            </div>
            <button class="btn btn-sm" id="obRefresh">${esc(s.refresh || 'Obnovit')}</button>
          </div>
          <div class="row-between">
            <label class="switch"><input type="checkbox" id="obShowBase" ${showBase ? 'checked' : ''}/><span>Zobrazit i @base šablony</span></label>
            <span class="subtext">${filtered.length} profilů</span>
          </div>
          <div id="obList" class="col-stack" style="max-height:360px;overflow-y:auto">
            ${filtered.slice(0, 120).map(it => `
              <div class="file-row" data-ob-pick="${esc(it.name)}" style="cursor:pointer;padding:8px 10px">
                <div class="file-meta">
                  <div class="file-name">${esc(it.name)}</div>
                  <div class="subtext">${esc(it.vendor)}${it.isBase ? ' • @base' : ''}</div>
                </div>
                <button class="btn btn-sm btn-tonal">Použít</button>
              </div>
            `).join('') || `<div class="subtext">Žádné profily neodpovídají filtru.</div>`}
          </div>
        `;

        body.querySelector('#obVendor').onchange = async (e) => {
          curVendor = e.target.value;
          await loadVendor(false);
        };
        body.querySelector('#obRefresh').onclick = () => loadVendor(true);
        body.querySelector('#obSearch').oninput = (e) => { search = e.target.value; renderBrowser(); };
        body.querySelector('#obShowBase').onchange = (e) => { showBase = e.target.checked; renderBrowser(); };
        body.querySelectorAll('[data-ob-pick]').forEach(row => {
          row.onclick = async () => {
            const name = row.dataset.obPick;
            row.style.opacity = '0.5';
            try {
              const resolved = await apiJson('/api/slicer/profiles/resolve', {
                method: 'POST',
                body: JSON.stringify({ vendor: curVendor, name, type: category })
              });
              closeSub();
              onSelect(resolved);
            } catch (err) {
              row.style.opacity = '1';
              toast(s.errorTitle || 'Chyba', err.message, 'error');
            }
          };
        });
      };

      const loadVendor = async (force) => {
        body.innerHTML = `<div class="subtext">${esc(s.loading || 'Načítám...')} (${esc(curVendor)})</div>`;
        bundle = await apiJson(`/api/slicer/profiles/bundle?vendor=${encodeURIComponent(curVendor)}${force ? '&refresh=1' : ''}`);
        renderBrowser();
      };

      if (curVendor) await loadVendor(false);
    } catch (e) {
      host.querySelector('#obBody').innerHTML = `<div class="banner-error">${esc(e.message || String(e))}</div>`;
    }
  }

  function parsedMeshToModel3d(json) {
    const triCount = Number(json.triangleCount || 0);
    const pos = json.positions || [];
    const norm = json.normals || [];
    if (triCount <= 0 || pos.length < triCount * 9) return null;
    const tris = new Float32Array(triCount * 12);
    for (let i = 0; i < triCount; i++) {
      const nb = i * 3;
      const pb = i * 9;
      const db = i * 12;
      tris[db] = Number(norm[nb] || 0);
      tris[db + 1] = Number(norm[nb + 1] || 0);
      tris[db + 2] = Number(norm[nb + 2] || 1);
      for (let k = 0; k < 9; k++) tris[db + 3 + k] = Number(pos[pb + k] || 0);
    }
    const minX = Number(json.minX || 0), maxX = Number(json.maxX || 0);
    const minY = Number(json.minY || 0), maxY = Number(json.maxY || 0);
    const minZ = Number(json.minZ || 0), maxZ = Number(json.maxZ || 0);
    return {
      tris,
      triCount,
      minX, maxX, minY, maxY, minZ, maxZ,
      sizeX: maxX - minX, sizeY: maxY - minY, sizeZ: maxZ - minZ
    };
  }

  function openSlicerModal() {
    appState.tab = 'slicer';
    renderChrome();
    renderActiveTab();
  }

  async function renderSlicerTab() {
    const s = S();
    const st = appState.slicer;
    if (!st.model3d && st.useCalibrationCube) {
      st.model3d = buildCalibrationCubeStlModel(20);
    }
    const main = document.getElementById('mainContent');
    if (!main) return;

    const loadStatus = async (preserveSlots = false) => {
      st.loading = true;
      st.loadError = '';
      try {
        const data = await apiJson('/api/slicer/status');
        st.status = data;
        if (data.snapshot) st.snapshot = Object.assign({}, st.snapshot, data.snapshot);
        if (Array.isArray(data.presets)) st.presets = data.presets;
        if (data.lastSettings && !st.initialized) {
          st.settings = Object.assign(defaultSlicerSettings(), data.lastSettings);
          st.primarySlotIndex = st.settings.primarySlotIndex ?? 0;
          st.useAceChangeToolMacro = !!st.settings.useAceChangeToolMacro;
        }
        if (!preserveSlots || st.slots.length === 0) {
          st.slots = (data.slots || []).map(sl => Object.assign({}, sl));
          st.multiExtruderActive = st.slots.filter(x => x.enabled).length > 1;
          if (!st.initialized) {
            st.useAceChangeToolMacro = !!(data.lastSettings?.useAceChangeToolMacro ?? st.snapshot.hasChangeToolMacro);
          }
        }
        st.initialized = true;
      } catch (err) {
        st.loadError = err.message || String(err);
      } finally {
        st.loading = false;
      }
    };

    const drawEmbeddedGcode = () => {
      const canvas = document.getElementById('slGcodeCanvas');
      if (!canvas || !canvas.isConnected || !st.gcodeData) return;
      const layers = st.gcodeData.layers || [];
      if (layers.length === 0) return;
      const rect = canvas.getBoundingClientRect();
      if (rect.width > 0 && rect.height > 0 && (canvas.width !== Math.round(rect.width) || canvas.height !== Math.round(rect.height))) {
        canvas.width = Math.round(rect.width);
        canvas.height = Math.round(rect.height);
      }
      const ctx = canvas.getContext('2d');
      ctx.clearRect(0, 0, canvas.width, canvas.height);

      const layerIdx = Math.max(0, Math.min(layers.length - 1, st.gcodeLayerIdx));
      st.gcodeLayerIdx = layerIdx;
      const cur = layers[layerIdx];
      const segs = cur.segs || [];
      const bMinX = st.snapshot.bedMinX ?? 0;
      const bMaxX = st.snapshot.bedMaxX ?? (bMinX + (st.snapshot.bedWidth || 270));
      const bMinY = st.snapshot.bedMinY ?? 0;
      const bMaxY = st.snapshot.bedMaxY ?? (bMinY + (st.snapshot.bedDepth || 270));
      const toolColors = st.slots.length > 0
        ? st.slots.map(sl => sl.colorCss || '#38bdf8')
        : ['#38bdf8', '#fb923c', '#34d399', '#c084fc', '#facc15', '#f472b6'];

      const zColorForRatio = (t) => {
        const r = Math.max(0, Math.min(1, t));
        if (r < 0.33) {
          const k = r / 0.33;
          return `rgb(${Math.round(56 + k * 20)},${Math.round(189 + k * 40)},${Math.round(248 - k * 80)})`;
        }
        if (r < 0.66) {
          const k = (r - 0.33) / 0.33;
          return `rgb(${Math.round(76 + k * 174)},${Math.round(229 - k * 35)},${Math.round(168 - k * 140)})`;
        }
        const k = (r - 0.66) / 0.34;
        return `rgb(${Math.round(250 - k * 6)},${Math.round(194 - k * 100)},${Math.round(28 + k * 154)})`;
      };

      if (st.gcodeViewMode === '3D') {
        const maxZ = Math.max(20, Number(layers[layers.length - 1]?.z || 20));
        const midX = (bMinX + bMaxX) / 2;
        const midY = (bMinY + bMaxY) / 2;
        const midZ = Math.min(maxZ * 0.4, 80);
        const span = Math.max(bMaxX - bMinX, bMaxY - bMinY, maxZ, 80);
        const effScale = (Math.min(canvas.width, canvas.height) * 0.62 / span) * st.gcodeZoom3d;
        const cy = Math.cos(st.gcodeYaw), sy_ = Math.sin(st.gcodeYaw);
        const cp = Math.cos(st.gcodePitch), sp = Math.sin(st.gcodePitch);
        const camDist = span * 2.8;
        const proj = (wx, wy, wz) => {
          const dx = wx - midX, dy = wy - midY, dz = wz - midZ;
          const x1 = dx * cy - dy * sy_, y1 = dx * sy_ + dy * cy;
          const y2 = y1 * cp - dz * sp, z2 = y1 * sp + dz * cp;
          const persp = camDist / Math.max(20, camDist + y2);
          return [canvas.width / 2 + x1 * effScale * persp, canvas.height * 0.56 - z2 * effScale * persp];
        };

        const [p0x, p0y] = proj(bMinX, bMinY, 0), [p1x, p1y] = proj(bMaxX, bMinY, 0);
        const [p2x, p2y] = proj(bMaxX, bMaxY, 0), [p3x, p3y] = proj(bMinX, bMaxY, 0);
        ctx.fillStyle = 'rgba(20, 30, 48, 0.72)';
        ctx.beginPath(); ctx.moveTo(p0x, p0y); ctx.lineTo(p1x, p1y); ctx.lineTo(p2x, p2y); ctx.lineTo(p3x, p3y); ctx.closePath(); ctx.fill();
        ctx.strokeStyle = '#334155'; ctx.lineWidth = 1.4; ctx.stroke();

        ctx.strokeStyle = 'rgba(51,65,85,0.45)';
        ctx.lineWidth = 1;
        ctx.beginPath();
        for (let gx = Math.ceil(bMinX / 50) * 50; gx < bMaxX; gx += 50) {
          const [ax, ay] = proj(gx, bMinY, 0), [bx, by] = proj(gx, bMaxY, 0);
          ctx.moveTo(ax, ay); ctx.lineTo(bx, by);
        }
        for (let gy = Math.ceil(bMinY / 50) * 50; gy < bMaxY; gy += 50) {
          const [ax, ay] = proj(bMinX, gy, 0), [bx, by] = proj(bMaxX, gy, 0);
          ctx.moveTo(ax, ay); ctx.lineTo(bx, by);
        }
        ctx.stroke();

        const startLi = st.gcodeShowGhost ? 0 : layerIdx;
        let estSegs = 0;
        for (let li = startLi; li < layerIdx; li++) estSegs += Math.floor((layers[li].segs || []).length / 6);
        const segSkip = estSegs > 16000 ? Math.ceil(estSegs / 16000) * 6 : 6;
        for (let li = startLi; li <= layerIdx; li++) {
          const lyr = layers[li];
          const lSegs = lyr.segs || [];
          const lz = Number(lyr.z || 0);
          const isCur = li === layerIdx;
          const step = isCur ? 6 : segSkip;
          if (st.gcodeColorByZ) {
            ctx.strokeStyle = zColorForRatio(lz / maxZ);
            ctx.lineWidth = isCur ? 2.2 : 1.15;
            ctx.beginPath();
            for (let i = 0; i + 5 < lSegs.length; i += step) {
              if (lSegs[i + 5] === 0) {
                const [ax, ay] = proj(lSegs[i], lSegs[i + 1], lz), [bx, by] = proj(lSegs[i + 2], lSegs[i + 3], lz);
                ctx.moveTo(ax, ay); ctx.lineTo(bx, by);
              }
            }
            ctx.stroke();
          } else {
            for (let t = 0; t < toolColors.length; t++) {
              let started = false;
              for (let i = 0; i + 5 < lSegs.length; i += step) {
                if (lSegs[i + 5] === 0 && (lSegs[i + 4] % toolColors.length) === t) {
                  if (!started) {
                    ctx.strokeStyle = toolColors[t];
                    ctx.globalAlpha = isCur ? 1.0 : 0.72;
                    ctx.lineWidth = isCur ? 2.2 : 1.15;
                    ctx.beginPath();
                    started = true;
                  }
                  const [ax, ay] = proj(lSegs[i], lSegs[i + 1], lz), [bx, by] = proj(lSegs[i + 2], lSegs[i + 3], lz);
                  ctx.moveTo(ax, ay); ctx.lineTo(bx, by);
                }
              }
              if (started) ctx.stroke();
            }
            ctx.globalAlpha = 1.0;
          }
        }
        if (st.gcodeShowTravel) {
          const lz = Number(cur.z || 0);
          ctx.strokeStyle = 'rgba(148,163,184,0.35)';
          ctx.lineWidth = 1;
          ctx.beginPath();
          for (let i = 0; i + 5 < segs.length; i += 6) {
            if (segs[i + 5] === 1) {
              const [ax, ay] = proj(segs[i], segs[i + 1], lz), [bx, by] = proj(segs[i + 2], segs[i + 3], lz);
              ctx.moveTo(ax, ay); ctx.lineTo(bx, by);
            }
          }
          ctx.stroke();
        }
      } else {
        const worldW = Math.max(50, bMaxX - bMinX), worldH = Math.max(50, bMaxY - bMinY);
        const pad = 20;
        const baseScale = Math.min((canvas.width - pad * 2) / worldW, (canvas.height - pad * 2) / worldH);
        const effScale = baseScale * st.gcodeZoom;
        const cx = canvas.width / 2 + st.gcodePanX, cy = canvas.height / 2 + st.gcodePanY;
        const midX = (bMinX + bMaxX) / 2, midY = (bMinY + bMaxY) / 2;
        const sx = (wx) => cx + (wx - midX) * effScale;
        const sy = (wy) => cy - (wy - midY) * effScale;

        ctx.strokeStyle = '#141c2b'; ctx.lineWidth = 1;
        for (let gx = Math.ceil(bMinX / 50) * 50; gx < bMaxX; gx += 50) {
          ctx.beginPath(); ctx.moveTo(sx(gx), sy(bMaxY)); ctx.lineTo(sx(gx), sy(bMinY)); ctx.stroke();
        }
        for (let gy = Math.ceil(bMinY / 50) * 50; gy < bMaxY; gy += 50) {
          ctx.beginPath(); ctx.moveTo(sx(bMinX), sy(gy)); ctx.lineTo(sx(bMaxX), sy(gy)); ctx.stroke();
        }
        ctx.strokeStyle = '#334155'; ctx.lineWidth = 1.5;
        ctx.strokeRect(sx(bMinX), sy(bMaxY), sx(bMaxX) - sx(bMinX), sy(bMinY) - sy(bMaxY));

        if (st.gcodeShowGhost && layerIdx > 0) {
          ctx.strokeStyle = 'rgba(148,163,184,0.16)';
          ctx.lineWidth = 1;
          const stepLayer = Math.max(1, Math.floor(layerIdx / 25));
          for (let li = 0; li < layerIdx; li += stepLayer) {
            const bSegs = layers[li].segs || [];
            const segStep = Math.max(1, Math.floor((bSegs.length / 6) / 300)) * 6;
            ctx.beginPath();
            for (let i = 0; i + 5 < bSegs.length; i += segStep) {
              if (bSegs[i + 5] === 0) { ctx.moveTo(sx(bSegs[i]), sy(bSegs[i + 1])); ctx.lineTo(sx(bSegs[i + 2]), sy(bSegs[i + 3])); }
            }
            ctx.stroke();
          }
        }
        if (st.gcodeShowTravel) {
          ctx.strokeStyle = 'rgba(100,116,139,0.32)'; ctx.lineWidth = 1; ctx.beginPath();
          for (let i = 0; i + 5 < segs.length; i += 6) {
            if (segs[i + 5] === 1) { ctx.moveTo(sx(segs[i]), sy(segs[i + 1])); ctx.lineTo(sx(segs[i + 2]), sy(segs[i + 3])); }
          }
          ctx.stroke();
        }
        for (let t = 0; t < toolColors.length; t++) {
          let started = false;
          for (let i = 0; i + 5 < segs.length; i += 6) {
            if (segs[i + 5] === 0 && (segs[i + 4] % toolColors.length) === t) {
              if (!started) {
                ctx.strokeStyle = toolColors[t];
                ctx.lineWidth = Math.min(3.5, 1.5 * Math.max(1, Math.min(2.5, st.gcodeZoom)));
                ctx.lineCap = 'round';
                ctx.beginPath();
                started = true;
              }
              ctx.moveTo(sx(segs[i]), sy(segs[i + 1])); ctx.lineTo(sx(segs[i + 2]), sy(segs[i + 3]));
            }
          }
          if (started) ctx.stroke();
        }
      }

      const slider = document.getElementById('slGcSlider');
      const infoEl = document.getElementById('slGcInfo');
      if (slider) slider.value = String(layerIdx);
      if (infoEl) infoEl.textContent = `${s.layerLabel || 'Vrstva'} ${layerIdx + 1}/${layers.length} • Z ${Number(cur.z).toFixed(2)} mm (${Math.round(segs.length / 6)} seg)`;
    };

    const drawBedModelPreview = () => {
      const canvas = document.getElementById('slModelCanvas');
      if (!canvas || !canvas.isConnected) return;
      const rect = canvas.getBoundingClientRect();
      if (rect.width > 0 && rect.height > 0 && (canvas.width !== Math.round(rect.width) || canvas.height !== Math.round(rect.height))) {
        canvas.width = Math.round(rect.width);
        canvas.height = Math.round(rect.height);
      }
      const ctx = canvas.getContext('2d');
      ctx.clearRect(0, 0, canvas.width, canvas.height);

      const bMinX = st.snapshot.bedMinX ?? 0;
      const bMinY = st.snapshot.bedMinY ?? 0;
      const bW = Math.max(50, st.snapshot.bedWidth ?? 270);
      const bD = Math.max(50, st.snapshot.bedDepth ?? 270);
      const bMaxX = bMinX + bW;
      const bMaxY = bMinY + bD;
      const bH = Math.max(50, st.snapshot.maxPrintHeight ?? 270);
      const midX = (bMinX + bMaxX) / 2;
      const midY = (bMinY + bMaxY) / 2;
      const span = Math.max(bW, bD, bH * 0.65);
      const effScale = (Math.min(canvas.width, canvas.height) * 0.6 / span) * st.zoom;

      const cy = Math.cos(st.yaw), sy_ = Math.sin(st.yaw);
      const cp = Math.cos(st.pitch), sp = Math.sin(st.pitch);
      const camDist = span * 3.0;

      const proj = (wx, wy, wz) => {
        const dx = wx - midX, dy = wy - midY, dz = wz - Math.min(45, bH * 0.15);
        const x1 = dx * cy - dy * sy_, y1 = dx * sy_ + dy * cy;
        const y2 = y1 * cp - dz * sp, z2 = y1 * sp + dz * cp;
        const persp = camDist / Math.max(30, camDist + y2);
        return [canvas.width / 2 + x1 * effScale * persp, canvas.height * 0.6 - z2 * effScale * persp, y2];
      };

      const c0 = proj(bMinX, bMinY, 0), c1 = proj(bMaxX, bMinY, 0), c2 = proj(bMaxX, bMaxY, 0), c3 = proj(bMinX, bMaxY, 0);
      ctx.fillStyle = 'rgba(20, 30, 48, 0.82)';
      ctx.beginPath(); ctx.moveTo(c0[0], c0[1]); ctx.lineTo(c1[0], c1[1]); ctx.lineTo(c2[0], c2[1]); ctx.lineTo(c3[0], c3[1]); ctx.closePath(); ctx.fill();
      ctx.strokeStyle = '#334155'; ctx.lineWidth = 1.5; ctx.stroke();

      ctx.strokeStyle = 'rgba(71, 85, 105, 0.45)';
      ctx.lineWidth = 1;
      ctx.beginPath();
      for (let gx = Math.ceil(bMinX / 50) * 50; gx < bMaxX; gx += 50) {
        const a = proj(gx, bMinY, 0), b = proj(gx, bMaxY, 0);
        ctx.moveTo(a[0], a[1]); ctx.lineTo(b[0], b[1]);
      }
      for (let gy = Math.ceil(bMinY / 50) * 50; gy < bMaxY; gy += 50) {
        const a = proj(bMinX, gy, 0), b = proj(bMaxX, gy, 0);
        ctx.moveTo(a[0], a[1]); ctx.lineTo(b[0], b[1]);
      }
      ctx.stroke();

      const t0 = proj(bMinX, bMinY, bH), t1 = proj(bMaxX, bMinY, bH), t2 = proj(bMaxX, bMaxY, bH), t3 = proj(bMinX, bMaxY, bH);
      ctx.strokeStyle = 'rgba(51,65,85,0.35)';
      ctx.beginPath();
      ctx.moveTo(c0[0], c0[1]); ctx.lineTo(t0[0], t0[1]);
      ctx.moveTo(c1[0], c1[1]); ctx.lineTo(t1[0], t1[1]);
      ctx.moveTo(c2[0], c2[1]); ctx.lineTo(t2[0], t2[1]);
      ctx.moveTo(c3[0], c3[1]); ctx.lineTo(t3[0], t3[1]);
      ctx.moveTo(t0[0], t0[1]); ctx.lineTo(t1[0], t1[1]); ctx.lineTo(t2[0], t2[1]); ctx.lineTo(t3[0], t3[1]); ctx.closePath();
      ctx.stroke();

      if (st.multiExtruderActive && st.settings.wipeTowerEnabled) {
        const wtw = Math.max(25, Math.min(80, st.settings.wipeTowerWidth || 50));
        const wx1 = bMaxX - 18, wx0 = wx1 - wtw, wy1 = bMaxY - 18, wy0 = wy1 - 24;
        const p0 = proj(wx0, wy0, 0), p1 = proj(wx1, wy0, 0), p2 = proj(wx1, wy1, 0), p3 = proj(wx0, wy1, 0);
        ctx.fillStyle = 'rgba(251, 146, 60, 0.25)';
        ctx.strokeStyle = '#fb923c';
        ctx.beginPath(); ctx.moveTo(p0[0], p0[1]); ctx.lineTo(p1[0], p1[1]); ctx.lineTo(p2[0], p2[1]); ctx.lineTo(p3[0], p3[1]); ctx.closePath();
        ctx.fill(); ctx.stroke();
      }

      const mdl = st.model3d;
      let outOfBounds = false;
      const dimEl = document.getElementById('slModelDims');
      const oobEl = document.getElementById('slOobWarn');

      if (mdl && mdl.tris) {
        const rad = (st.rotationZDeg * Math.PI) / 180;
        const cr = Math.cos(rad), sr = Math.sin(rad);
        const sc = Math.max(0.05, Number(st.scale) || 1);
        const mir = st.mirrorX ? -1 : 1;
        const safeCopies = Math.max(1, Math.min(25, Math.round(Number(st.copies) || 1)));
        const tris = mdl.tris;

        // First compute single transformed footprint bounds
        let sMinX = Infinity, sMaxX = -Infinity, sMinY = Infinity, sMaxY = -Infinity, sMaxZ = 0;
        const rotTris = new Float32Array(mdl.triCount * 10); // light + 9 coords
        for (let i = 0; i < mdl.triCount; i++) {
          const b = i * 12;
          const rnx = (tris[b] * mir) * cr - tris[b + 1] * sr;
          const rny = (tris[b] * mir) * sr + tris[b + 1] * cr;
          const rnz = tris[b + 2];
          const light = Math.max(0.28, Math.min(1.0, 0.45 + (rnx * 0.25 - rny * 0.35 + rnz * 0.7) * 0.45));
          const db = i * 10;
          rotTris[db] = light;
          for (let k = 0; k < 3; k++) {
            const lx = tris[b + 3 + k * 3] * sc * mir;
            const ly = tris[b + 4 + k * 3] * sc;
            const lz = tris[b + 5 + k * 3] * sc;
            const rx = lx * cr - ly * sr;
            const ry = lx * sr + ly * cr;
            rotTris[db + 1 + k * 3] = rx;
            rotTris[db + 2 + k * 3] = ry;
            rotTris[db + 3 + k * 3] = lz;
            if (rx < sMinX) sMinX = rx; if (rx > sMaxX) sMaxX = rx;
            if (ry < sMinY) sMinY = ry; if (ry > sMaxY) sMaxY = ry;
            if (lz > sMaxZ) sMaxZ = lz;
          }
        }

        const itemW = Math.max(2, sMaxX - sMinX);
        const itemD = Math.max(2, sMaxY - sMinY);
        const spacing = 8;
        const cols = Math.max(1, Math.ceil(Math.sqrt(safeCopies)));
        const rows = Math.max(1, Math.ceil(safeCopies / cols));
        const gridW = cols * itemW + (cols - 1) * spacing;
        const gridD = rows * itemD + (rows - 1) * spacing;
        const baseCX = midX + (Number(st.offsetX) || 0);
        const baseCY = midY + (Number(st.offsetY) || 0);

        const primarySlot = st.slots.find(sl => sl.slotIndex === st.primarySlotIndex) || st.slots[0];
        const baseCss = primarySlot?.colorCss || '#38bdf8';
        const rgb = parseInt(baseCss.replace('#', ''), 16) || 0x38bdf8;
        const baseR = (rgb >> 16) & 255, baseG = (rgb >> 8) & 255, baseB = rgb & 255;

        const trisToDraw = [];
        const triSkip = safeCopies > 4 && mdl.triCount > 2500 ? Math.ceil((mdl.triCount * safeCopies) / 10000) : 1;
        let allMinX = Infinity, allMaxX = -Infinity, allMinY = Infinity, allMaxY = -Infinity;

        for (let c = 0; c < safeCopies; c++) {
          const col = c % cols;
          const row = Math.floor(c / cols);
          const cxM = baseCX - gridW * 0.5 + col * (itemW + spacing) + itemW * 0.5;
          const cyM = baseCY - gridD * 0.5 + row * (itemD + spacing) + itemD * 0.5;
          allMinX = Math.min(allMinX, cxM + sMinX);
          allMaxX = Math.max(allMaxX, cxM + sMaxX);
          allMinY = Math.min(allMinY, cyM + sMinY);
          allMaxY = Math.max(allMaxY, cyM + sMaxY);

          for (let i = 0; i < mdl.triCount; i += triSkip) {
            const db = i * 10;
            const p0 = proj(cxM + rotTris[db + 1], cyM + rotTris[db + 2], rotTris[db + 3]);
            const p1 = proj(cxM + rotTris[db + 4], cyM + rotTris[db + 5], rotTris[db + 6]);
            const p2 = proj(cxM + rotTris[db + 7], cyM + rotTris[db + 8], rotTris[db + 9]);
            trisToDraw.push({
              pts: [p0[0], p0[1], p1[0], p1[1], p2[0], p2[1]],
              depth: (p0[2] + p1[2] + p2[2]) / 3,
              light: rotTris[db]
            });
          }
        }

        trisToDraw.sort((a, b) => b.depth - a.depth);
        if (st.wireframe) {
          ctx.strokeStyle = baseCss;
          ctx.lineWidth = 0.85;
          ctx.beginPath();
          for (const t of trisToDraw) {
            ctx.moveTo(t.pts[0], t.pts[1]); ctx.lineTo(t.pts[2], t.pts[3]); ctx.lineTo(t.pts[4], t.pts[5]); ctx.closePath();
          }
          ctx.stroke();
        } else {
          for (const t of trisToDraw) {
            const r = Math.min(255, Math.round(baseR * t.light));
            const g = Math.min(255, Math.round(baseG * t.light));
            const bl = Math.min(255, Math.round(baseB * t.light));
            ctx.fillStyle = `rgb(${r},${g},${bl})`;
            ctx.strokeStyle = `rgba(${r},${g},${bl},0.85)`;
            ctx.lineWidth = 0.5;
            ctx.beginPath();
            ctx.moveTo(t.pts[0], t.pts[1]); ctx.lineTo(t.pts[2], t.pts[3]); ctx.lineTo(t.pts[4], t.pts[5]); ctx.closePath();
            ctx.fill(); ctx.stroke();
          }
        }
        outOfBounds = allMinX < bMinX || allMaxX > bMaxX || allMinY < bMinY || allMaxY > bMaxY || sMaxZ > bH;
        if (dimEl) dimEl.textContent = `${itemW.toFixed(1)} × ${itemD.toFixed(1)} × ${sMaxZ.toFixed(1)} mm • ${safeCopies}× (${mdl.triCount} tris)`;
      } else {
        if (dimEl) dimEl.textContent = `${st.fileName} (Náhled 3D nedostupný – slicování Orca CLI funguje pro STL/3MF/OBJ/STEP)`;
      }
      if (oobEl) oobEl.classList.toggle('hidden', !outOfBounds);
    };

    const loadSliceGcodePreview = async (jobId) => {
      st.gcodeLoading = true;
      st.gcodeError = '';
      renderTabContent();
      try {
        const data = await apiJson(`/api/slicer/gcode-preview?jobId=${encodeURIComponent(jobId)}`);
        st.gcodeData = data;
        const len = (data.layers || []).length;
        st.gcodeLayerIdx = st.gcodeViewMode === '3D' && len > 0 ? len - 1 : 0;
      } catch (err) {
        st.gcodeError = err.message || String(err);
      } finally {
        st.gcodeLoading = false;
        renderTabContent();
      }
    };

    const syncSettingsFromInputs = () => {
      const val = (id) => main.querySelector('#' + id)?.value;
      const chk = (id) => main.querySelector('#' + id)?.checked;
      const set = st.settings;
      if (val('slLayerH') != null) set.layerHeight = Number(val('slLayerH')) || 0.2;
      if (val('slFirstH') != null) set.firstLayerHeight = Number(val('slFirstH')) || 0.25;
      if (val('slLineW') != null) set.lineWidth = Number(val('slLineW')) || 0.42;
      if (val('slOuterLineW') != null) set.outerWallLineWidth = Number(val('slOuterLineW')) || 0.42;
      if (val('slWallGen') != null) set.wallGenerator = val('slWallGen');
      if (val('slSeamPos') != null) set.seamPosition = val('slSeamPos');
      if (val('slIroning') != null) set.ironingType = val('slIroning');
      if (val('slElephant') != null) set.elephantFootComp = Math.max(0, Number(val('slElephant')) || 0);

      if (val('slWalls') != null) set.perimeters = Math.max(1, Number(val('slWalls')) || 2);
      if (val('slTopLayers') != null) set.topSolidLayers = Math.max(0, Number(val('slTopLayers')) || 4);
      if (val('slBotLayers') != null) set.bottomSolidLayers = Math.max(0, Number(val('slBotLayers')) || 4);
      if (val('slWallSeq') != null) set.wallSequence = val('slWallSeq');
      if (val('slInfill') != null) set.fillDensity = Math.max(0, Math.min(1, (Number(val('slInfill')) || 0) / 100));
      if (val('slPattern') != null) set.fillPattern = val('slPattern');

      if (val('slSpeed') != null) set.printSpeed = Number(val('slSpeed')) || 180;
      if (val('slOuterSpRatio') != null) set.outerWallSpeedRatio = Math.max(0.2, Math.min(1.5, (Number(val('slOuterSpRatio')) || 78) / 100));
      if (val('slTravel') != null) set.travelSpeed = Number(val('slTravel')) || 350;
      if (val('slFirstSp') != null) set.firstLayerSpeed = Number(val('slFirstSp')) || 50;
      if (val('slRetract') != null) set.retractLength = Math.max(0, Number(val('slRetract')) || 0);
      if (val('slRetractSp') != null) set.retractSpeed = Number(val('slRetractSp')) || 45;
      if (val('slZHop') != null) set.zHop = Math.max(0, Number(val('slZHop')) || 0);

      if (val('slSupport') != null) {
        const sup = val('slSupport');
        set.supportEnabled = sup !== 'none';
        if (sup !== 'none') set.supportType = sup;
      }
      if (val('slSupAngle') != null) set.supportAngle = Number(val('slSupAngle')) || 45;
      if (chk('slSupPlateOnly') != null) set.supportOnBuildPlateOnly = chk('slSupPlateOnly');
      if (val('slSupIntLayers') != null) set.supportInterfaceTopLayers = Math.max(0, Number(val('slSupIntLayers')) || 0);
      if (val('slBrim') != null) set.brimWidth = Math.max(0, Number(val('slBrim')) || 0);
      if (val('slBrimType') != null) set.brimType = val('slBrimType');
      if (val('slSkirt') != null) set.skirtLoops = Math.max(0, Number(val('slSkirt')) || 0);

      if (chk('slWipeEn') != null) set.wipeTowerEnabled = chk('slWipeEn');
      if (val('slWipeW') != null) set.wipeTowerWidth = Number(val('slWipeW')) || 50;
      if (val('slFlushMult') != null) set.flushMultiplier = Number(val('slFlushMult')) || 1.0;

      if (chk('slLabelObj') != null) set.labelObjects = chk('slLabelObj');
      if (val('slStartGcode') != null) set.startGcodeTemplate = val('slStartGcode');
      if (val('slEndGcode') != null) set.endGcodeTemplate = val('slEndGcode');
      if (val('slChangeGcode') != null) set.changeFilamentGcode = val('slChangeGcode');
    };

    const renderCategoryPanel = () => {
      const set = st.settings;
      const activeSlots = st.slots.filter(x => x.enabled);
      switch (st.activeCategory) {
        case 'quality':
          return `
            <div class="row">
              <div class="field"><label>Výška vrstvy (mm)</label><input class="input" type="number" step="0.02" min="0.06" max="0.4" id="slLayerH" value="${set.layerHeight}"/></div>
              <div class="field"><label>1. vrstva (mm)</label><input class="input" type="number" step="0.02" min="0.1" max="0.45" id="slFirstH" value="${set.firstLayerHeight}"/></div>
            </div>
            <div class="row">
              <div class="field"><label>Šířka čáry (mm)</label><input class="input" type="number" step="0.02" min="0.2" max="1.2" id="slLineW" value="${set.lineWidth}"/></div>
              <div class="field"><label>Vnější stěna (mm)</label><input class="input" type="number" step="0.02" min="0.2" max="1.2" id="slOuterLineW" value="${set.outerWallLineWidth}"/></div>
            </div>
            <div class="row">
              <div class="field"><label>Generátor stěn</label>
                <select class="select" id="slWallGen">
                  <option value="classic" ${set.wallGenerator === 'classic' ? 'selected' : ''}>Classic</option>
                  <option value="arachne" ${set.wallGenerator === 'arachne' ? 'selected' : ''}>Arachne</option>
                </select>
              </div>
              <div class="field"><label>Pozice švu (Seam)</label>
                <select class="select" id="slSeamPos">
                  ${['aligned', 'nearest', 'back', 'random'].map(v => `<option value="${v}" ${set.seamPosition === v ? 'selected' : ''}>${v}</option>`).join('')}
                </select>
              </div>
            </div>
            <div class="row">
              <div class="field"><label>Žehlení (Ironing)</label>
                <select class="select" id="slIroning">
                  <option value="no ironing" ${set.ironingType === 'no ironing' ? 'selected' : ''}>Vypnuto</option>
                  <option value="top" ${set.ironingType === 'top' ? 'selected' : ''}>Horní plochy</option>
                  <option value="topmost" ${set.ironingType === 'topmost' ? 'selected' : ''}>Nejvyšší plocha</option>
                  <option value="all" ${set.ironingType === 'all' ? 'selected' : ''}>Všechny plochy</option>
                </select>
              </div>
              <div class="field"><label>Sloní noha (mm)</label><input class="input" type="number" step="0.05" min="0" max="1" id="slElephant" value="${set.elephantFootComp}"/></div>
            </div>
          `;
        case 'strength':
          return `
            <div class="row">
              <div class="field"><label>Počet stěn (Perimetry)</label><input class="input" type="number" min="1" max="12" id="slWalls" value="${set.perimeters}"/></div>
              <div class="field"><label>Horní vrstvy</label><input class="input" type="number" min="0" max="20" id="slTopLayers" value="${set.topSolidLayers}"/></div>
              <div class="field"><label>Spodní vrstvy</label><input class="input" type="number" min="0" max="20" id="slBotLayers" value="${set.bottomSolidLayers}"/></div>
            </div>
            <div class="row">
              <div class="field"><label>Pořadí stěn</label>
                <select class="select" id="slWallSeq">
                  <option value="inner wall/outer wall" ${set.wallSequence === 'inner wall/outer wall' ? 'selected' : ''}>Vnitřní → Vnější</option>
                  <option value="outer wall/inner wall" ${set.wallSequence === 'outer wall/inner wall' ? 'selected' : ''}>Vnější → Vnitřní</option>
                </select>
              </div>
              <div class="field"><label>Hustota výplně (%)</label><input class="input" type="number" min="0" max="100" id="slInfill" value="${Math.round(set.fillDensity * 100)}"/></div>
              <div class="field"><label>Vzor výplně</label>
                <select class="select" id="slPattern">
                  ${['gyroid', 'grid', 'rectilinear', 'cubic', 'triangles', 'honeycomb'].map(pt => `<option value="${pt}" ${set.fillPattern === pt ? 'selected' : ''}>${pt}</option>`).join('')}
                </select>
              </div>
            </div>
          `;
        case 'speed':
          return `
            <div class="row">
              <div class="field"><label>Tisková rychlost (mm/s)</label><input class="input" type="number" min="20" max="500" id="slSpeed" value="${set.printSpeed}"/></div>
              <div class="field"><label>Vnější stěna (%)</label><input class="input" type="number" min="20" max="150" id="slOuterSpRatio" value="${Math.round((set.outerWallSpeedRatio ?? 0.78) * 100)}"/></div>
            </div>
            <div class="row">
              <div class="field"><label>Přejezd (mm/s)</label><input class="input" type="number" min="50" max="800" id="slTravel" value="${set.travelSpeed}"/></div>
              <div class="field"><label>1. vrstva (mm/s)</label><input class="input" type="number" min="10" max="150" id="slFirstSp" value="${set.firstLayerSpeed}"/></div>
            </div>
            <div class="row">
              <div class="field"><label>Retrakce (mm)</label><input class="input" type="number" step="0.1" min="0" max="10" id="slRetract" value="${set.retractLength}"/></div>
              <div class="field"><label>Rychlost retrakce (mm/s)</label><input class="input" type="number" min="10" max="120" id="slRetractSp" value="${set.retractSpeed}"/></div>
              <div class="field"><label>Z-Hop (mm)</label><input class="input" type="number" step="0.1" min="0" max="3" id="slZHop" value="${set.zHop}"/></div>
            </div>
          `;
        case 'support':
          return `
            <div class="row">
              <div class="field"><label>Typ podpor</label>
                <select class="select" id="slSupport">
                  <option value="none" ${!set.supportEnabled ? 'selected' : ''}>Vypnuto</option>
                  <option value="normal" ${set.supportEnabled && set.supportType === 'normal' ? 'selected' : ''}>Normální (Grid)</option>
                  <option value="tree" ${set.supportEnabled && set.supportType === 'tree' ? 'selected' : ''}>Stromové (Tree)</option>
                </select>
              </div>
              <div class="field"><label>Práh převisu (°)</label><input class="input" type="number" min="10" max="80" id="slSupAngle" value="${set.supportAngle}"/></div>
              <div class="field"><label>Interface vrstvy</label><input class="input" type="number" min="0" max="8" id="slSupIntLayers" value="${set.supportInterfaceTopLayers}"/></div>
            </div>
            <label class="switch"><input type="checkbox" id="slSupPlateOnly" ${set.supportOnBuildPlateOnly ? 'checked' : ''}/><span>Podpory pouze z podložky</span></label>
            <div class="row">
              <div class="field"><label>Brim šířka (mm)</label><input class="input" type="number" step="1" min="0" max="30" id="slBrim" value="${set.brimWidth}"/></div>
              <div class="field"><label>Brim typ</label>
                <select class="select" id="slBrimType">
                  <option value="auto" ${set.brimType === 'auto' ? 'selected' : ''}>Auto</option>
                  <option value="outer_only" ${set.brimType === 'outer_only' ? 'selected' : ''}>Jen vnější</option>
                  <option value="inner_only" ${set.brimType === 'inner_only' ? 'selected' : ''}>Jen vnitřní</option>
                  <option value="no_brim" ${set.brimType === 'no_brim' ? 'selected' : ''}>Bez brimu</option>
                </select>
              </div>
              <div class="field"><label>Skirt smyčky</label><input class="input" type="number" min="0" max="10" id="slSkirt" value="${set.skirtLoops}"/></div>
            </div>
          `;
        case 'multi':
          return `
            <label class="switch"><input type="checkbox" id="slWipeEn" ${set.wipeTowerEnabled ? 'checked' : ''}/><span>Čisticí věž (Prime Tower) pro multi-filament (${activeSlots.length} aktivních slotů)</span></label>
            <div class="row">
              <div class="field"><label>Šířka čisticí věže (mm)</label><input class="input" type="number" min="25" max="80" id="slWipeW" value="${set.wipeTowerWidth}"/></div>
              <div class="field"><label>Flush multiplier</label><input class="input" type="number" step="0.1" min="0.2" max="3" id="slFlushMult" value="${set.flushMultiplier}"/></div>
            </div>
            <div class="subtext">Režim podávání: <strong>${esc(st.snapshot.feedMode)}</strong> • Primární slot: <strong>${esc(st.slots.find(x => x.slotIndex === st.primarySlotIndex)?.sourceLabel || ('T' + st.primarySlotIndex))}</strong></div>
          `;
        case 'gcode':
          return `
            <label class="switch"><input type="checkbox" id="slLabelObj" ${set.labelObjects ? 'checked' : ''}/><span>Exclude Object popisky (Klipper label_objects)</span></label>
            <div class="field"><label>Start G-code (volitelné přepsání)</label>
              <textarea class="input slicer-gcode-textarea" id="slStartGcode" placeholder="Výchozí PRINT_START z hardwaru...">${esc(set.startGcodeTemplate || '')}</textarea>
            </div>
            <div class="field"><label>End G-code (volitelné přepsání)</label>
              <textarea class="input slicer-gcode-textarea" id="slEndGcode" placeholder="Výchozí PRINT_END z hardwaru...">${esc(set.endGcodeTemplate || '')}</textarea>
            </div>
            <div class="field"><label>Výměna filamentu G-code (volitelné)</label>
              <textarea class="input slicer-gcode-textarea" id="slChangeGcode" placeholder="Např. ACE_CHANGE_TOOL TOOL=[next_extruder]">${esc(set.changeFilamentGcode || '')}</textarea>
            </div>
          `;
      }
      return '';
    };

    const renderTabContent = () => {
      const binaryOk = !!st.status?.binaryAvailable;
      const cats = [
        ['quality', s.slicerCatQuality || 'Kvalita'],
        ['strength', s.slicerCatStrength || 'Síla'],
        ['speed', s.slicerCatSpeed || 'Rychlost'],
        ['support', s.slicerCatSupport || 'Podpory'],
        ['multi', s.slicerCatMulti || 'Multimateriál'],
        ['gcode', s.slicerCatGcode || 'G-code']
      ];

      main.innerHTML = `
        <div class="col-stack">
          <div class="card col-stack" style="padding:10px 14px;border-color:${binaryOk ? 'rgba(52,211,153,0.35)' : 'rgba(248,113,113,0.45)'}">
            <div class="row-between" style="flex-wrap:wrap;gap:8px">
              <div>
                <strong>🔪 ${esc(s.orcaSlicerTitle || 'Orca Slicer (Multi-ACE & Profily)')}</strong>
                <div class="subtext">${binaryOk ? '✅ ' + esc(st.status?.version || 'OrcaSlicer CLI') : '⚠️ ' + esc(s.orcaBinaryMissing || 'OrcaSlicer CLI nenalezen')} • ${esc(st.snapshot.printerName)}</div>
              </div>
              <div class="row" style="flex:1;max-width:520px;min-width:240px">
                <input class="input" id="slCliPathInput" placeholder="${esc(s.orcaBinaryPath || 'Cesta k orca-slicer CLI')}" value="${esc(st.status?.configuredPath || st.status?.binaryPath || '')}" style="flex:1"/>
                <button class="btn btn-sm btn-tonal" id="slSaveCliPath">${esc(s.save || 'Uložit')}</button>
                <button class="btn btn-sm" id="slBtnRefreshStatus">${esc(s.slicerSyncBtn || 'Synchronizovat')}</button>
              </div>
            </div>
            ${st.loadError ? `<div class="banner-error">${esc(st.loadError)}</div>` : ''}
          </div>

          <div class="slicer-workspace">
            <div class="slicer-left-pane">
              <div class="card col-stack">
                <div class="row-between">
                  <h4 class="card-title">${esc(s.slicerPresetsTitle || 'Presety & Profily')}</h4>
                  <span class="subtext">${st.presets.length} uložených</span>
                </div>
                <div class="row">
                  <select class="select" id="slPresetSelect" style="flex:1">
                    <option value="">-- Vybrat uložený preset --</option>
                    ${st.presets.map(p => `<option value="${esc(p.id)}" ${p.id === st.selectedPresetId ? 'selected' : ''}>${esc(p.name)}${p.printerKey ? ` (${esc(p.printerKey)})` : ''}</option>`).join('')}
                  </select>
                  <button class="btn btn-sm btn-tonal" id="slPresetLoad">Načíst</button>
                  <button class="btn btn-sm btn-danger-soft" id="slPresetDel" ${st.selectedPresetId ? '' : 'disabled'}>✕</button>
                </div>
                <div class="row">
                  <input class="input" id="slPresetName" placeholder="Název nového presetu..." value="${esc(st.presets.find(p => p.id === st.selectedPresetId)?.name || '')}" style="flex:1"/>
                  <button class="btn btn-sm btn-primary" id="slPresetSave">${esc(s.slicerSavePreset || 'Uložit preset')}</button>
                </div>
                <div class="col-stack" style="gap:6px">
                  <div class="row-between file-row" style="padding:7px 10px">
                    <div class="file-meta"><div class="file-name">Tiskárna (Machine)</div><div class="subtext">${esc(st.machineProfile?.name || st.settings.machineProfileName || 'Klipper Hardware Sync')}</div></div>
                    <button class="btn btn-sm btn-tonal" id="slPickMachine">${esc(s.slicerBrowseProfiles || 'GitHub')}</button>
                  </div>
                  <div class="row-between file-row" style="padding:7px 10px">
                    <div class="file-meta"><div class="file-name">Proces tisku (Process)</div><div class="subtext">${esc(st.processProfile?.name || st.settings.processProfileName || 'Vlastní parametry')}</div></div>
                    <button class="btn btn-sm btn-tonal" id="slPickProcess">${esc(s.slicerBrowseProfiles || 'GitHub')}</button>
                  </div>
                </div>
              </div>

              <div class="card col-stack">
                <div class="row-between">
                  <h4 class="card-title">${esc(s.slicerModelSection || '3D Model & Podložka')}</h4>
                  <span class="subtext">${esc(st.fileName)}</span>
                </div>
                <div class="row">
                  <label class="btn btn-sm btn-primary" style="cursor:pointer">
                    ${esc(s.slicerPickModel || 'Vybrat STL / 3MF / OBJ')}
                    <input type="file" id="slPickModelFile" accept=".stl,.3mf,.obj,.step,.stp" class="hidden"/>
                  </label>
                  <button class="btn btn-sm" id="slUseCube">${esc(s.slicerCalibCube || 'Kostka 20 mm')}</button>
                </div>
                <div class="row">
                  <div class="field"><label>Měřítko (${Math.round(st.scale * 100)}%)</label><input class="input" type="number" step="0.05" min="0.1" max="5" id="slScale" value="${st.scale}"/></div>
                  <div class="field"><label>Rotace Z (°)</label><input class="input" type="number" step="15" id="slRotZ" value="${st.rotationZDeg}"/></div>
                  <div class="field"><label>${esc(s.slicerCopies || 'Kopie')}</label><input class="input" type="number" min="1" max="25" id="slCopies" value="${st.copies}"/></div>
                </div>
                <div class="row">
                  <div class="field"><label>Posun X (mm)</label><input class="input" type="number" step="5" id="slOffsetX" value="${st.offsetX}"/></div>
                  <div class="field"><label>Posun Y (mm)</label><input class="input" type="number" step="5" id="slOffsetY" value="${st.offsetY}"/></div>
                  <div class="field"><label>Výstupní G-code</label><input class="input" id="slOutName" value="${esc(st.outputName)}"/></div>
                </div>
                <div class="row" style="gap:6px;flex-wrap:wrap">
                  ${[0.5, 1.0, 1.5, 2.0].map(sc => `<button class="chip ${Math.abs(st.scale - sc) < 0.01 ? 'active' : ''}" data-sl-scale="${sc}">${Math.round(sc * 100)}%</button>`).join('')}
                  <button class="btn btn-sm" id="slRotPlus45">+45° Z</button>
                  <label class="switch"><input type="checkbox" id="slMirrorX" ${st.mirrorX ? 'checked' : ''}/><span>${esc(s.slicerMirrorX || 'Zrcadlit X')}</span></label>
                  <label class="switch"><input type="checkbox" id="slCenterBed" ${st.centerOnBed ? 'checked' : ''}/><span>${esc(s.slicerCenterBed || 'Vystředit')}</span></label>
                </div>
              </div>

              <div class="card col-stack">
                <div class="row-between">
                  <h4 class="card-title">Hardware & Multi-ACE / Hlavy</h4>
                  <span class="chip chip-success">${esc(st.snapshot.feedMode || 'SINGLE_EXTRUDER')}</span>
                </div>
                <div class="subtext">Podložka: ${Math.round(st.snapshot.bedWidth)} × ${Math.round(st.snapshot.bedDepth)} × ${Math.round(st.snapshot.maxPrintHeight)} mm • Tryska ${st.snapshot.nozzleDiameter} mm</div>
                <div class="row">
                  <label class="switch"><input type="checkbox" id="slMultiExtruder" ${st.multiExtruderActive ? 'checked' : ''}/><span>Multi-filament / Multi-extruder</span></label>
                  <label class="switch"><input type="checkbox" id="slAceMacro" ${st.useAceChangeToolMacro ? 'checked' : ''}/><span>ACE_CHANGE_TOOL makro</span></label>
                </div>
                <div class="col-stack" style="max-height:230px;overflow-y:auto">
                  ${st.slots.map((slot, idx) => `
                    <div class="file-row" style="padding:7px 9px;gap:6px;flex-wrap:wrap">
                      <input type="checkbox" data-slot-en="${idx}" ${slot.enabled ? 'checked' : ''}/>
                      <input type="color" data-slot-col="${idx}" value="${esc(slot.colorCss || '#1E88E5')}" style="width:26px;height:26px;border:none;background:none;padding:0;cursor:pointer"/>
                      <div style="min-width:100px;flex:1">
                        <div class="file-name">${esc(slot.sourceLabel || `T${slot.slotIndex}`)}</div>
                        <div class="subtext">${esc(slot.toolCommand)}${slot.profileName ? ' • ' + esc(slot.profileName) : ''}</div>
                      </div>
                      <input class="input" data-slot-mat="${idx}" value="${esc(slot.material)}" style="width:68px" title="Materiál"/>
                      <input class="input" type="number" data-slot-noz="${idx}" value="${slot.nozzleTemp}" style="width:62px" title="Tryska °C"/>
                      <input class="input" type="number" data-slot-bed="${idx}" value="${slot.bedTemp}" style="width:58px" title="Podložka °C"/>
                      <button class="chip ${st.primarySlotIndex === slot.slotIndex ? 'active' : ''}" data-slot-pri="${slot.slotIndex}">Primary</button>
                      <button class="btn btn-sm" data-slot-gh="${idx}">GitHub</button>
                    </div>
                  `).join('')}
                </div>
              </div>

              <div class="card col-stack">
                <div class="slicer-cat-tabs">
                  ${cats.map(([cid, label]) => `<button class="chip ${st.activeCategory === cid ? 'active' : ''}" data-sl-cat="${cid}">${esc(label)}</button>`).join('')}
                </div>
                ${renderCategoryPanel()}
              </div>
            </div>

            <div class="slicer-right-pane">
              <div class="card col-stack">
                <div class="row-between" style="flex-wrap:wrap;gap:8px">
                  <div class="row" style="gap:6px">
                    <button class="chip ${st.viewportMode === 'model' ? 'active' : ''}" id="slVpModel">🧱 ${esc(s.slicerViewportModel || '3D Podložka')}</button>
                    <button class="chip ${st.viewportMode === 'gcode' ? 'active' : ''}" id="slVpGcode" ${st.sliceResult ? '' : 'disabled'}>🧵 ${esc(s.slicerViewportGcode || 'Náhled dráhy (2D/3D)')}</button>
                  </div>
                  <span class="subtext" id="slModelDims"></span>
                </div>

                ${st.viewportMode === 'model' ? `
                  <div class="slicer-canvas-wrap">
                    <canvas id="slModelCanvas" width="760" height="460" style="width:100%;height:440px;display:block;cursor:grab;touch-action:none"></canvas>
                    <div class="row" style="position:absolute;top:8px;left:8px;gap:4px">
                      <button class="btn btn-sm" id="slCamIso">Iso</button>
                      <button class="btn btn-sm" id="slCamTop">Top</button>
                      <button class="btn btn-sm" id="slCamFront">Front</button>
                      <button class="chip ${st.wireframe ? 'active' : ''}" id="slCamWire">${esc(s.slicerWireframe || 'Wire')}</button>
                    </div>
                    <div class="row" style="position:absolute;top:8px;right:8px;gap:4px">
                      <button class="btn btn-sm" id="slCamZoomIn">+</button>
                      <button class="btn btn-sm" id="slCamZoomOut">−</button>
                    </div>
                  </div>
                  <div id="slOobWarn" class="banner-error hidden" style="padding:8px 10px">${esc(s.slicerOutOfBounds || 'Pozor: model přesahuje hranice podložky!')}</div>
                ` : `
                  ${st.gcodeLoading ? `<div class="card subtext" style="text-align:center;padding:60px">${esc(s.gcodeLoading || 'Načítám G-code dráhy...')}</div>` :
                    st.gcodeError ? `<div class="banner-error">${esc(st.gcodeError)}</div>` :
                    st.gcodeData && (st.gcodeData.layers || []).length > 0 ? `
                      <div class="slicer-canvas-wrap">
                        <canvas id="slGcodeCanvas" width="760" height="460" style="width:100%;height:440px;display:block;cursor:grab;touch-action:none"></canvas>
                        <div class="row" style="position:absolute;top:8px;left:8px;gap:4px">
                          <button class="chip ${st.gcodeViewMode === '2D' ? 'active' : ''}" id="slGcMode2D">2D</button>
                          <button class="chip ${st.gcodeViewMode === '3D' ? 'active' : ''}" id="slGcMode3D">3D</button>
                        </div>
                        <div class="row" style="position:absolute;top:8px;right:8px;gap:4px">
                          <button class="btn btn-sm" id="slGcZoomIn">+</button>
                          <button class="btn btn-sm" id="slGcZoomOut">−</button>
                          <button class="btn btn-sm" id="slGcReset">↺</button>
                        </div>
                      </div>
                      <div class="row-between"><strong id="slGcInfo" style="font-size:13px"></strong>
                        <div class="row" style="gap:6px">
                          <button class="chip ${st.gcodeShowTravel ? 'active' : ''}" id="slGcTravel">${esc(s.gcodeShowTravel || 'Přejezdy')}</button>
                          <button class="chip ${st.gcodeShowGhost ? 'active' : ''}" id="slGcGhost">${esc(s.gcodeGhostLayers || 'Všechny vrstvy')}</button>
                          ${st.gcodeViewMode === '3D' ? `<button class="chip ${st.gcodeColorByZ ? 'active' : ''}" id="slGcColorZ">${esc(s.gcodeColorByZ || 'Barva dle Z')}</button>` : ''}
                        </div>
                      </div>
                      ${st.gcodeData.layers.length > 1 ? `
                        <div class="row" style="gap:8px">
                          <button class="btn btn-sm" id="slGcPrev">−</button>
                          <input type="range" id="slGcSlider" min="0" max="${st.gcodeData.layers.length - 1}" value="${st.gcodeLayerIdx}" style="flex:1;accent-color:var(--primary)"/>
                          <button class="btn btn-sm" id="slGcNext">+</button>
                        </div>
                      ` : ''}
                    ` : `<div class="subtext">${esc(s.gcodeEmpty || 'Žádné tiskové dráhy.')}</div>`
                  }
                `}

                ${st.sliceError ? `<div class="banner-error">${esc(st.sliceError)}</div>` : ''}

                <button class="btn btn-primary" id="slRunSlice" ${(!binaryOk || st.slicing) ? 'disabled' : ''}>
                  ${st.slicing ? esc(s.slicerSlicing || 'Slicuji v OrcaSlicer CLI...') : '🔪 ' + esc(s.slicerSliceBtn || 'Slicovat (Orca CLI)')}
                </button>
              </div>

              ${st.sliceResult ? `
                <div class="card col-stack" style="border-color:rgba(52,211,153,0.45)">
                  <div class="row-between">
                    <h4 class="card-title">✅ ${esc(s.slicerResultTitle || 'Výsledek slicování')}</h4>
                    <span class="subtext">${esc(st.sliceResult.outputName)} • ${formatBytes(st.sliceResult.gcodeSizeBytes || 0)}</span>
                  </div>
                  <div class="metric-grid">
                    <div class="metric-box static"><div class="metric-label">${esc(s.layerLabel || 'Vrstvy')}</div><div class="metric-value">${st.sliceResult.totalLayers}</div></div>
                    <div class="metric-box static"><div class="metric-label">${esc(s.metadataTime || 'Čas')}</div><div class="metric-value">${esc(st.sliceResult.estimatedTimeText || '—')}</div></div>
                    <div class="metric-box static"><div class="metric-label">${esc(s.filamentLabel || 'Filament')}</div><div class="metric-value">${Number(st.sliceResult.filamentGrams || 0).toFixed(1)} g</div><div class="metric-sub">${(Number(st.sliceResult.filamentMm || 0) / 1000).toFixed(2)} m</div></div>
                  </div>
                  <div class="row">
                    <button class="btn btn-sm btn-tonal" id="slRes3D">${esc(s.slicerPreview3D || '3D Okno')}</button>
                    <button class="btn btn-sm" id="slRes2D">${esc(s.slicerPreview2D || '2D Okno')}</button>
                    <button class="btn btn-sm" id="slResHeader">${esc(s.slicerViewHeader || 'Hlavička G-codu')}</button>
                    <a class="btn btn-sm" href="/api/slicer/download?jobId=${encodeURIComponent(st.sliceResult.jobId)}">${esc(s.slicerDownloadGcode || 'Stáhnout .gcode')}</a>
                    <button class="btn btn-sm btn-primary" id="slResUpload">${esc(s.slicerUploadPrinter || 'Nahrát do tiskárny')}</button>
                    <button class="btn btn-sm btn-success" id="slResUploadPrint">${esc(s.slicerUploadPrint || 'Nahrát a Tisknout')}</button>
                  </div>
                </div>
              ` : ''}
            </div>
          </div>
        </div>
      `;

      // Bind viewport tabs & canvas events
      main.querySelector('#slVpModel').onclick = () => { st.viewportMode = 'model'; renderTabContent(); };
      main.querySelector('#slVpGcode').onclick = () => {
        if (!st.sliceResult) return;
        st.viewportMode = 'gcode';
        if (!st.gcodeData) loadSliceGcodePreview(st.sliceResult.jobId);
        else renderTabContent();
      };

      if (st.viewportMode === 'model') {
        drawBedModelPreview();
        const mc = document.getElementById('slModelCanvas');
        if (mc) {
          let mDrag = false, mLx = 0, mLy = 0;
          mc.onpointerdown = (e) => { mDrag = true; mLx = e.clientX; mLy = e.clientY; mc.setPointerCapture(e.pointerId); mc.style.cursor = 'grabbing'; };
          mc.onpointermove = (e) => {
            if (!mDrag) return;
            st.yaw -= (e.clientX - mLx) * 0.008;
            st.pitch = Math.max(-0.2, Math.min(1.5, st.pitch + (e.clientY - mLy) * 0.008));
            mLx = e.clientX; mLy = e.clientY;
            drawBedModelPreview();
          };
          mc.onpointerup = () => { mDrag = false; mc.style.cursor = 'grab'; };
          mc.onwheel = (e) => { e.preventDefault(); st.zoom = Math.max(0.4, Math.min(8, st.zoom * (e.deltaY < 0 ? 1.15 : 0.87))); drawBedModelPreview(); };
        }
        main.querySelector('#slCamIso')?.addEventListener('click', () => { st.yaw = -0.65; st.pitch = 0.65; st.zoom = 1.0; drawBedModelPreview(); });
        main.querySelector('#slCamTop')?.addEventListener('click', () => { st.yaw = 0; st.pitch = 1.54; drawBedModelPreview(); });
        main.querySelector('#slCamFront')?.addEventListener('click', () => { st.yaw = 0; st.pitch = 0.06; drawBedModelPreview(); });
        main.querySelector('#slCamWire')?.addEventListener('click', (e) => { st.wireframe = !st.wireframe; e.currentTarget.classList.toggle('active', st.wireframe); drawBedModelPreview(); });
        main.querySelector('#slCamZoomIn')?.addEventListener('click', () => { st.zoom = Math.min(8, st.zoom * 1.25); drawBedModelPreview(); });
        main.querySelector('#slCamZoomOut')?.addEventListener('click', () => { st.zoom = Math.max(0.4, st.zoom / 1.25); drawBedModelPreview(); });
      } else if (st.gcodeData && (st.gcodeData.layers || []).length > 0) {
        drawEmbeddedGcode();
        const gc = document.getElementById('slGcodeCanvas');
        if (gc) {
          let gDrag = false, gLx = 0, gLy = 0;
          gc.onpointerdown = (e) => { gDrag = true; gLx = e.clientX; gLy = e.clientY; gc.setPointerCapture(e.pointerId); gc.style.cursor = 'grabbing'; };
          gc.onpointermove = (e) => {
            if (!gDrag) return;
            const dx = e.clientX - gLx, dy = e.clientY - gLy;
            gLx = e.clientX; gLy = e.clientY;
            if (st.gcodeViewMode === '3D') {
              st.gcodeYaw -= dx * 0.008;
              st.gcodePitch = Math.max(-0.2, Math.min(1.5, st.gcodePitch + dy * 0.008));
            } else {
              st.gcodePanX += dx;
              st.gcodePanY += dy;
            }
            drawEmbeddedGcode();
          };
          gc.onpointerup = () => { gDrag = false; gc.style.cursor = 'grab'; };
          gc.onwheel = (e) => {
            e.preventDefault();
            const f = e.deltaY < 0 ? 1.15 : 0.87;
            if (st.gcodeViewMode === '3D') st.gcodeZoom3d = Math.max(0.4, Math.min(8, st.gcodeZoom3d * f));
            else st.gcodeZoom = Math.max(0.6, Math.min(14, st.gcodeZoom * f));
            drawEmbeddedGcode();
          };
        }
        main.querySelector('#slGcMode2D')?.addEventListener('click', () => { st.gcodeViewMode = '2D'; renderTabContent(); });
        main.querySelector('#slGcMode3D')?.addEventListener('click', () => {
          st.gcodeViewMode = '3D';
          if (st.gcodeLayerIdx === 0 && st.gcodeData.layers.length > 1) st.gcodeLayerIdx = st.gcodeData.layers.length - 1;
          renderTabContent();
        });
        main.querySelector('#slGcZoomIn')?.addEventListener('click', () => {
          if (st.gcodeViewMode === '3D') st.gcodeZoom3d = Math.min(8, st.gcodeZoom3d * 1.3); else st.gcodeZoom = Math.min(14, st.gcodeZoom * 1.35);
          drawEmbeddedGcode();
        });
        main.querySelector('#slGcZoomOut')?.addEventListener('click', () => {
          if (st.gcodeViewMode === '3D') st.gcodeZoom3d = Math.max(0.4, st.gcodeZoom3d / 1.3); else st.gcodeZoom = Math.max(0.6, st.gcodeZoom / 1.35);
          drawEmbeddedGcode();
        });
        main.querySelector('#slGcReset')?.addEventListener('click', () => {
          if (st.gcodeViewMode === '3D') { st.gcodeYaw = -0.65; st.gcodePitch = 0.68; st.gcodeZoom3d = 1.0; }
          else { st.gcodeZoom = 1; st.gcodePanX = 0; st.gcodePanY = 0; }
          drawEmbeddedGcode();
        });
        main.querySelector('#slGcSlider')?.addEventListener('input', (e) => { st.gcodeLayerIdx = Number(e.target.value); drawEmbeddedGcode(); });
        main.querySelector('#slGcPrev')?.addEventListener('click', () => { st.gcodeLayerIdx = Math.max(0, st.gcodeLayerIdx - 1); drawEmbeddedGcode(); });
        main.querySelector('#slGcNext')?.addEventListener('click', () => { st.gcodeLayerIdx = Math.min(st.gcodeData.layers.length - 1, st.gcodeLayerIdx + 1); drawEmbeddedGcode(); });
        main.querySelector('#slGcTravel')?.addEventListener('click', (e) => { st.gcodeShowTravel = !st.gcodeShowTravel; e.currentTarget.classList.toggle('active', st.gcodeShowTravel); drawEmbeddedGcode(); });
        main.querySelector('#slGcGhost')?.addEventListener('click', (e) => { st.gcodeShowGhost = !st.gcodeShowGhost; e.currentTarget.classList.toggle('active', st.gcodeShowGhost); drawEmbeddedGcode(); });
        main.querySelector('#slGcColorZ')?.addEventListener('click', (e) => { st.gcodeColorByZ = !st.gcodeColorByZ; e.currentTarget.classList.toggle('active', st.gcodeColorByZ); drawEmbeddedGcode(); });
      }

      // Status & CLI config
      main.querySelector('#slBtnRefreshStatus').onclick = async () => {
        await loadStatus(false);
        renderTabContent();
      };
      main.querySelector('#slSaveCliPath').onclick = async () => {
        const path = main.querySelector('#slCliPathInput').value.trim();
        st.status = await apiJson('/api/slicer/config', { method: 'POST', body: JSON.stringify({ orcaSlicerPath: path }) });
        if (appState.config) appState.config.orcaSlicerPath = path;
        renderTabContent();
      };

      // Presets
      main.querySelector('#slPresetSelect').onchange = (e) => { st.selectedPresetId = e.target.value; };
      main.querySelector('#slPresetLoad').onclick = () => {
        const id = main.querySelector('#slPresetSelect').value;
        const p = st.presets.find(x => x.id === id);
        if (!p) return;
        st.selectedPresetId = p.id;
        st.settings = Object.assign(defaultSlicerSettings(), p.settings || {});
        st.primarySlotIndex = p.primarySlotIndex ?? st.settings.primarySlotIndex ?? 0;
        st.multiExtruderActive = !!p.multiExtruderActive;
        st.useAceChangeToolMacro = !!st.settings.useAceChangeToolMacro;
        toast('Preset načten', p.name, 'success');
        renderTabContent();
      };
      main.querySelector('#slPresetSave').onclick = async () => {
        syncSettingsFromInputs();
        const name = main.querySelector('#slPresetName').value.trim() || 'Vlastní preset';
        const existing = st.presets.find(x => x.name.toLowerCase() === name.toLowerCase());
        const res = await apiJson('/api/slicer/presets', {
          method: 'POST',
          body: JSON.stringify({
            id: existing ? existing.id : '',
            name,
            primarySlotIndex: st.primarySlotIndex,
            multiExtruderActive: st.multiExtruderActive,
            settings: Object.assign({}, st.settings, {
              primarySlotIndex: st.primarySlotIndex,
              useAceChangeToolMacro: st.useAceChangeToolMacro
            })
          })
        });
        st.presets = res.presets || [];
        const saved = st.presets.find(x => x.name.toLowerCase() === name.toLowerCase());
        if (saved) st.selectedPresetId = saved.id;
        toast('Preset uložen', name, 'success');
        renderTabContent();
      };
      main.querySelector('#slPresetDel').onclick = async () => {
        const id = main.querySelector('#slPresetSelect').value;
        if (!id) return;
        const res = await apiJson(`/api/slicer/presets?id=${encodeURIComponent(id)}`, { method: 'DELETE' });
        st.presets = res.presets || [];
        if (st.selectedPresetId === id) st.selectedPresetId = '';
        renderTabContent();
      };

      // Category sub-tabs
      main.querySelectorAll('[data-sl-cat]').forEach(btn => {
        btn.onclick = () => {
          syncSettingsFromInputs();
          st.activeCategory = btn.dataset.slCat;
          renderTabContent();
        };
      });

      // Model picker (.stl client-side, .3mf/.obj via server /api/slicer/parse-model)
      main.querySelector('#slPickModelFile').onchange = async (e) => {
        const f = e.target.files?.[0];
        if (!f) return;
        st.file = f;
        st.fileName = f.name;
        st.useCalibrationCube = false;
        st.outputName = f.name.replace(/\.[^.]+$/, '') + '.gcode';
        st.sliceResult = null;
        st.gcodeData = null;
        st.viewportMode = 'model';
        const lower = f.name.toLowerCase();
        if (lower.endsWith('.stl')) {
          const buf = await f.arrayBuffer();
          st.model3d = parseStlBuffer(buf);
        } else if (lower.endsWith('.3mf') || lower.endsWith('.obj')) {
          st.model3d = null;
          renderTabContent();
          try {
            const fd = new FormData();
            fd.append('file', f, f.name);
            const parsed = await apiJson('/api/slicer/parse-model', { method: 'POST', body: fd });
            st.model3d = parsedMeshToModel3d(parsed);
          } catch (err) {
            toast('3D náhled', err.message, 'warning');
          }
        } else {
          st.model3d = null;
        }
        renderTabContent();
      };
      main.querySelector('#slUseCube').onclick = () => {
        st.file = null;
        st.fileName = 'calibration_cube_20mm.stl';
        st.useCalibrationCube = true;
        st.outputName = 'calibration_cube_20mm.gcode';
        st.model3d = buildCalibrationCubeStlModel(20);
        st.sliceResult = null;
        st.gcodeData = null;
        st.viewportMode = 'model';
        renderTabContent();
      };

      main.querySelector('#slScale').oninput = (e) => { st.scale = Math.max(0.05, Number(e.target.value) || 1); drawBedModelPreview(); };
      main.querySelector('#slRotZ').oninput = (e) => { st.rotationZDeg = Number(e.target.value) || 0; drawBedModelPreview(); };
      main.querySelector('#slCopies').oninput = (e) => { st.copies = Math.max(1, Math.min(25, Math.round(Number(e.target.value) || 1))); drawBedModelPreview(); };
      main.querySelector('#slOffsetX').oninput = (e) => { st.offsetX = Number(e.target.value) || 0; drawBedModelPreview(); };
      main.querySelector('#slOffsetY').oninput = (e) => { st.offsetY = Number(e.target.value) || 0; drawBedModelPreview(); };
      main.querySelector('#slOutName').oninput = (e) => { st.outputName = e.target.value; };
      main.querySelectorAll('[data-sl-scale]').forEach(b => {
        b.onclick = () => { st.scale = Number(b.dataset.slScale); renderTabContent(); };
      });
      main.querySelector('#slRotPlus45').onclick = () => { st.rotationZDeg = (st.rotationZDeg + 45) % 360; renderTabContent(); };
      main.querySelector('#slMirrorX').onchange = (e) => { st.mirrorX = e.target.checked; drawBedModelPreview(); };
      main.querySelector('#slCenterBed').onchange = (e) => { st.centerOnBed = e.target.checked; };

      main.querySelector('#slMultiExtruder').onchange = (e) => { st.multiExtruderActive = e.target.checked; drawBedModelPreview(); };
      main.querySelector('#slAceMacro').onchange = (e) => { st.useAceChangeToolMacro = e.target.checked; };

      main.querySelectorAll('[data-slot-en]').forEach(chk => {
        chk.onchange = () => { st.slots[Number(chk.dataset.slotEn)].enabled = chk.checked; };
      });
      main.querySelectorAll('[data-slot-col]').forEach(inp => {
        inp.onchange = () => { st.slots[Number(inp.dataset.slotCol)].colorCss = inp.value; drawBedModelPreview(); };
      });
      main.querySelectorAll('[data-slot-mat]').forEach(inp => {
        inp.onchange = () => { st.slots[Number(inp.dataset.slotMat)].material = inp.value.toUpperCase(); };
      });
      main.querySelectorAll('[data-slot-noz]').forEach(inp => {
        inp.onchange = () => { st.slots[Number(inp.dataset.slotNoz)].nozzleTemp = Number(inp.value) || 215; };
      });
      main.querySelectorAll('[data-slot-bed]').forEach(inp => {
        inp.onchange = () => { st.slots[Number(inp.dataset.slotBed)].bedTemp = Number(inp.value) || 60; };
      });
      main.querySelectorAll('[data-slot-pri]').forEach(btn => {
        btn.onclick = () => { st.primarySlotIndex = Number(btn.dataset.slotPri); renderTabContent(); };
      });
      main.querySelectorAll('[data-slot-gh]').forEach(btn => {
        btn.onclick = () => {
          syncSettingsFromInputs();
          const idx = Number(btn.dataset.slotGh);
          openOrcaProfileBrowserModal('FILAMENT', (resolved) => {
            const sum = resolved.summary || {};
            const slot = st.slots[idx];
            if (!slot) return;
            if (sum.material) slot.material = sum.material;
            if (sum.nozzleTemp != null) slot.nozzleTemp = sum.nozzleTemp;
            if (sum.bedTemp != null) slot.bedTemp = sum.bedTemp;
            if (sum.flowRatio != null) slot.flowRatio = sum.flowRatio;
            if (sum.pressureAdvance != null) slot.pressureAdvance = sum.pressureAdvance;
            if (sum.maxVolumetricSpeed != null) slot.maxVolumetricSpeed = sum.maxVolumetricSpeed;
            slot.profileName = resolved.name;
            st.filamentProfiles[slot.slotIndex] = { vendor: resolved.vendor, name: resolved.name, slotIndex: slot.slotIndex };
            renderTabContent();
          });
        };
      });

      main.querySelector('#slPickMachine').onclick = () => {
        syncSettingsFromInputs();
        openOrcaProfileBrowserModal('MACHINE', (resolved) => {
          st.machineProfile = { vendor: resolved.vendor, name: resolved.name };
          st.settings.machineProfileName = resolved.name;
          const sum = resolved.summary || {};
          if (sum.bedWidth) {
            st.snapshot.bedMinX = sum.bedMinX ?? 0;
            st.snapshot.bedMinY = sum.bedMinY ?? 0;
            st.snapshot.bedWidth = sum.bedWidth;
            st.snapshot.bedDepth = sum.bedDepth;
            st.snapshot.bedMaxX = st.snapshot.bedMinX + sum.bedWidth;
            st.snapshot.bedMaxY = st.snapshot.bedMinY + sum.bedDepth;
          }
          if (sum.maxPrintHeight) st.snapshot.maxPrintHeight = sum.maxPrintHeight;
          if (sum.nozzleDiameter) st.snapshot.nozzleDiameter = sum.nozzleDiameter;
          if (sum.retractLength != null) st.settings.retractLength = sum.retractLength;
          if (sum.retractSpeed != null) st.settings.retractSpeed = sum.retractSpeed;
          renderTabContent();
        });
      };

      main.querySelector('#slPickProcess').onclick = () => {
        syncSettingsFromInputs();
        openOrcaProfileBrowserModal('PROCESS', (resolved) => {
          st.processProfile = { vendor: resolved.vendor, name: resolved.name };
          st.settings.processProfileName = resolved.name;
          const sum = resolved.summary || {};
          if (sum.layerHeight != null) st.settings.layerHeight = sum.layerHeight;
          if (sum.firstLayerHeight != null) st.settings.firstLayerHeight = sum.firstLayerHeight;
          if (sum.perimeters != null) st.settings.perimeters = sum.perimeters;
          if (sum.topSolidLayers != null) st.settings.topSolidLayers = sum.topSolidLayers;
          if (sum.bottomSolidLayers != null) st.settings.bottomSolidLayers = sum.bottomSolidLayers;
          if (sum.fillDensity != null) st.settings.fillDensity = sum.fillDensity;
          if (sum.fillPattern) st.settings.fillPattern = sum.fillPattern;
          if (sum.printSpeed != null) st.settings.printSpeed = sum.printSpeed;
          if (sum.travelSpeed != null) st.settings.travelSpeed = sum.travelSpeed;
          if (sum.firstLayerSpeed != null) st.settings.firstLayerSpeed = sum.firstLayerSpeed;
          if (sum.supportEnabled != null) st.settings.supportEnabled = sum.supportEnabled;
          if (sum.supportType) st.settings.supportType = sum.supportType;
          if (sum.brimWidth != null) st.settings.brimWidth = sum.brimWidth;
          if (sum.wipeTowerEnabled != null) st.settings.wipeTowerEnabled = sum.wipeTowerEnabled;
          if (sum.wipeTowerWidth != null) st.settings.wipeTowerWidth = sum.wipeTowerWidth;
          renderTabContent();
        });
      };

      main.querySelector('#slRunSlice').onclick = async () => {
        syncSettingsFromInputs();
        st.slicing = true;
        st.sliceError = '';
        st.gcodeData = null;
        renderTabContent();
        try {
          const fd = new FormData();
          fd.append('useCalibrationCube', st.useCalibrationCube || !st.file ? 'true' : 'false');
          if (!st.useCalibrationCube && st.file) {
            fd.append('file', st.file, st.fileName);
          }
          const params = {
            outputName: st.outputName,
            scale: st.scale,
            rotationZDeg: st.rotationZDeg,
            mirrorX: st.mirrorX,
            offsetX: st.offsetX,
            offsetY: st.offsetY,
            copies: st.copies,
            centerOnBed: st.centerOnBed,
            multiExtruderActive: st.multiExtruderActive,
            snapshotOverrides: {
              bedMinX: st.snapshot.bedMinX,
              bedMinY: st.snapshot.bedMinY,
              bedWidth: st.snapshot.bedWidth,
              bedDepth: st.snapshot.bedDepth,
              maxPrintHeight: st.snapshot.maxPrintHeight,
              nozzleDiameter: st.snapshot.nozzleDiameter
            },
            slots: st.slots,
            settings: Object.assign({}, st.settings, {
              primarySlotIndex: st.primarySlotIndex,
              useAceChangeToolMacro: st.useAceChangeToolMacro,
              machineProfileName: st.machineProfile?.name || st.settings.machineProfileName || '',
              processProfileName: st.processProfile?.name || st.settings.processProfileName || ''
            }),
            machineProfile: st.machineProfile,
            processProfile: st.processProfile,
            filamentProfiles: Object.values(st.filamentProfiles)
          };
          fd.append('params', JSON.stringify(params));
          st.sliceResult = await apiJson('/api/slicer/slice', { method: 'POST', body: fd });
          st.viewportMode = 'gcode';
          await loadSliceGcodePreview(st.sliceResult.jobId);
        } catch (err) {
          st.sliceError = err.message || String(err);
          st.slicing = false;
          renderTabContent();
          return;
        }
        st.slicing = false;
        renderTabContent();
      };

      if (st.sliceResult) {
        const res = st.sliceResult;
        main.querySelector('#slRes3D').onclick = () => openGcodePreviewModal(res.outputName, `/api/slicer/gcode-preview?jobId=${encodeURIComponent(res.jobId)}`, true);
        main.querySelector('#slRes2D').onclick = () => openGcodePreviewModal(res.outputName, `/api/slicer/gcode-preview?jobId=${encodeURIComponent(res.jobId)}`, false);
        main.querySelector('#slResHeader').onclick = () => {
          openModal(`
            <div class="card-header"><h3 class="card-title">${esc(res.outputName)}</h3><button class="btn btn-sm" id="mClose">✕</button></div>
            <pre class="console-log" style="max-height:60vh">${esc((res.gcodeHead || '') + '\n\n--- CLI Log ---\n' + (res.logs || ''))}</pre>
          `, true);
          document.getElementById('mClose').onclick = closeModal;
        };
        const uploadJob = async (startPrint) => {
          if (startPrint && !confirm((s.confirmUploadPrint || 'Upload "{name}" and start print?').replace('{name}', res.outputName))) return;
          try {
            await apiJson('/api/slicer/upload', {
              method: 'POST',
              body: JSON.stringify({ jobId: res.jobId, filename: res.outputName, startPrint })
            });
            toast(s.uploaded || 'Nahráno', res.outputName, 'success');
            if (startPrint) {
              appState.tab = 'printer';
              renderChrome();
              renderActiveTab();
            }
          } catch (err) {
            toast(s.uploadError || 'Chyba nahrání', err.message, 'error');
          }
        };
        main.querySelector('#slResUpload').onclick = () => uploadJob(false);
        main.querySelector('#slResUploadPrint').onclick = () => uploadJob(true);
      }
    };

    if (!st.initialized) {
      main.innerHTML = `<div class="card subtext" style="text-align:center;padding:30px">${esc(s.loading || 'Načítám Orca Slicer...')}</div>`;
      await loadStatus(false);
    }
    renderTabContent();
  }

  function openCameraFullscreenModal() {
    appState.camModalOpen = true;
    stopCameraMedia(true);
    openModal(`
      <div class="card-header">
        <h3 class="card-title">${esc(S().cameraTitle)}</h3>
        <button class="btn btn-sm" id="mClose">✕</button>
      </div>
      <div class="cam-viewport" id="modalCamViewport" style="max-height:76vh"></div>
    `, true);
    document.getElementById('mClose').onclick = () => closeModal();
    const vp = document.getElementById('modalCamViewport');
    mountCameraViewport(vp, null);
  }

  // ---- Tab 1: Files ----
  async function loadFiles() {
    appState.filesLoading = true;
    appState.filesError = '';
    renderFilesTab();
    try {
      const res = await apiJson(`/api/files?root=${encodeURIComponent(appState.filesRoot)}`);
      appState.filesItems = res.items || [];
    } catch (e) {
      appState.filesError = e.message;
    } finally {
      appState.filesLoading = false;
      if (appState.tab === 'files') renderFilesTab();
    }
  }

  function markFileDownloaded(root, path) {
    appState.filesDownloaded.add(`${root}:${path}`);
    saveDownloadedSet(appState.filesDownloaded);
  }

  function isFileDownloaded(root, path) {
    return appState.filesDownloaded.has(`${root}:${path}`);
  }

  function renderFilesTab(preserveSearchFocus = false) {
    const s = S();
    const main = document.getElementById('mainContent');
    const dir = appState.filesDir;
    const prefix = dir ? dir + '/' : '';
    const search = appState.filesSearch.trim().toLowerCase();
    const typeFilter = appState.filesTypeFilter || 'ALL';

    const prevSearchEl = document.getElementById('inpFileSearch');
    const caretPos = preserveSearchFocus && prevSearchEl ? prevSearchEl.selectionStart : null;

    const folders = new Set();
    const files = [];
    const backupRegex = /(?:^|\/)printer-\d{8}_\d{6}\.cfg$/i;
    for (const item of appState.filesItems) {
      if (appState.filesRoot === 'config' && appState.filesHideBackups && backupRegex.test(item.path)) {
        continue;
      }
      const ext = (item.path.split('.').pop() || '').toLowerCase();
      if (search || typeFilter !== 'ALL') {
        const matchesSearch = !search || item.path.toLowerCase().includes(search);
        let matchesType = true;
        if (typeFilter === 'GCODE') matchesType = ['gcode', 'gco', 'g', 'bgcode'].includes(ext);
        else if (typeFilter === 'CONFIG') matchesType = ['cfg', 'conf', 'json', 'yaml', 'yml', 'ini', 'txt'].includes(ext);
        else if (typeFilter === 'VIDEO') matchesType = ['mp4', 'webm', 'mkv', 'avi'].includes(ext);
        else if (typeFilter === 'LOG') matchesType = ext === 'log' || /\.log\./i.test(item.path);
        else if (typeFilter === 'DOWNLOADED') matchesType = isFileDownloaded(appState.filesRoot, item.path);
        if (matchesSearch && matchesType) files.push(item);
        continue;
      }
      if (!item.path.startsWith(prefix)) continue;
      const rest = item.path.slice(prefix.length);
      if (rest.includes('/')) {
        folders.add(rest.split('/')[0]);
      } else if (rest) {
        files.push(item);
      }
    }

    files.sort((a, b) => {
      const nameA = a.path.split('/').pop().toLowerCase();
      const nameB = b.path.split('/').pop().toLowerCase();
      switch (appState.filesSort) {
        case 'name_asc': return nameA.localeCompare(nameB);
        case 'name_desc': return nameB.localeCompare(nameA);
        case 'size_desc': return b.size - a.size;
        case 'size_asc': return a.size - b.size;
        default: return b.modified - a.modified;
      }
    });

    const itemByPathLower = new Map(appState.filesItems.map(it => [it.path.toLowerCase(), it.path]));
    const roots = [
      ['gcodes', 'G-code'],
      ['config', 'Config'],
      ['timelapse', 'Timelapse'],
      ['logs', 'Logs']
    ];
    const typeFilters = [
      ['ALL', s.filterAll || 'Vše'],
      ['GCODE', 'G-code'],
      ['CONFIG', 'Config'],
      ['VIDEO', s.filterVideo || 'Video'],
      ['LOG', s.filterLogs || 'Logy'],
      ['DOWNLOADED', s.downloaded || 'Staženo']
    ];
    const totalVisibleCount = folders.size + files.length;
    const jobQueue = appState.printer.jobQueue || [];
    const jobQueueState = appState.printer.jobQueueState || 'ready';

    main.innerHTML = `
      <div class="col-stack">
        <div class="card col-stack">
          <div class="row-between">
            <div class="row">
              ${roots.map(([r, lbl]) => `
                <button class="chip ${appState.filesRoot === r ? 'active' : ''}" data-root="${r}">${esc(lbl)}</button>
              `).join('')}
              <button class="btn btn-sm" id="btnFilesRefresh">${esc(s.refresh)}</button>
            </div>
            <div class="row">
              <select class="select input-inline" id="selFileSort">
                <option value="date" ${appState.filesSort === 'date' ? 'selected' : ''}>${esc(s.sortNewest || 'Nejnovější')}</option>
                <option value="name_asc" ${appState.filesSort === 'name_asc' ? 'selected' : ''}>${esc(s.sortNameAsc || 'Název A–Z')}</option>
                <option value="name_desc" ${appState.filesSort === 'name_desc' ? 'selected' : ''}>${esc(s.sortNameDesc || 'Název Z–A')}</option>
                <option value="size_desc" ${appState.filesSort === 'size_desc' ? 'selected' : ''}>${esc(s.sortSizeDesc || 'Velikost ↓')}</option>
                <option value="size_asc" ${appState.filesSort === 'size_asc' ? 'selected' : ''}>${esc(s.sortSizeAsc || 'Velikost ↑')}</option>
              </select>
            </div>
          </div>

          <div class="row">
            ${(appState.filesRoot === 'gcodes' || appState.filesRoot === 'config') ? `
              <label class="btn btn-sm btn-primary" style="cursor:pointer">
                ${esc(appState.filesRoot === 'gcodes' ? (s.uploadGcode || 'Nahrát G-code') : (s.uploadConfig || 'Nahrát Config'))}
                <input type="file" id="inpFileUpload" class="hidden"/>
              </label>
            ` : ''}
            ${appState.filesRoot === 'gcodes' ? `
              <label class="btn btn-sm btn-tonal" style="cursor:pointer">
                ${esc(s.uploadAndPrint || 'Nahrát a tisknout')}
                <input type="file" id="inpFileUploadPrint" class="hidden"/>
              </label>
              <button class="btn btn-sm btn-tonal" id="btnOpenSlicer">🔪 ${esc(s.orcaSlicerBtn || 'Orca Slicer')}</button>
            ` : ''}
            ${(appState.filesRoot === 'gcodes' || appState.filesRoot === 'config') ? `
              <button class="btn btn-sm" id="btnNewFolder">${esc(s.newFolder || '+ Nová složka')}</button>
            ` : ''}
            ${appState.filesRoot === 'config' ? `
              <button class="chip ${appState.filesHideBackups ? 'active' : ''}" id="btnHideBackups">${esc(s.hideBackups || 'Skrýt zálohy')}</button>
            ` : ''}
            <button class="chip ${appState.filesSelectionMode ? 'active' : ''}" id="btnToggleSelMode">
              ${esc(s.select || 'Vybrat')}${appState.filesSelectionMode ? ` (${appState.filesSelected.size})` : ''}
            </button>
          </div>

          <div class="dropzone" id="fileDropzone">
            <span>${esc(s.dropzoneHint || 'Drop file here to upload')}${appState.filesRoot === 'gcodes' ? ` ${esc(s.dropzonePrintHint || '')}` : ''}</span>
          </div>

          <div class="row">
            ${typeFilters.map(([tf, lbl]) => `
              <button class="chip ${typeFilter === tf ? 'active' : ''}" data-type-filter="${tf}">${esc(lbl)}</button>
            `).join('')}
          </div>

          <div class="row">
            <input class="input" id="inpFileSearch" placeholder="${esc(s.searchFilePlaceholder || 'Search file')} (${totalVisibleCount})..." value="${esc(appState.filesSearch)}"/>
          </div>

          ${appState.filesSelectionMode && appState.filesSelected.size > 0 ? `
            <div class="row" style="padding:8px 10px;background:var(--primary-bg);border:1px solid rgba(96,165,250,0.35);border-radius:10px">
              <button class="btn btn-sm" id="btnToggleSelectAll">
                ${appState.filesSelected.size === files.length && files.length > 0 ? esc(s.deselectAll || 'Zrušit vše') : esc(s.selectAll || 'Vybrat vše')}
              </button>
              <button class="btn btn-sm btn-tonal" id="btnDownloadSelected">${esc(s.download)} (${appState.filesSelected.size})</button>
              <button class="btn btn-sm" id="btnMoveSelected">${esc(s.move)} (${appState.filesSelected.size})</button>
              <button class="btn btn-sm btn-danger-soft" id="btnDelSelected">${esc(s.delete)} (${appState.filesSelected.size})</button>
            </div>
          ` : ''}

          ${(dir && !search && typeFilter === 'ALL') ? `
            <div class="row">
              <button class="btn btn-sm" id="btnDirUp">⬆ /${esc(dir)}</button>
            </div>
          ` : ''}
        </div>

        ${(appState.filesRoot === 'gcodes' && jobQueue.length > 0) ? `
          <div class="card col-stack" id="jobQueueCard">
            <div class="row-between">
              <h3 class="card-title">${esc(s.jobQueueTitle || 'Tisková fronta')} (${jobQueue.length}) <span class="chip">${esc(jobQueueState)}</span></h3>
              <div class="row">
                ${jobQueueState !== 'playing'
                  ? `<button class="btn btn-sm btn-success" id="btnStartQueue">${esc(s.startQueue || 'Spustit frontu')}</button>`
                  : `<button class="btn btn-sm btn-warning" id="btnPauseQueue">${esc(s.pauseQueue || 'Pozastavit')}</button>`}
                <button class="btn btn-sm btn-danger-soft" id="btnClearQueue">${esc(s.clearQueue || 'Vyčistit')}</button>
              </div>
            </div>
            <div class="col-stack">
              ${jobQueue.map((q, qi) => `
                <div class="file-row" style="padding:7px 10px">
                  <span class="subtext">#${qi + 1}</span>
                  <div class="file-meta"><div class="file-name">${esc((q.filename || '').split('/').pop())}</div></div>
                  <button class="btn btn-sm btn-danger-soft" data-rm-job="${esc(q.jobId)}">✕</button>
                </div>
              `).join('')}
            </div>
          </div>
        ` : ''}

        ${appState.filesError ? `<div class="banner-error">${esc(appState.filesError)}</div>` : ''}
        ${appState.filesLoading ? `<div class="card subtext">${esc(s.loadingFiles || 'Loading files...')}</div>` : ''}

        <div class="file-list">
          ${[...folders].sort().map(f => `
            <div class="file-row" data-open-dir="${esc(prefix + f)}" style="cursor:pointer">
              <div class="file-thumb">📁</div>
              <div class="file-meta"><div class="file-name">${esc(f)}</div></div>
              <span class="subtext">▶</span>
            </div>
          `).join('')}

          ${files.map(f => {
            const name = f.path.split('/').pop();
            const isGcode = /\.(gcode|gco|g|bgcode)$/i.test(name);
            const isVideo = /\.(mp4|webm|mkv|avi)$/i.test(name);
            const isImage = /\.(jpg|jpeg|png|webp)$/i.test(name);
            const isTextEditable = appState.filesRoot === 'config' || appState.filesRoot === 'logs' ||
              (appState.filesRoot === 'gcodes' && f.size <= 512 * 1024);
            const checked = appState.filesSelected.has(f.path);
            const downloaded = isFileDownloaded(appState.filesRoot, f.path);

            let thumbHtml = `<div class="file-thumb">${isVideo ? '🎬' : '📄'}</div>`;
            if (isImage) {
              const imgUrl = `/api/files/download?root=${encodeURIComponent(appState.filesRoot)}&path=${encodeURIComponent(f.path)}&inline=1`;
              thumbHtml = `<img class="file-thumb" src="${imgUrl}" data-view-image="${esc(f.path)}" style="cursor:pointer" alt=""/>`;
            } else if (isVideo) {
              const base = f.path.replace(/\.[^.]+$/, '').toLowerCase();
              const thumbRel = itemByPathLower.get(`${base}.jpg`) || itemByPathLower.get(`${base}.jpeg`) || itemByPathLower.get(`${base}.png`);
              if (thumbRel) {
                const vThumbUrl = `/api/files/download?root=${encodeURIComponent(appState.filesRoot)}&path=${encodeURIComponent(thumbRel)}&inline=1`;
                thumbHtml = `<img class="file-thumb" src="${vThumbUrl}" data-play-video="${esc(f.path)}" style="cursor:pointer" alt=""/>`;
              }
            } else if (appState.filesRoot === 'gcodes' && isGcode) {
              thumbHtml = `<img class="file-thumb" src="/api/files/thumbnail?path=${encodeURIComponent(f.path)}" onerror="this.outerHTML='<div class=file-thumb>G</div>'" alt=""/>`;
            }

            return `
              <div class="file-row ${appState.filesSelectionMode && checked ? 'selected-row' : ''}" ${appState.filesSelectionMode ? `data-toggle-row="${esc(f.path)}" style="cursor:pointer"` : ''}>
                ${appState.filesSelectionMode ? `<input type="checkbox" data-sel-path="${esc(f.path)}" ${checked ? 'checked' : ''}/>` : ''}
                ${thumbHtml}
                <div class="file-meta">
                  <div class="file-name">${esc((search || typeFilter !== 'ALL') ? f.path : name)}</div>
                  <div class="subtext">
                    ${formatBytes(f.size)} • ${f.modified ? new Date(f.modified * 1000).toLocaleString() : ''}
                    ${downloaded ? ` <span style="color:var(--primary);font-weight:700">• ${esc(s.downloaded || 'Staženo')}</span>` : ''}
                  </div>
                </div>
                ${!appState.filesSelectionMode ? `
                  <div class="row">
                    ${(appState.filesRoot === 'gcodes' && isGcode) ? `<button class="btn btn-sm btn-primary" data-print-path="${esc(f.path)}">${esc(s.startPrint)}</button><button class="btn btn-sm btn-tonal" data-preview-gcode="${esc(f.path)}">${esc(s.gcodePreviewBtn || '2D/3D')}</button><button class="btn btn-sm" data-queue-path="${esc(f.path)}" title="${esc(s.addToQueue || 'Do fronty')}">+Q</button>` : ''}
                    ${isVideo ? `<button class="btn btn-sm btn-tonal" data-play-video="${esc(f.path)}">${esc(s.playVideo || 'Play')}</button>` : ''}
                    ${isImage ? `<button class="btn btn-sm btn-tonal" data-view-image="${esc(f.path)}">${esc(s.viewImage || 'View')}</button>` : ''}
                    ${isTextEditable ? `<button class="btn btn-sm btn-tonal" data-edit-text="${esc(f.path)}">${esc(s.edit || 'Upravit')}</button>` : ''}
                    <a class="btn btn-sm" data-dl-path="${esc(f.path)}" href="/api/files/download?root=${encodeURIComponent(appState.filesRoot)}&path=${encodeURIComponent(f.path)}">${esc(s.download)}</a>
                    <button class="btn btn-sm" data-move-path="${esc(f.path)}">${esc(s.move)}</button>
                    <button class="btn btn-sm btn-danger-soft" data-del-path="${esc(f.path)}">✕</button>
                  </div>
                ` : ''}
              </div>
            `;
          }).join('')}
        </div>
      </div>
    `;

    if (preserveSearchFocus && caretPos !== null) {
      const inp = document.getElementById('inpFileSearch');
      if (inp) {
        inp.focus();
        try { inp.setSelectionRange(caretPos, caretPos); } catch {}
      }
    }

    main.querySelectorAll('[data-root]').forEach(b => {
      b.onclick = () => {
        appState.filesRoot = b.dataset.root;
        appState.filesDir = '';
        appState.filesTypeFilter = 'ALL';
        appState.filesSelectionMode = false;
        appState.filesSelected.clear();
        loadFiles();
      };
    });
    main.querySelectorAll('[data-type-filter]').forEach(b => {
      b.onclick = () => {
        appState.filesTypeFilter = b.dataset.typeFilter;
        renderFilesTab();
      };
    });
    document.getElementById('inpFileSearch').oninput = (e) => {
      appState.filesSearch = e.target.value;
      renderFilesTab(true);
    };
    document.getElementById('selFileSort').onchange = (e) => {
      appState.filesSort = e.target.value;
      renderFilesTab();
    };
    document.getElementById('btnFilesRefresh').onclick = loadFiles;
    document.getElementById('btnDirUp')?.addEventListener('click', () => {
      const parts = appState.filesDir.split('/');
      parts.pop();
      appState.filesDir = parts.join('/');
      renderFilesTab();
    });
    document.getElementById('btnToggleSelMode').onclick = () => {
      appState.filesSelectionMode = !appState.filesSelectionMode;
      if (!appState.filesSelectionMode) appState.filesSelected.clear();
      renderFilesTab();
    };

    const uploadFile = async (file, forcePrint = null) => {
      let startPrint = false;
      if (forcePrint !== null) {
        startPrint = forcePrint && appState.filesRoot === 'gcodes';
      } else if (appState.filesRoot === 'gcodes') {
        startPrint = confirm((S().confirmUploadPrint || 'Upload "{name}" and start printing?').replace('{name}', file.name));
      }
      const fd = new FormData();
      fd.append('root', appState.filesRoot);
      if (appState.filesDir) fd.append('path', appState.filesDir);
      fd.append('print', startPrint ? 'true' : 'false');
      fd.append('file', file);
      try {
        await apiJson('/api/files/upload', { method: 'POST', body: fd });
        toast(S().uploaded || 'Uploaded', file.name, 'success');
        if (startPrint) {
          appState.tab = 'printer';
          renderChrome();
          renderActiveTab();
        } else {
          loadFiles();
        }
      } catch (e) {
        toast(S().uploadError || 'Upload error', e.message, 'error');
      }
    };

    document.getElementById('inpFileUpload')?.addEventListener('change', (e) => {
      if (e.target.files?.[0]) uploadFile(e.target.files[0], false);
    });
    document.getElementById('inpFileUploadPrint')?.addEventListener('change', (e) => {
      if (e.target.files?.[0]) uploadFile(e.target.files[0], true);
    });
    document.getElementById('btnOpenSlicer')?.addEventListener('click', () => {
      appState.tab = 'slicer';
      renderChrome();
      renderActiveTab();
    });
    const dz = document.getElementById('fileDropzone');
    dz.ondragover = (e) => { e.preventDefault(); dz.classList.add('dragover'); };
    dz.ondragleave = () => dz.classList.remove('dragover');
    dz.ondrop = (e) => {
      e.preventDefault();
      dz.classList.remove('dragover');
      if (e.dataTransfer.files?.[0]) uploadFile(e.dataTransfer.files[0], null);
    };

    main.querySelectorAll('[data-open-dir]').forEach(el => {
      el.onclick = () => { appState.filesDir = el.dataset.openDir; renderFilesTab(); };
    });
    main.querySelectorAll('[data-toggle-row]').forEach(row => {
      row.onclick = (e) => {
        if (e.target.tagName === 'INPUT') return;
        const p = row.dataset.toggleRow;
        if (appState.filesSelected.has(p)) appState.filesSelected.delete(p);
        else appState.filesSelected.add(p);
        renderFilesTab();
      };
    });
    main.querySelectorAll('[data-sel-path]').forEach(chk => {
      chk.onchange = () => {
        if (chk.checked) appState.filesSelected.add(chk.dataset.selPath);
        else appState.filesSelected.delete(chk.dataset.selPath);
        renderFilesTab();
      };
    });
    document.getElementById('btnToggleSelectAll')?.addEventListener('click', () => {
      if (appState.filesSelected.size === files.length && files.length > 0) {
        appState.filesSelected.clear();
      } else {
        files.forEach(f => appState.filesSelected.add(f.path));
      }
      renderFilesTab();
    });
    document.getElementById('btnDownloadSelected')?.addEventListener('click', () => {
      const paths = [...appState.filesSelected];
      paths.forEach((p, i) => {
        setTimeout(() => {
          const a = document.createElement('a');
          a.href = `/api/files/download?root=${encodeURIComponent(appState.filesRoot)}&path=${encodeURIComponent(p)}`;
          a.download = p.split('/').pop();
          document.body.appendChild(a);
          a.click();
          a.remove();
          markFileDownloaded(appState.filesRoot, p);
        }, i * 220);
      });
      toast(S().downloading || 'Downloading', `${paths.length} ${S().filesCountWord || 'files'}`, 'info');
      setTimeout(() => {
        appState.filesSelectionMode = false;
        appState.filesSelected.clear();
        if (appState.tab === 'files') renderFilesTab();
      }, paths.length * 220 + 250);
    });
    document.getElementById('btnMoveSelected')?.addEventListener('click', () => {
      openMoveFilesModal([...appState.filesSelected]);
    });
    document.getElementById('btnDelSelected')?.addEventListener('click', async () => {
      const count = appState.filesSelected.size;
      if (!confirm((S().confirmDelSelected || 'Delete {count} selected files?').replace('{count}', String(count)))) return;
      for (const path of appState.filesSelected) {
        await apiJson('/api/files/delete', { method: 'POST', body: JSON.stringify({ root: appState.filesRoot, path }) });
      }
      appState.filesSelected.clear();
      appState.filesSelectionMode = false;
      loadFiles();
    });

    main.querySelectorAll('[data-dl-path]').forEach(a => {
      a.onclick = () => {
        markFileDownloaded(appState.filesRoot, a.dataset.dlPath);
        setTimeout(() => { if (appState.tab === 'files') renderFilesTab(); }, 300);
      };
    });
    main.querySelectorAll('[data-print-path]').forEach(b => {
      b.onclick = () => openPrintConfirmModal(b.dataset.printPath);
    });
    main.querySelectorAll('[data-preview-gcode]').forEach(b => {
      b.onclick = () => openGcodePreviewModal(b.dataset.previewGcode);
    });
    main.querySelectorAll('[data-queue-path]').forEach(b => {
      b.onclick = async () => {
        try {
          await apiJson('/api/job-queue/enqueue', { method: 'POST', body: JSON.stringify({ filename: b.dataset.queuePath }) });
          toast(s.jobQueueTitle || 'Job Queue', b.dataset.queuePath.split('/').pop(), 'success');
        } catch (e) {
          toast(S().queueError || 'Queue error', e.message, 'error');
        }
      };
    });
    document.getElementById('btnHideBackups')?.addEventListener('click', () => {
      appState.filesHideBackups = !appState.filesHideBackups;
      renderFilesTab();
    });
    document.getElementById('btnNewFolder')?.addEventListener('click', async () => {
      const name = prompt(s.folderNameLabel || 'Folder name:');
      if (!name || !name.trim()) return;
      const fullPath = dir ? `${dir}/${name.trim()}` : name.trim();
      try {
        await apiJson('/api/files/mkdir', { method: 'POST', body: JSON.stringify({ root: appState.filesRoot, path: fullPath }) });
        loadFiles();
      } catch (e) {
        toast(S().errorTitle || 'Error', e.message, 'error');
      }
    });
    document.getElementById('btnStartQueue')?.addEventListener('click', async () => {
      try { await apiJson('/api/job-queue/start', { method: 'POST', body: '{}' }); } catch (e) { toast(S().errorTitle || 'Error', e.message, 'error'); }
    });
    document.getElementById('btnPauseQueue')?.addEventListener('click', async () => {
      try { await apiJson('/api/job-queue/pause', { method: 'POST', body: '{}' }); } catch (e) { toast(S().errorTitle || 'Error', e.message, 'error'); }
    });
    document.getElementById('btnClearQueue')?.addEventListener('click', async () => {
      if (!confirm(S().confirmClearQueue || 'Clear entire job queue?')) return;
      try { await apiJson('/api/job-queue/clear', { method: 'POST', body: '{}' }); } catch (e) { toast(S().errorTitle || 'Error', e.message, 'error'); }
    });
    main.querySelectorAll('[data-rm-job]').forEach(b => {
      b.onclick = async () => {
        try { await apiJson('/api/job-queue/remove', { method: 'POST', body: JSON.stringify({ jobId: b.dataset.rmJob }) }); } catch (e) { toast(S().errorTitle || 'Error', e.message, 'error'); }
      };
    });
    main.querySelectorAll('[data-del-path]').forEach(b => {
      b.onclick = async () => {
        if (!confirm((S().confirmDelFile || 'Delete "{path}"?').replace('{path}', b.dataset.delPath))) return;
        await apiJson('/api/files/delete', { method: 'POST', body: JSON.stringify({ root: appState.filesRoot, path: b.dataset.delPath }) });
        loadFiles();
      };
    });
    main.querySelectorAll('[data-move-path]').forEach(b => {
      b.onclick = () => openMoveFilesModal([b.dataset.movePath]);
    });
    main.querySelectorAll('[data-play-video]').forEach(b => {
      b.onclick = () => {
        const path = b.dataset.playVideo;
        const url = `/api/files/download?root=${encodeURIComponent(appState.filesRoot)}&path=${encodeURIComponent(path)}&inline=1`;
        openModal(`
          <div class="card-header"><h3 class="card-title">${esc(path)}</h3><button class="btn btn-sm" id="mClose">✕</button></div>
          <video controls autoplay style="width:100%;max-height:72vh;border-radius:10px" src="${url}"></video>
        `, true);
        document.getElementById('mClose').onclick = closeModal;
      };
    });
    main.querySelectorAll('[data-view-image]').forEach(b => {
      b.onclick = () => {
        const path = b.dataset.viewImage;
        const url = `/api/files/download?root=${encodeURIComponent(appState.filesRoot)}&path=${encodeURIComponent(path)}&inline=1`;
        openModal(`
          <div class="card-header"><h3 class="card-title">${esc(path)}</h3><button class="btn btn-sm" id="mClose">✕</button></div>
          <div style="text-align:center;background:#000;border-radius:10px;padding:8px">
            <img src="${url}" style="max-width:100%;max-height:74vh;object-fit:contain" alt="${esc(path)}"/>
          </div>
        `, true);
        document.getElementById('mClose').onclick = closeModal;
      };
    });
    main.querySelectorAll('[data-edit-text]').forEach(b => {
      b.onclick = () => openTextEditorModal(b.dataset.editText);
    });
  }

  function openMoveFilesModal(paths) {
    if (!paths || paths.length === 0) return;
    const s = S();
    const isSingle = paths.length === 1;
    const initial = isSingle ? paths[0] : appState.filesDir;
    openModal(`
      <div class="card-header">
        <h3 class="card-title">${isSingle ? esc(s.moveRenameTitle || 'Move / Rename') : `${esc(s.moveFilesTitle || 'Move files')} (${paths.length})`}</h3>
        <button class="btn btn-sm" id="mClose">✕</button>
      </div>
      <div class="col-stack">
        <div class="field">
          <label>${isSingle ? esc(s.newPathLabel || 'New path / name') : esc(s.targetFolderLabel || 'Target folder')}</label>
          <input id="mMoveDest" class="input" value="${esc(initial)}"/>
        </div>
        <div class="row" style="justify-content:flex-end">
          <button class="btn" id="mCancel">${esc(s.cancel || 'Cancel')}</button>
          <button class="btn btn-primary" id="mSave">${esc(s.save)}</button>
        </div>
      </div>
    `);
    document.getElementById('mClose').onclick = closeModal;
    document.getElementById('mCancel').onclick = closeModal;
    document.getElementById('mSave').onclick = async () => {
      const destClean = document.getElementById('mMoveDest').value.trim().replace(/^\/+|\/+$/g, '');
      try {
        let moved = 0;
        for (const p of paths) {
          const srcFull = `${appState.filesRoot}/${p}`;
          const dstRel = isSingle ? destClean : (destClean ? `${destClean}/${p.split('/').pop()}` : p.split('/').pop());
          if (!dstRel || dstRel === p) continue;
          await apiJson('/api/files/move', {
            method: 'POST',
            body: JSON.stringify({ source: srcFull, dest: `${appState.filesRoot}/${dstRel}` })
          });
          moved++;
        }
        closeModal();
        appState.filesSelected.clear();
        appState.filesSelectionMode = false;
        if (moved > 0) toast(S().moved || 'Moved', `${moved}/${paths.length}`, 'success');
        loadFiles();
      } catch (e) {
        toast(S().moveError || 'Move error', e.message, 'error');
      }
    };
  }

  async function openPrintConfirmModal(path) {
    const s = S();
    openModal(`
      <div class="card-header">
        <h3 class="card-title">${esc(s.startPrint)}</h3>
        <button class="btn btn-sm" id="mClose">✕</button>
      </div>
      <div class="col-stack">
        <div class="row" style="align-items:flex-start;gap:14px">
          <img src="/api/files/thumbnail?path=${encodeURIComponent(path)}" onerror="this.style.display='none'" style="width:110px;height:110px;border-radius:10px;object-fit:cover;background:#0a0e16;border:1px solid var(--border)" alt=""/>
          <div class="col-stack" style="flex:1;min-width:0">
            <strong style="word-break:break-word">${esc(path)}</strong>
            <div id="mPrintMeta" class="subtext">${esc(s.loadingMetadata || 'Loading metadata...')}</div>
          </div>
        </div>
        <div class="row" style="justify-content:flex-end">
          <button class="btn" id="mCancel">${esc(s.cancel || 'Cancel')}</button>
          <button class="btn btn-tonal" id="mEnqueue">${esc(s.addToQueue || 'Add to Queue')}</button>
          <button class="btn btn-primary" id="mConfirmPrint">${esc(s.startPrint)}</button>
        </div>
      </div>
    `);
    document.getElementById('mClose').onclick = closeModal;
    document.getElementById('mCancel').onclick = closeModal;
    document.getElementById('mEnqueue').onclick = async () => {
      try {
        await apiJson('/api/job-queue/enqueue', { method: 'POST', body: JSON.stringify({ filename: path }) });
        closeModal();
        toast(s.jobQueueTitle || 'Job Queue', path.split('/').pop(), 'success');
      } catch (e) {
        toast(S().queueError || 'Queue error', e.message, 'error');
      }
    };
    document.getElementById('mConfirmPrint').onclick = async () => {
      try {
        await apiJson('/api/files/start', { method: 'POST', body: JSON.stringify({ path }) });
        closeModal();
        appState.tab = 'printer';
        renderChrome();
        renderActiveTab();
      } catch (e) {
        toast(S().printStartError || 'Print start error', e.message, 'error');
      }
    };
    try {
      const meta = await apiJson(`/api/files/metadata?path=${encodeURIComponent(path)}`);
      const el = document.getElementById('mPrintMeta');
      if (el) {
        const parts = [];
        if (meta.estimated_time) parts.push(`${s.metadataTime || 'Est. time'}: ${formatDuration(meta.estimated_time)}`);
        const layerParts = [];
        if (meta.layer_height) layerParts.push(`${Number(meta.layer_height).toFixed(2)} mm`);
        if (meta.first_layer_height) layerParts.push(`${s.metadataFirstLayer || 'First layer'} ${Number(meta.first_layer_height).toFixed(2)} mm`);
        if (meta.layer_count) layerParts.push(`${meta.layer_count} ${s.layersWord || 'layers'}`);
        if (meta.object_height) layerParts.push(`H=${Number(meta.object_height).toFixed(1)} mm`);
        if (layerParts.length) parts.push(`${s.metadataLayer || 'Layer'}: ${layerParts.join(' • ')}`);
        const filParts = [];
        if (meta.filament_weight_total) filParts.push(`${Number(meta.filament_weight_total).toFixed(1)} g`);
        if (meta.filament_total) filParts.push(`${(meta.filament_total / 1000).toFixed(2)} m`);
        if (meta.filament_type) filParts.push(meta.filament_type);
        if (filParts.length) parts.push(`${s.metadataFilament || 'Filament'}: ${filParts.join(' • ')}`);
        if (meta.first_layer_extr_temp || meta.first_layer_bed_temp) {
          parts.push(`${s.metadataTemps || 'Temps'}: ${Math.round(meta.first_layer_extr_temp || 0)}°C / ${Math.round(meta.first_layer_bed_temp || 0)}°C`);
        }
        if (meta.slicer) parts.push(`${s.metadataSlicer || 'Slicer'}: ${meta.slicer}${meta.slicer_version ? ' ' + meta.slicer_version : ''}`);
        el.innerHTML = parts.length ? parts.map(pt => `<div>${esc(pt)}</div>`).join('') : esc(s.metadataUnavailable || 'Metadata unavailable');
      }
    } catch {}
  }

  async function openTextEditorModal(path) {
    const s = S();
    const isConfig = appState.filesRoot === 'config';
    openModal(`
      <div class="card-header">
        <h3 class="card-title">${esc(path)}</h3>
        <button class="btn btn-sm" id="mClose">✕</button>
      </div>
      <div class="col-stack">
        <div class="row-between">
          <div class="row">
            <button class="btn btn-primary btn-sm" id="mSaveTxt" disabled>${esc(s.save)}</button>
            ${isConfig ? `<button class="btn btn-tonal btn-sm" id="mSaveRestartTxt" disabled>${esc(s.saveAndRestart || 'Uložit a restartovat FW')}</button>` : ''}
          </div>
          <div class="editor-search-bar">
            <input id="mTxtSearch" class="input" style="width:220px" placeholder="${esc(s.searchInFile || 'Hledat v souboru...')}"/>
            <button class="btn btn-sm" id="mTxtFindNext" type="button">▼</button>
            <span id="mTxtMatches" class="subtext"></span>
          </div>
        </div>
        <textarea id="mTxtArea" class="textarea console-log" style="height:64vh;width:100%" placeholder="${esc(s.loading || 'Loading...')}"></textarea>
      </div>
    `, true);
    document.getElementById('mClose').onclick = closeModal;

    try {
      const res = await fetch(`/api/files/download?root=${encodeURIComponent(appState.filesRoot)}&path=${encodeURIComponent(path)}&inline=1`);
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      const txt = await res.text();
      const ta = document.getElementById('mTxtArea');
      if (!ta) return;
      ta.value = txt;
      const btnSave = document.getElementById('mSaveTxt');
      const btnSaveRst = document.getElementById('mSaveRestartTxt');
      if (btnSave) btnSave.disabled = false;
      if (btnSaveRst) btnSaveRst.disabled = false;

      let lastMatchIdx = -1;
      const searchInp = document.getElementById('mTxtSearch');
      const matchesLbl = document.getElementById('mTxtMatches');
      const updateMatches = (jumpNext) => {
        const q = (searchInp?.value || '').toLowerCase();
        const val = ta.value.toLowerCase();
        if (!q) {
          if (matchesLbl) matchesLbl.textContent = '';
          lastMatchIdx = -1;
          return;
        }
        let count = 0;
        let pos = 0;
        while ((pos = val.indexOf(q, pos)) !== -1) {
          count++;
          pos += q.length;
        }
        if (matchesLbl) matchesLbl.textContent = `${s.matchesCount || 'Shod'}: ${count}`;
        if (jumpNext && count > 0) {
          let nextIdx = val.indexOf(q, lastMatchIdx + 1);
          if (nextIdx === -1) nextIdx = val.indexOf(q, 0);
          lastMatchIdx = nextIdx;
          if (nextIdx !== -1) {
            ta.focus();
            ta.setSelectionRange(nextIdx, nextIdx + q.length);
            const linesBefore = ta.value.slice(0, nextIdx).split('\n').length - 1;
            const totalLines = Math.max(1, ta.value.split('\n').length);
            ta.scrollTop = Math.max(0, (linesBefore / totalLines) * ta.scrollHeight - ta.clientHeight * 0.3);
          }
        }
      };
      searchInp?.addEventListener('input', () => { lastMatchIdx = -1; updateMatches(false); });
      searchInp?.addEventListener('keydown', (e) => { if (e.key === 'Enter') { e.preventDefault(); updateMatches(true); } });
      document.getElementById('mTxtFindNext')?.addEventListener('click', () => updateMatches(true));

      const saveFn = async (restart) => {
        if (btnSave) btnSave.disabled = true;
        if (btnSaveRst) btnSaveRst.disabled = true;
        try {
          await apiJson('/api/files/save-text', {
            method: 'POST',
            body: JSON.stringify({ root: appState.filesRoot, path, content: ta.value, restart })
          });
          closeModal();
          toast(restart ? (S().saveSuccessRestart || 'Saved + FW Restart') : (S().saved || 'Saved'), path, 'success');
          loadFiles();
        } catch (e) {
          toast(S().saveError || 'Save error', e.message, 'error');
          if (btnSave) btnSave.disabled = false;
          if (btnSaveRst) btnSaveRst.disabled = false;
        }
      };
      if (btnSave) btnSave.onclick = () => saveFn(false);
      if (btnSaveRst) btnSaveRst.onclick = () => saveFn(true);
    } catch (e) {
      toast(S().loadFileError || 'File load error', e.message, 'error');
    }
  }

  function meshRgbForRatio(t) {
    const c = Math.max(0, Math.min(1, t));
    let r, g, b;
    if (c < 0.25) {
      const k = c / 0.25;
      r = Math.round(255 * 0.15 * (1 - k));
      g = Math.round(255 * (0.35 + 0.5 * k));
      b = Math.round(255 * 0.95);
    } else if (c < 0.5) {
      const k = (c - 0.25) / 0.25;
      r = Math.round(255 * (0.1 + 0.1 * k));
      g = Math.round(255 * 0.85);
      b = Math.round(255 * (0.95 * (1 - k) + 0.25 * k));
    } else if (c < 0.75) {
      const k = (c - 0.5) / 0.25;
      r = Math.round(255 * (0.2 + 0.75 * k));
      g = Math.round(255 * (0.85 - 0.05 * k));
      b = Math.round(255 * (0.2 * (1 - k)));
    } else {
      const k = (c - 0.75) / 0.25;
      r = Math.round(255 * 0.95);
      g = Math.round(255 * (0.8 * (1 - k) + 0.18 * k));
      b = Math.round(255 * 0.15);
    }
    return `rgb(${r},${g},${b})`;
  }

  function drawBedMeshCanvas(mesh) {
    const canvas = document.getElementById('bedMeshCanvas');
    if (!canvas || !mesh || !Array.isArray(mesh.probedMatrix) || mesh.probedMatrix.length === 0) return;
    const ctx = canvas.getContext('2d');
    const w = canvas.width;
    const h = canvas.height;
    ctx.clearRect(0, 0, w, h);
    const rows = mesh.probedMatrix.length;
    const cols = mesh.probedMatrix[0]?.length || 0;
    if (!rows || !cols) return;
    const minZ = Number(mesh.minZ) || 0;
    const maxZ = Number(mesh.maxZ) || 0;
    const span = Math.abs(maxZ - minZ) > 0.0001 ? (maxZ - minZ) : 0.001;
    const cellW = w / cols;
    const cellH = h / rows;
    for (let r = 0; r < rows; r++) {
      const drawRow = rows - 1 - r; // Y=0 (front) at bottom
      const rowVals = mesh.probedMatrix[r];
      for (let c = 0; c < Math.min(cols, rowVals.length); c++) {
        const z = Number(rowVals[c]) || 0;
        const t = (z - minZ) / span;
        ctx.fillStyle = meshRgbForRatio(t);
        ctx.fillRect(c * cellW, drawRow * cellH, cellW + 0.6, cellH + 0.6);
        ctx.strokeStyle = 'rgba(0,0,0,0.28)';
        ctx.lineWidth = 1;
        ctx.strokeRect(c * cellW, drawRow * cellH, cellW, cellH);
      }
    }
  }

  function openProbeWizardModal() {
    const s = S();
    openModal(`
      <div class="card-header">
        <h3 class="card-title">${esc(s.probeWizardTitle || 'Kalibrace Z (Paper Test)')}</h3>
        <button class="btn btn-sm" id="mClose">✕</button>
      </div>
      <div class="col-stack">
        <div class="subtext">${esc(s.probeWizardHint || '')}</div>
        <button class="btn btn-primary" id="mPwStart">PROBE_CALIBRATE</button>
        <div class="row" style="justify-content:center">
          ${[-0.5, -0.1, -0.05, -0.01].map(v => `<button class="btn btn-sm" data-pw-z="${v}">${v.toFixed(2)}</button>`).join('')}
        </div>
        <div class="row" style="justify-content:center">
          ${[0.01, 0.05, 0.1, 0.5].map(v => `<button class="btn btn-sm" data-pw-z="${v}">+${v.toFixed(2)}</button>`).join('')}
        </div>
        <div class="row">
          <button class="btn btn-danger-soft" style="flex:1" id="mPwAbort">ABORT</button>
          <button class="btn btn-success" style="flex:1" id="mPwAccept">ACCEPT</button>
        </div>
        <button class="btn btn-tonal" id="mPwSaveConfig">SAVE_CONFIG</button>
      </div>
    `);
    document.getElementById('mClose').onclick = closeModal;
    document.getElementById('mPwStart').onclick = () => sendCmd('probe_calibrate');
    document.querySelectorAll('[data-pw-z]').forEach(b => {
      b.onclick = () => sendCmd('testz', { delta: Number(b.dataset.pwZ) });
    });
    document.getElementById('mPwAbort').onclick = () => { sendCmd('probe_abort'); closeModal(); };
    document.getElementById('mPwAccept').onclick = () => { sendCmd('probe_accept'); closeModal(); };
    document.getElementById('mPwSaveConfig').onclick = () => {
      if (confirm(S().confirmSaveConfig || 'Run SAVE_CONFIG?')) {
        sendCmd('save_config');
        closeModal();
      }
    };
  }

  // ---- Tab 2: Control ----
  function renderControlTab() {
    const s = S();
    const p = appState.printer;
    const step = appState.jogStep;
    const ext = appState.extrudeDist;
    const mesh = p.bedMesh || {};
    const hasMeshCard = p.hasBedMesh || (mesh.probedMatrix && mesh.probedMatrix.length > 0) || (mesh.profiles && mesh.profiles.length > 0);
    const powerDevices = p.moonrakerPowerDevices || [];
    const isPrintingOrPaused = p.printState === 'printing' || p.printState === 'paused';

    document.getElementById('mainContent').innerHTML = `
      <div class="grid-2">
        <div class="col-stack">
          <div class="card">
            <div class="card-header">
              <h3 class="card-title">${esc(s.homingMotionTitle || 'Homing & Motion')}</h3>
              <span class="subtext" id="ctrlCoordLine">Homed: ${esc(p.homedAxes ? p.homedAxes.toUpperCase() : '—')} • X:${p.toolheadX?.toFixed(1) ?? '—'} Y:${p.toolheadY?.toFixed(1) ?? '—'} Z:${p.toolheadZ?.toFixed(2) ?? '—'}</span>
            </div>
            <div class="row" style="margin-bottom:12px">
              <button class="btn btn-primary btn-sm" data-home="">${esc(s.homeAll)}</button>
              <button class="btn btn-sm" data-home="X">Home X</button>
              <button class="btn btn-sm" data-home="Y">Home Y</button>
              <button class="btn btn-sm" data-home="Z">Home Z</button>
            </div>
            <div class="row" style="margin-bottom:12px">
              <span class="subtext">${esc(s.stepMmLabel || 'Step (mm):')}</span>
              ${[0.1, 1, 10, 50].map(v => `<button class="chip ${step === v ? 'active' : ''}" data-step="${v}">${v}</button>`).join('')}
            </div>
            <div class="row" style="justify-content:space-around;gap:20px">
              <div class="jog-grid">
                <div></div><button class="btn" data-jog="Y" data-d="${step}">Y+</button><div></div>
                <button class="btn" data-jog="X" data-d="${-step}">X-</button>
                <button class="btn btn-tonal" data-home="X Y">XY</button>
                <button class="btn" data-jog="X" data-d="${step}">X+</button>
                <div></div><button class="btn" data-jog="Y" data-d="${-step}">Y-</button><div></div>
              </div>
              <div class="col-stack">
                <button class="btn" data-jog="Z" data-d="${step}">Z+</button>
                <button class="btn btn-tonal" data-home="Z">Z0</button>
                <button class="btn" data-jog="Z" data-d="${-step}">Z-</button>
              </div>
            </div>
          </div>

          <div class="card">
            <div class="card-header"><h3 class="card-title">${esc(s.extruderHeadsTitle || 'Extruder & Heads')}</h3></div>
            <div class="row" style="margin-bottom:10px">
              ${(p.toolheads || []).map((t, idx) => {
                const hf = resolveHeadFilament(t, t.index != null ? t.index : idx);
                return `<button class="chip ${p.activeExtruder === t.objectName ? 'active' : ''}" data-sel-tool="${t.index}" style="display:inline-flex;align-items:center;gap:6px"><span style="width:9px;height:9px;border-radius:50%;background:${esc(hf.colorCss)};display:inline-block;border:1px solid rgba(255,255,255,.25)"></span>${esc(t.label)} • ${esc(hf.material)}</button>`;
              }).join('')}
              ${(p.toolheads?.length || 0) > 1 ? `<button class="btn btn-sm" id="btnDetachTool">Detach</button>` : ''}
            </div>
            <div class="row" style="margin-bottom:10px">
              <span class="subtext">${esc(s.lengthMmLabel || 'Length (mm):')}</span>
              ${[5, 10, 25, 50].map(v => `<button class="chip ${ext === v ? 'active' : ''}" data-ext-dist="${v}">${v}</button>`).join('')}
            </div>
            <div class="row">
              <button class="btn btn-tonal" id="btnExtrude">Extrude +${ext} mm</button>
              <button class="btn" id="btnRetract">Retract -${ext} mm</button>
            </div>
          </div>

          ${powerDevices.length > 0 ? `
            <div class="card col-stack">
              <div class="card-header"><h3 class="card-title">${esc(s.moonrakerPowerTitle || 'Moonraker napájení')}</h3></div>
              ${powerDevices.map(dev => {
                const locked = dev.lockedWhilePrinting && isPrintingOrPaused;
                return `
                  <div class="row-between">
                    <div>
                      <div style="font-weight:600;font-size:13px">${esc(dev.device)}</div>
                      <div class="subtext">${esc([dev.type, locked ? (s.lockedPrinting || 'Zamčeno při tisku') : ''].filter(Boolean).join(' • '))}</div>
                    </div>
                    <label class="switch">
                      <input type="checkbox" data-mpower="${esc(dev.device)}" ${dev.isOn ? 'checked' : ''} ${locked ? 'disabled' : ''}/>
                    </label>
                  </div>
                `;
              }).join('')}
            </div>
          ` : ''}
        </div>

        <div class="col-stack">
          ${hasMeshCard ? `
            <div class="card col-stack">
              <div class="card-header">
                <div>
                  <h3 class="card-title">${esc(s.bedMeshTitle || 'Bed Mesh')}</h3>
                  ${mesh.activeProfile ? `<div class="subtext" style="color:var(--primary)">${esc(s.bedMeshActive || 'Aktivní')}: ${esc(mesh.activeProfile)}</div>` : ''}
                </div>
                ${(mesh.probedMatrix && mesh.probedMatrix.length > 0) ? `<strong style="color:var(--success)">Δ ${(Number(mesh.variance) || 0).toFixed(3)} mm</strong>` : ''}
              </div>
              ${(mesh.probedMatrix && mesh.probedMatrix.length > 0) ? `
                <canvas id="bedMeshCanvas" class="bed-mesh-canvas" width="480" height="200"></canvas>
                <div class="row-between subtext">
                  <span style="color:#60a5fa">Min: ${(Number(mesh.minZ) || 0) >= 0 ? '+' : ''}${(Number(mesh.minZ) || 0).toFixed(3)} mm</span>
                  <span>${mesh.probedMatrix[0]?.length || 0}×${mesh.probedMatrix.length} (${Math.round(mesh.meshMinX || 0)}..${Math.round(mesh.meshMaxX || 0)} × ${Math.round(mesh.meshMinY || 0)}..${Math.round(mesh.meshMaxY || 0)})</span>
                  <span style="color:#f87171">Max: ${(Number(mesh.maxZ) || 0) >= 0 ? '+' : ''}${(Number(mesh.maxZ) || 0).toFixed(3)} mm</span>
                </div>
              ` : `<div class="subtext">${esc(s.bedMeshEmpty || 'Žádný aktivní mesh')}</div>`}
              ${(mesh.profiles && mesh.profiles.length > 0) ? `
                <div class="row">
                  ${mesh.profiles.map(prof => `
                    <span class="chip ${prof === mesh.activeProfile ? 'active' : ''}" style="gap:6px">
                      <span data-bm-load="${esc(prof)}" style="cursor:pointer">${esc(prof)}</span>
                      <span data-bm-del="${esc(prof)}" style="cursor:pointer;opacity:0.75">✕</span>
                    </span>
                  `).join('')}
                </div>
              ` : ''}
              <div class="row">
                <button class="btn btn-primary btn-sm" id="btnBmCalibrate">${esc(s.bedMeshCalibrate || 'Kalibrovat')}</button>
                ${(mesh.probedMatrix && mesh.probedMatrix.length > 0) ? `
                  <button class="btn btn-tonal btn-sm" id="btnBmSaveAs">${esc(s.bedMeshSaveAs || 'Uložit profil')}</button>
                  <button class="btn btn-sm" id="btnBmClear">${esc(s.bedMeshClear || 'Vyčistit')}</button>
                ` : ''}
              </div>
            </div>
          ` : ''}

          <div class="card col-stack">
            <div class="card-header"><h3 class="card-title">${esc(s.calibrationTitle || 'Kalibrace & Input Shaper')}</h3></div>
            ${(() => {
              const disCal = p.printState === 'printing' ? 'disabled' : '';
              return `
            <div class="row">
              <button class="btn btn-tonal btn-sm" id="btnBedMesh" ${disCal}>${esc(s.bedMesh)}</button>
              <button class="btn btn-sm" id="btnEddyTap" ${disCal}>EDDYng Tap</button>
              ${p.hasProbe ? `<button class="btn btn-tonal btn-sm" id="btnProbeWizard" ${disCal}>${esc(s.probeWizardBtn || 'Paper Test')}</button>` : ''}
              ${p.hasZTilt ? `<button class="btn btn-sm" id="btnZTiltAdjust" ${disCal}>Z_TILT_ADJUST</button>` : ''}
              ${p.hasQuadGantryLevel ? `<button class="btn btn-sm" id="btnQuadGantryLevel" ${disCal}>QUAD_GANTRY_LEVEL</button>` : ''}
              <button class="btn btn-sm" id="btnScrewsTilt" ${disCal}>${esc(s.screwsTiltBtn || 'SCREWS_TILT')}</button>
              <button class="btn btn-primary btn-sm" id="btnSaveConfig" ${disCal}>${esc(s.saveConfig)}</button>
            </div>
            ${p.hasInputShaper ? `
              <div class="row-between" style="padding:8px 10px;background:var(--surface-2);border-radius:10px;border:1px solid var(--border)">
                <div>
                  <div style="font-weight:700;font-size:13px">${esc(s.inputShaperTitle || 'Input Shaper')}</div>
                  <div class="subtext">X: ${esc((p.shaperTypeX || '—').toUpperCase())} @ ${(Number(p.shaperFreqX) || 0).toFixed(1)} Hz • Y: ${esc((p.shaperTypeY || '—').toUpperCase())} @ ${(Number(p.shaperFreqY) || 0).toFixed(1)} Hz</div>
                </div>
                <button class="btn btn-sm" id="btnShaperCalibrate" ${disCal}>${esc(s.shaperCalibrateBtn || 'Kalibrovat Shaper')}</button>
              </div>
            ` : ''}
            <div class="row">
              <select class="select input-inline" id="selPidHeater" ${disCal}>
                ${(p.toolheads || []).map(t => `<option value="${esc(t.objectName)}">${esc(t.label)}</option>`).join('')}
                <option value="heater_bed">Bed</option>
              </select>
              <input class="input input-inline" id="inpPidTemp" type="number" value="210" style="width:90px" ${disCal}/>
              <button class="btn btn-tonal btn-sm" id="btnPidRun" ${disCal}>${esc(s.pidTune)}</button>
            </div>`;
            })()}
            <div class="row">
              <button class="btn btn-warning btn-sm" id="btnRestartKlipper">${esc(s.restartKlipper)}</button>
              <button class="btn btn-warning btn-sm" id="btnFwRestart">${esc(s.fwRestart)}</button>
              <button class="btn btn-danger-soft btn-sm" id="btnRebootHost">${esc(s.rebootHost)}</button>
            </div>
          </div>

          ${(() => {
            const pb = p.pandaBreath || {};
            const ghs = p.genericHeaters || [];
            if (!pb.detected && ghs.length === 0) return '';
            const primaryGh = ghs.find(g => g.isBreath || (pb.heaterObjectName && g.objectName === pb.heaterObjectName));
            const extraGhs = ghs.filter(g => !pb.detected || (g.objectName !== pb.heaterObjectName && !g.isBreath));
            let html = '';
            if (pb.detected) {
              const cTemp = pb.chamberTemp != null ? Number(pb.chamberTemp) : (primaryGh ? Number(primaryGh.temp) : null);
              const tTemp = (pb.targetTemp > 0 || !primaryGh) ? Number(pb.targetTemp || 0) : Number(primaryGh.target || 0);
              const pwr = pb.heaterDemand != null ? Number(pb.heaterDemand) : (primaryGh ? Number(primaryGh.power || 0) * 100 : null);
              const sensorWarn = [pb.chamberStatus, pb.ptcStatus].filter(x => x && !/^ok$/i.test(x) && !/^uninit$/i.test(x)).filter((v, i, a) => a.indexOf(v) === i).join(', ');
              const hasAlert = pb.fault || pb.inhibited || !!pb.protocolError || pb.connected === false || !!sensorWarn;
              const statusLbl = pb.connected === false ? (s.offline || 'Offline') : pb.fault ? (s.faultLabel || 'Fault') : pb.inhibited ? (s.inhibitedLabel || 'Inhibited') : (pb.heating || tTemp > 0.5) ? (s.heatingLabel || 'Heating') : (s.idleLabel || 'Idle');
              const statusColor = (pb.connected === false || pb.fault) ? 'var(--danger)' : pb.inhibited ? '#f59e0b' : (pb.heating || tTemp > 0.5) ? '#ef4444' : 'var(--success)';
              const meta = [pb.mode, pb.source, pb.firmwareVersion ? 'v' + pb.firmwareVersion : ''].filter(Boolean).join(' • ');
              const breathMacros = (p.macroInfos || []).filter(m => !m.isHidden && (m.name.toUpperCase().includes('DRAGONBREATH') || m.name.toUpperCase().includes('PANDA_BREATH')) && !/^DRAGONBREATH_RESET$/i.test(m.name) && !/^PANDA_BREATH_RESET$/i.test(m.name) && (!m.params || m.params.length === 0));
              html += `
                <div class="card col-stack">
                  <div class="card-header">
                    <div>
                      <h3 class="card-title">${esc(pb.backend || s.pandaBreathTitle || 'Panda Breath')}</h3>
                      ${meta ? `<div class="subtext">${esc(meta)}</div>` : ''}
                    </div>
                    <span class="chip" style="border-color:${statusColor};color:${statusColor};font-weight:700">${esc(statusLbl)}</span>
                  </div>
                  ${hasAlert ? `
                    <div class="row-between" style="padding:8px 10px;border-radius:8px;background:rgba(239,68,68,.14);border:1px solid var(--danger)">
                      <div class="subtext" style="color:var(--danger)">
                        ${esc([pb.faultReason, pb.protocolError, sensorWarn].filter(Boolean).join(' • ') || (pb.connected === false ? (s.offline || 'Offline') : pb.inhibited ? (s.inhibitedLabel || 'Inhibited') : (s.faultLabel || 'Fault')))}
                      </div>
                      ${(pb.hasResetCommand || pb.fault) ? `<button class="btn btn-sm btn-danger-soft" id="btnBreathReset">${esc(s.resetFaultBtn || 'Reset')}</button>` : ''}
                    </div>
                  ` : ''}
                  <div class="metric-grid">
                    <div class="metric-box static">
                      <div class="metric-label">${esc(s.chamberTempLabel || 'Chamber')}</div>
                      <div class="metric-value">${cTemp != null ? cTemp.toFixed(1) + '°C' : '—'}</div>
                      <div class="metric-sub">${esc(s.targetLabel || 'Target')}: ${tTemp.toFixed(0)}°C</div>
                    </div>
                    ${pb.ptcTemp != null ? `<div class="metric-box static"><div class="metric-label">${esc(s.ptcTempLabel || 'PTC')}</div><div class="metric-value">${Number(pb.ptcTemp).toFixed(1)}°C</div></div>` : ''}
                    ${pb.filterTemp != null ? `<div class="metric-box static"><div class="metric-label">${esc(s.filterTempLabel || 'Filter')}</div><div class="metric-value">${Number(pb.filterTemp).toFixed(1)}°C</div></div>` : ''}
                    ${pwr != null ? `<div class="metric-box static"><div class="metric-label">${esc(s.heaterPowerLabel || 'Power')}</div><div class="metric-value">${Math.max(0, Math.min(100, pwr)).toFixed(0)}%</div></div>` : ''}
                    ${pb.fanPercent != null ? `<div class="metric-box static"><div class="metric-label">${esc(s.fansTitle || 'Fan')}</div><div class="metric-value">${pb.fanPercent}%</div>${pb.fanReason ? `<div class="metric-sub">${esc(pb.fanReason)}</div>` : ''}</div>` : ''}
                    ${pb.humidity != null ? `<div class="metric-box static"><div class="metric-label">${esc(s.humidityLabel || 'Humidity')}</div><div class="metric-value">${Number(pb.humidity).toFixed(0)}%</div></div>` : ''}
                    ${pb.vocIndex != null ? `<div class="metric-box static"><div class="metric-label">${esc(s.vocLabel || 'VOC')}</div><div class="metric-value">${Number(pb.vocIndex).toFixed(0)}</div></div>` : ''}
                    ${pb.dryingRunning ? `<div class="metric-box static"><div class="metric-label">${esc(s.dryingLabel || 'Drying')}</div><div class="metric-value">${pb.dryingRemainMin} min</div></div>` : ''}
                  </div>
                  <div class="row">
                    ${[0, 40, 50, 60, 70].map(t => `<button class="chip ${Math.round(tTemp) === t ? 'active' : ''}" data-breath-preset="${t}">${t === 0 ? '0° Off' : t + '°C'}</button>`).join('')}
                    ${pb.filterPinObjectName ? `<button class="chip ${pb.filterFanOn ? 'active' : ''}" id="btnBreathFilter">${esc(s.filterFanBtn || 'Filtration (HEPA)')}</button>` : ''}
                  </div>
                  <div class="row">
                    <input class="input input-inline" id="inpBreathTemp" type="number" value="${Math.round(tTemp)}" style="width:90px"/>
                    <button class="btn btn-primary btn-sm" id="btnBreathSet">${esc(s.set)}</button>
                    ${(pb.hasM191 || pb.heaterName) ? `<button class="btn btn-tonal btn-sm" id="btnBreathWait">${esc(s.waitTempBtn || 'Wait (M191)')}</button>` : ''}
                  </div>
                  ${breathMacros.length > 0 ? `<div class="row">${breathMacros.map(m => `<button class="chip" data-breath-macro="${esc(m.name)}">${esc(m.name)}</button>`).join('')}</div>` : ''}
                </div>
              `;
            }
            if (extraGhs.length > 0) {
              html += `
                <div class="card col-stack">
                  <div class="card-header"><h3 class="card-title">${esc(s.chamberHeatersTitle || 'Chamber Heaters')}</h3></div>
                  ${extraGhs.map((gh, gi) => `
                    <div class="col-stack" style="padding:8px 10px;background:var(--surface-2);border-radius:10px;border:1px solid var(--border)">
                      <div class="row-between">
                        <strong>${esc(gh.label)}</strong>
                        <span class="subtext">${(Number(gh.temp) || 0).toFixed(1)}°C / ${(Number(gh.target) || 0).toFixed(0)}°C (${Math.round((Number(gh.power) || 0) * 100)}%)</span>
                      </div>
                      <div class="row">
                        ${[0, 40, 50, 60, 70].map(t => `<button class="chip ${Math.round(gh.target || 0) === t ? 'active' : ''}" data-gh-preset="${t}" data-gh-name="${esc(gh.heaterName)}">${t === 0 ? '0° Off' : t + '°C'}</button>`).join('')}
                      </div>
                      <div class="row">
                        <input class="input input-inline" id="inpGhTemp_${gi}" type="number" value="${Math.round(gh.target || 0)}" style="width:90px"/>
                        <button class="btn btn-primary btn-sm" data-gh-set="${gi}" data-gh-name="${esc(gh.heaterName)}">${esc(s.set)}</button>
                        <button class="btn btn-tonal btn-sm" data-gh-wait="${gi}" data-gh-name="${esc(gh.heaterName)}">${esc(s.waitTempBtn || 'Wait (M191)')}</button>
                      </div>
                    </div>
                  `).join('')}
                </div>
              `;
            }
            return html;
          })()}
        </div>
      </div>
    `;

    drawBedMeshCanvas(mesh);

    const main = document.getElementById('mainContent');
    main.querySelectorAll('[data-home]').forEach(b => b.onclick = () => sendCmd('home', { axes: b.dataset.home }));
    main.querySelectorAll('[data-step]').forEach(b => b.onclick = () => { appState.jogStep = Number(b.dataset.step); renderControlTab(); });
    main.querySelectorAll('[data-jog]').forEach(b => b.onclick = () => sendCmd('jog', { axis: b.dataset.jog, dist: Number(b.dataset.d), feedrate: b.dataset.jog === 'Z' ? 900 : 6000 }));
    main.querySelectorAll('[data-sel-tool]').forEach(b => b.onclick = () => sendCmd('select_tool', { index: Number(b.dataset.selTool) }));
    document.getElementById('btnDetachTool')?.addEventListener('click', () => sendCmd('detach_tool'));
    main.querySelectorAll('[data-ext-dist]').forEach(b => b.onclick = () => { appState.extrudeDist = Number(b.dataset.extDist); renderControlTab(); });
    document.getElementById('btnExtrude').onclick = () => sendCmd('extrude', { dist: appState.extrudeDist });
    document.getElementById('btnRetract').onclick = () => sendCmd('extrude', { dist: -appState.extrudeDist });
    document.getElementById('btnBedMesh').onclick = () => sendCmd('bed_mesh');
    document.getElementById('btnProbeWizard')?.addEventListener('click', openProbeWizardModal);
    document.getElementById('btnZTiltAdjust')?.addEventListener('click', () => sendCmd('z_tilt_adjust'));
    document.getElementById('btnQuadGantryLevel')?.addEventListener('click', () => sendCmd('quad_gantry_level'));
    document.getElementById('btnScrewsTilt')?.addEventListener('click', () => sendCmd('screws_tilt'));
    document.getElementById('btnShaperCalibrate')?.addEventListener('click', () => sendCmd('shaper_calibrate'));
    document.getElementById('btnEddyTap').onclick = () => sendCmd('gcode', { script: 'PROBE_EDDY_NG_TAP' });
    document.getElementById('btnSaveConfig').onclick = () => { if (confirm(S().confirmSaveConfig || 'Run SAVE_CONFIG?')) sendCmd('save_config'); };
    document.getElementById('btnPidRun').onclick = () => {
      const h = document.getElementById('selPidHeater').value;
      const t = parseInt(document.getElementById('inpPidTemp').value, 10) || 200;
      sendCmd('pid_calibrate', { heater: h, target: t });
    };
    document.getElementById('btnRestartKlipper').onclick = () => sendCmd('restart_klipper');
    document.getElementById('btnFwRestart').onclick = () => sendCmd('firmware_restart');
    document.getElementById('btnRebootHost').onclick = () => { if (confirm(S().confirmRebootHost || 'Reboot host?')) sendCmd('reboot_host'); };

    const pbObj = p.pandaBreath || {};
    document.getElementById('btnBreathReset')?.addEventListener('click', () => sendCmd('breath_reset'));
    document.getElementById('btnBreathFilter')?.addEventListener('click', () => sendCmd('breath_filter', { on: !pbObj.filterFanOn }));
    main.querySelectorAll('[data-breath-preset]').forEach(b => {
      b.onclick = () => sendCmd('chamber_temp', { heaterName: pbObj.heaterName || '', target: Number(b.dataset.breathPreset) });
    });
    document.getElementById('btnBreathSet')?.addEventListener('click', () => {
      const t = parseInt(document.getElementById('inpBreathTemp')?.value || '0', 10) || 0;
      sendCmd('chamber_temp', { heaterName: pbObj.heaterName || '', target: t });
    });
    document.getElementById('btnBreathWait')?.addEventListener('click', () => {
      const t = parseInt(document.getElementById('inpBreathTemp')?.value || '0', 10) || 0;
      sendCmd('chamber_wait', { heaterName: pbObj.heaterName || '', target: t });
    });
    main.querySelectorAll('[data-breath-macro]').forEach(b => {
      b.onclick = () => sendCmd('gcode', { script: b.dataset.breathMacro });
    });
    main.querySelectorAll('[data-gh-preset]').forEach(b => {
      b.onclick = () => sendCmd('chamber_temp', { heaterName: b.dataset.ghName || '', target: Number(b.dataset.ghPreset) });
    });
    main.querySelectorAll('[data-gh-set]').forEach(b => {
      b.onclick = () => {
        const t = parseInt(document.getElementById(`inpGhTemp_${b.dataset.ghSet}`)?.value || '0', 10) || 0;
        sendCmd('chamber_temp', { heaterName: b.dataset.ghName || '', target: t });
      };
    });
    main.querySelectorAll('[data-gh-wait]').forEach(b => {
      b.onclick = () => {
        const t = parseInt(document.getElementById(`inpGhTemp_${b.dataset.ghWait}`)?.value || '0', 10) || 0;
        sendCmd('chamber_wait', { heaterName: b.dataset.ghName || '', target: t });
      };
    });

    main.querySelectorAll('[data-bm-load]').forEach(el => {
      el.onclick = () => sendCmd('bed_mesh_load', { name: el.dataset.bmLoad });
    });
    main.querySelectorAll('[data-bm-del]').forEach(el => {
      el.onclick = (e) => {
        e.stopPropagation();
        if (confirm((S().confirmDelMeshProfile || 'Delete Bed Mesh profile "{name}"?').replace('{name}', el.dataset.bmDel))) {
          sendCmd('bed_mesh_remove', { name: el.dataset.bmDel });
        }
      };
    });
    document.getElementById('btnBmCalibrate')?.addEventListener('click', () => sendCmd('bed_mesh'));
    document.getElementById('btnBmClear')?.addEventListener('click', () => sendCmd('bed_mesh_clear'));
    document.getElementById('btnBmSaveAs')?.addEventListener('click', () => {
      const name = prompt(s.bedMeshProfileName || 'Profile name:', mesh.activeProfile || 'default');
      if (name && name.trim()) sendCmd('bed_mesh_save', { name: name.trim() });
    });
    main.querySelectorAll('[data-mpower]').forEach(chk => {
      chk.onchange = async () => {
        try {
          await apiJson('/api/power/device', {
            method: 'POST',
            body: JSON.stringify({ device: chk.dataset.mpower, action: chk.checked ? 'on' : 'off' })
          });
        } catch (e) {
          toast(S().powerError || 'Power error', e.message, 'error');
        }
      };
    });
  }

  function openMacroParamsModal(macro) {
    const s = S();
    openModal(`
      <div class="card-header">
        <h3 class="card-title">${esc(macro.name)} — ${esc(s.macroParamsTitle || 'Parametry makra')}</h3>
        <button class="btn btn-sm" id="mClose">✕</button>
      </div>
      <div class="col-stack">
        ${macro.description ? `<div class="subtext">${esc(macro.description)}</div>` : ''}
        ${(macro.params || []).map((pm, i) => `
          <div class="field">
            <label>${esc(pm.name)}</label>
            <input class="input" data-macro-param="${esc(pm.name)}" id="mParam_${i}" value="${esc(pm.defaultValue || '')}" placeholder="${esc(pm.defaultValue || '')}"/>
          </div>
        `).join('')}
        <div class="row" style="justify-content:flex-end">
          <button class="btn" id="mCancel">${esc(s.cancel || 'Zrušit')}</button>
          <button class="btn btn-primary" id="mRunMacro">${esc(s.runMacro || 'Spustit makro')}</button>
        </div>
      </div>
    `);
    document.getElementById('mClose').onclick = closeModal;
    document.getElementById('mCancel').onclick = closeModal;
    document.getElementById('mRunMacro').onclick = () => {
      const args = [];
      document.querySelectorAll('[data-macro-param]').forEach(inp => {
        const val = inp.value.trim();
        if (val) args.push(val.includes(' ') ? `${inp.dataset.macroParam}="${val}"` : `${inp.dataset.macroParam}=${val}`);
      });
      const cmd = args.length ? `${macro.name} ${args.join(' ')}` : macro.name;
      sendCmd('gcode', { script: cmd });
      closeModal();
    };
  }

  // ---- Tab 3: Console & Macros ----
  function renderConsoleTab(fullRebuild = true) {
    const s = S();
    const p = appState.printer;
    const main = document.getElementById('mainContent');

    const updateAutocompleteAndHistory = () => {
      const inp = document.getElementById('inpGcode');
      const acBox = document.getElementById('consoleAutocompleteBox');
      const hintBox = document.getElementById('consoleHelpHint');
      const histBox = document.getElementById('consoleHistoryBox');
      if (!inp) return;
      const typed = inp.value.trim().split(/\s+/)[0].toUpperCase();
      const helpMap = p.gcodeHelp || {};
      const allCmds = Array.from(new Set([...Object.keys(helpMap), ...(p.macros || [])])).sort();
      if (acBox && hintBox) {
        if (typed.length >= 1) {
          const matches = allCmds.filter(c => c.toUpperCase().includes(typed)).slice(0, 8);
          acBox.innerHTML = matches.map(c => `<button type="button" class="chip" data-ac-cmd="${esc(c)}">${esc(c)}</button>`).join('');
          acBox.querySelectorAll('[data-ac-cmd]').forEach(b => {
            b.onclick = () => {
              inp.value = b.dataset.acCmd + ' ';
              inp.focus();
              updateAutocompleteAndHistory();
            };
          });
          const exactHelp = helpMap[typed] || (matches[0] ? helpMap[matches[0]] : '');
          hintBox.textContent = exactHelp ? `${matches[0] || typed}: ${exactHelp}` : '';
        } else {
          acBox.innerHTML = '';
          hintBox.textContent = '';
        }
      }
      if (histBox) {
        const uniq = [...new Set(appState.cmdHistory)].slice(0, 8);
        histBox.innerHTML = uniq.length
          ? `<span class="subtext">${esc(s.consoleHistory || 'Historie')}:</span>` + uniq.map(c => `<button type="button" class="chip" data-hist-cmd="${esc(c)}">${esc(c)}</button>`).join('')
          : '';
        histBox.querySelectorAll('[data-hist-cmd]').forEach(b => {
          b.onclick = () => {
            inp.value = b.dataset.histCmd;
            inp.focus();
            updateAutocompleteAndHistory();
          };
        });
      }
    };

    if (fullRebuild || !document.getElementById('consoleRoot')) {
      main.innerHTML = `
        <div id="consoleRoot" class="grid-2">
          <div class="card col-stack">
            <div class="card-header">
              <h3 class="card-title">${esc(s.tabConsole)}</h3>
              <div class="row">
                <label class="switch" style="font-size:12px">
                  <input type="checkbox" id="chkHideTemps" ${appState.consoleHideTemps ? 'checked' : ''}/>
                  <span>${esc(s.consoleHideTemps || 'Skrýt stav/teploty')}</span>
                </label>
                <button class="btn btn-sm" id="btnClearConsole">${esc(s.clear)}</button>
              </div>
            </div>
            <div id="consoleLogBox" class="console-log"></div>
            <div id="consoleHistoryBox" class="autocomplete-chips"></div>
            <div id="consoleAutocompleteBox" class="autocomplete-chips"></div>
            <div id="consoleHelpHint" class="subtext"></div>
            <div class="row">
              <input id="inpGcode" class="input" style="flex:1" placeholder="${esc(s.consolePlaceholder)}"/>
              <button class="btn btn-primary" id="btnSendGcode">${esc(s.sendBtn || 'Send')}</button>
            </div>
          </div>
          <div class="card col-stack">
            <div class="card-header">
              <h3 class="card-title">${esc(s.macrosTitle)}</h3>
              <label class="switch" style="font-size:12px">
                <input type="checkbox" id="chkShowHiddenMacros" ${appState.showHiddenMacros ? 'checked' : ''}/>
                <span>${esc(s.hiddenMacros || 'Zobrazit _makra')}</span>
              </label>
            </div>
            <div id="macroListBox" class="row"></div>
          </div>
        </div>
      `;
      const inp = document.getElementById('inpGcode');
      const submit = () => {
        const cmd = inp.value.trim();
        if (!cmd) return;
        appState.cmdHistory.unshift(cmd);
        appState.cmdHistory = appState.cmdHistory.slice(0, 40);
        appState.cmdHistoryIdx = -1;
        inp.value = '';
        sendCmd('gcode', { script: cmd });
        updateAutocompleteAndHistory();
      };
      document.getElementById('btnSendGcode').onclick = submit;
      inp.oninput = updateAutocompleteAndHistory;
      inp.onkeydown = (e) => {
        if (e.key === 'Enter') submit();
        else if (e.key === 'ArrowUp') {
          e.preventDefault();
          if (appState.cmdHistoryIdx + 1 < appState.cmdHistory.length) {
            appState.cmdHistoryIdx++;
            inp.value = appState.cmdHistory[appState.cmdHistoryIdx];
          }
        } else if (e.key === 'ArrowDown') {
          e.preventDefault();
          if (appState.cmdHistoryIdx > 0) {
            appState.cmdHistoryIdx--;
            inp.value = appState.cmdHistory[appState.cmdHistoryIdx];
          } else {
            appState.cmdHistoryIdx = -1;
            inp.value = '';
          }
        }
      };
      document.getElementById('btnClearConsole').onclick = () => sendCmd('clear_console');
      document.getElementById('chkHideTemps').onchange = (e) => {
        appState.consoleHideTemps = e.target.checked;
        renderConsoleTab(false);
      };
      document.getElementById('chkShowHiddenMacros').onchange = (e) => {
        appState.showHiddenMacros = e.target.checked;
        renderConsoleTab(false);
      };
      updateAutocompleteAndHistory();
    }

    const logBox = document.getElementById('consoleLogBox');
    if (logBox) {
      const atBottom = logBox.scrollHeight - logBox.scrollTop - logBox.clientHeight < 40;
      const noiseRegex = /^(ok(\s|$)|B:\s*-?\d|T\d*:\s*-?\d|echo:\s*ok$)/i;
      const entries = (p.consoleLog || []).filter(entry => {
        if (!appState.consoleHideTemps || entry.isCommand) return true;
        const txt = (entry.text || '').trim();
        return !noiseRegex.test(txt);
      });
      logBox.innerHTML = entries.map(entry => {
        const cls = entry.isCommand ? 'console-line-cmd' : (entry.text.startsWith('!!') ? 'console-line-err' : 'console-line-ok');
        return `<div class="${cls}">${esc(entry.text)}</div>`;
      }).join('');
      if (atBottom) logBox.scrollTop = logBox.scrollHeight;
    }

    const macroBox = document.getElementById('macroListBox');
    if (macroBox) {
      const rawInfos = (p.macroInfos && p.macroInfos.length > 0)
        ? p.macroInfos
        : (p.macros || []).map(m => ({ name: m, description: '', params: [] }));
      const visibleMacros = rawInfos.filter(m => appState.showHiddenMacros || !m.name.startsWith('_'));
      const macroKey = visibleMacros.map(m => `${m.name}:${(m.params || []).length}`).join('|');
      if (macroBox.dataset.macroKey !== macroKey) {
        macroBox.dataset.macroKey = macroKey;
        macroBox.innerHTML = visibleMacros.length === 0
          ? `<span class="subtext">—</span>`
          : visibleMacros.map((m, idx) => {
              const hasParams = m.params && m.params.length > 0;
              return `<button class="btn btn-sm ${hasParams ? 'btn-tonal' : ''}" data-macro-idx="${idx}" title="${esc(m.description || '')}">${esc(m.name)}${hasParams ? ' ⚙' : ''}</button>`;
            }).join('');
        macroBox.querySelectorAll('[data-macro-idx]').forEach(b => {
          b.onclick = () => {
            const m = visibleMacros[Number(b.dataset.macroIdx)];
            if (!m) return;
            if (m.params && m.params.length > 0) openMacroParamsModal(m);
            else sendCmd('gcode', { script: m.name });
          };
        });
      }
    }
  }

  function openSpoolmanModal() {
    const s = S();
    const renderBody = (query = '') => {
      const p = appState.printer;
      const spools = (p.spoolmanSpools || []).filter(sp => {
        if (!query.trim()) return true;
        const q = query.trim().toLowerCase();
        return `${sp.vendor} ${sp.name} ${sp.material} #${sp.id}`.toLowerCase().includes(q);
      });
      openModal(`
        <div class="card-header">
          <h3 class="card-title">${esc(s.spoolmanTitle || 'Spoolman')}</h3>
          <button class="btn btn-sm" id="mClose">✕</button>
        </div>
        <div class="col-stack">
          <input class="input" id="mSpoolSearch" value="${esc(query)}" placeholder="${esc(s.spoolmanSearchPlaceholder || 'Hledat cívku...')}"/>
          <div class="col-stack" style="max-height:52vh;overflow-y:auto">
            ${spools.length === 0 ? `<div class="subtext">${esc(s.spoolmanNone || 'Žádná cívka')}</div>` : spools.map(sp => {
              const selected = sp.id === p.spoolmanActiveId;
              const colorCss = sp.colorHex ? `#${String(sp.colorHex).replace(/^#/, '').slice(0, 6)}` : '#64748b';
              return `
                <div class="file-row ${selected ? 'selected-row' : ''}" data-pick-spool="${sp.id}" style="cursor:pointer">
                  <span class="spool-dot" style="background:${esc(colorCss)}"></span>
                  <div class="file-meta">
                    <div class="file-name">${esc(`${sp.vendor} ${sp.name}`.trim())}</div>
                    <div class="subtext">#${sp.id} • ${esc(sp.material)} • ${Math.round(sp.remainingWeightG || 0)} / ${Math.round(sp.initialWeightG || 0)} g</div>
                  </div>
                  ${selected ? '<span class="chip active">✓</span>' : ''}
                </div>
              `;
            }).join('')}
          </div>
          <div class="row" style="justify-content:flex-end">
            ${p.spoolmanActiveId != null ? `<button class="btn btn-danger-soft" id="mSpoolClear">${esc(s.spoolmanClear || 'Odebrat')}</button>` : ''}
            <button class="btn" id="mSpoolCancel">${esc(s.close || 'Zavřít')}</button>
          </div>
        </div>
      `);
      document.getElementById('mClose').onclick = closeModal;
      document.getElementById('mSpoolCancel').onclick = closeModal;
      const inp = document.getElementById('mSpoolSearch');
      if (inp) {
        inp.focus();
        inp.setSelectionRange(inp.value.length, inp.value.length);
        inp.oninput = (e) => renderBody(e.target.value);
      }
      document.querySelectorAll('[data-pick-spool]').forEach(el => {
        el.onclick = async () => {
          try {
            await apiJson('/api/spoolman/select', { method: 'POST', body: JSON.stringify({ spoolId: Number(el.dataset.pickSpool) }) });
            closeModal();
          } catch (e) {
            toast('Spoolman', e.message, 'error');
          }
        };
      });
      document.getElementById('mSpoolClear')?.addEventListener('click', async () => {
        try {
          await apiJson('/api/spoolman/select', { method: 'POST', body: JSON.stringify({ spoolId: null }) });
          closeModal();
        } catch (e) {
          toast('Spoolman', e.message, 'error');
        }
      });
    };
    renderBody();
  }

  // ---- Tab 4: Heads & Filaments ----
  function formatAceRemainSec(sec) {
    const n = Math.max(0, Math.floor(Number(sec) || 0));
    const h = Math.floor(n / 3600);
    const m = Math.floor((n % 3600) / 60);
    const s = n % 60;
    const pad = (v) => String(v).padStart(2, '0');
    return h > 0 ? `${h}:${pad(m)}:${pad(s)}` : `${pad(m)}:${pad(s)}`;
  }

  function renderMultiAceSection(s, p) {
    const units = p.aceUnitStates || [];
    const ma = p.multiAce || {};
    if (!units.length && !(p.aceUnits && p.aceUnits.length) && !ma.detected) return '';
    appState.aceDryerDrafts = appState.aceDryerDrafts || {};

    const activeHeadHtml = (ma.currentIndex !== null && ma.currentIndex !== undefined)
      ? `<span class="chip active">${esc(s.aceActiveHeadLabel || 'Aktivní v hlavě')}: T${ma.currentIndex} (ACE #${Math.floor(ma.currentIndex / 4) + 1} #${(ma.currentIndex % 4) + 1})</span>`
      : '';

    const orchChips = [];
    if (ma.mode) orchChips.push(`<span class="chip chip-muted">Mode: ${esc(ma.mode)}</span>`);
    if (ma.headSource) {
      const mPart = (ma.headManual !== null && ma.headManual !== undefined) ? ` (#${ma.headManual})` : '';
      orchChips.push(`<span class="chip chip-muted">Head: ${esc(ma.headSource)}${esc(mPart)}</span>`);
    }
    if (ma.swapInProgress) {
      orchChips.push(`<span class="chip chip-warning">${esc(s.aceSwapInProgress || 'Probíhá výměna')}${ma.swapPhase ? `: ${esc(ma.swapPhase)}` : ''}</span>`);
    } else if (ma.lastSwapResult) {
      orchChips.push(`<span class="chip chip-muted">${esc(ma.lastSwapResult)}</span>`);
    }

    let changeToolHtml = '';
    if (ma.hasChangeToolMacro) {
      const maxTools = Math.min(16, Math.max(1, units.length) * 4);
      const btns = [];
      for (let tIdx = 0; tIdx < maxTools; tIdx++) {
        btns.push(`<button class="chip ${ma.currentIndex === tIdx ? 'active' : ''}" data-ace-tool="${tIdx}">T${tIdx}</button>`);
      }
      changeToolHtml = `<div class="row" style="flex-wrap:wrap;gap:6px">${btns.join('')}</div>`;
    }

    let unitsHtml = '';
    if (units.length > 0) {
      unitsHtml = units.map(unit => {
        const slots = (unit.slots && unit.slots.length > 0)
          ? unit.slots
          : [0, 1, 2, 3].map(i => ({ index: i, status: 'empty', material: '', subType: '', colorCss: null, brand: '', source: '' }));
        const actionLow = String(unit.action || '').trim().toLowerCase();
        const actionBusy = !!actionLow && !['idle', 'stop', 'none', 'ready'].includes(actionLow);
        const dryerLow = String(unit.dryerStatus || '').trim().toLowerCase();
        const dryerRunning = (Number(unit.dryerRemainSec) > 0) || (!!dryerLow && !['stop', 'stopped', 'off', 'idle', 'none'].includes(dryerLow));

        const draft = appState.aceDryerDrafts[unit.index] || {};
        const dTemp = draft.temp !== undefined ? draft.temp : (unit.dryerTargetTemp > 0 ? unit.dryerTargetTemp : 50);
        const dDur = draft.dur !== undefined ? draft.dur : (unit.dryerDurationMin > 0 ? unit.dryerDurationMin : 240);

        const slotsHtml = slots.map(slot => {
          const globalIdx = unit.index * 4 + slot.index;
          const slotLow = String(slot.status || '').toLowerCase();
          const isLoaded = slotLow === 'loaded' || ma.currentIndex === globalIdx;
          const isReady = slotLow === 'ready';
          const isAssist = ma.activeFeedAssistSlot === globalIdx;
          const statusLabel = isLoaded
            ? (s.aceLoadedSlot || 'V hlavě')
            : isReady
              ? (s.aceReadySlot || 'Připraven')
              : (!slotLow || slotLow === 'empty')
                ? (s.aceEmptySlot || 'Prázdný')
                : slot.status;
          const badgeClass = isLoaded ? 'chip active' : isReady ? 'chip chip-success' : 'chip chip-muted';
          const dotColor = slot.colorCss || '#64748b';
          const details = [slot.subType, slot.brand, slot.source].filter(Boolean).join(' • ');

          return `
            <div class="card col-stack ${isLoaded ? 'head-card active-head' : ''}" style="padding:10px;gap:8px">
              <div class="row-between">
                <div class="row" style="flex:1;min-width:0;gap:8px">
                  <span style="width:20px;height:20px;border-radius:50%;background:${esc(dotColor)};border:1px solid rgba(255,255,255,0.2);flex-shrink:0"></span>
                  <div style="min-width:0">
                    <div style="font-weight:700;font-size:13px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">#${slot.index + 1} • ${esc(slot.material || s.aceEmptySlot || 'Prázdný')}</div>
                    ${details ? `<div class="subtext" style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${esc(details)}</div>` : ''}
                  </div>
                </div>
                <span class="${badgeClass}" style="padding:2px 8px;font-size:11px">${esc(statusLabel)}</span>
              </div>
              <div class="row" style="flex-wrap:wrap;gap:4px">
                <button class="btn btn-sm" data-ace-feed="${unit.index}:${slot.index}">${esc(s.aceFeedBtn || 'Podat')}</button>
                <button class="btn btn-sm" data-ace-retract="${unit.index}:${slot.index}">${esc(s.aceRetractBtn || 'Zatáh.')}</button>
                ${(ma.hasParkMacro || ma.hasChangeToolMacro || (unit.slots && unit.slots.length > 0))
                  ? `<button class="btn btn-sm" data-ace-park="${unit.index}:${slot.index}">${esc(s.aceParkBtn || 'Do hlavy')}</button>`
                  : ''}
                <button class="btn btn-sm ${isAssist ? 'btn-primary' : ''}" data-ace-assist="${unit.index}:${slot.index}:${isAssist ? 0 : 1}">
                  ${esc(isAssist ? (s.aceFeedAssistStopBtn || 'Assist ✓') : (s.aceFeedAssistBtn || 'Assist'))}
                </button>
              </div>
            </div>
          `;
        }).join('');

        return `
          <div class="card col-stack" style="padding:12px;gap:10px;background:var(--bg-elevated, var(--bg))">
            <div class="row-between">
              <div class="row" style="flex-wrap:wrap;gap:6px">
                <span style="font-weight:700;font-size:14px">${esc(unit.label)}</span>
                ${unit.protocol ? `<span class="chip chip-muted">${esc(unit.protocol)}</span>` : ''}
                ${unit.status ? `<span class="chip chip-muted">${esc(unit.status)}</span>` : ''}
                ${actionBusy ? `<span class="chip active">${esc(unit.action)}</span>` : ''}
                ${unit.enableRfid ? `<span class="chip chip-success">RFID</span>` : ''}
              </div>
              <div class="row" style="gap:8px">
                ${unit.temp !== null && unit.temp !== undefined ? `<span style="font-weight:600;font-size:12px">${Number(unit.temp).toFixed(1)}°C</span>` : ''}
                ${unit.humidity !== null && unit.humidity !== undefined ? `<span style="font-weight:600;font-size:12px;color:var(--primary)">${Math.round(Number(unit.humidity))}%</span>` : ''}
                ${actionBusy ? `<button class="btn btn-danger btn-sm" data-ace-stop="${unit.index}">${esc(s.aceStopBtn || 'Stop')}</button>` : ''}
              </div>
            </div>

            <div style="display:grid;grid-template-columns:repeat(auto-fit,minmax(240px,1fr));gap:8px">
              ${slotsHtml}
            </div>

            <div style="border-top:1px solid var(--border);padding-top:8px" class="col-stack">
              <div class="row-between">
                <span style="font-weight:700;font-size:13px">${esc(s.aceDryerTitle || 'Sušička filamentu')}</span>
                ${dryerRunning
                  ? `<span style="font-weight:600;font-size:12px;color:var(--primary)">${esc(s.dryingLabel || 'Sušení')}: ${unit.dryerTargetTemp}°C • ${esc(s.aceDryerRemaining || 'Zbývá')} ${formatAceRemainSec(unit.dryerRemainSec)}</span>`
                  : (unit.dryerStatus ? `<span class="subtext">${esc(unit.dryerStatus)}</span>` : '')}
              </div>
              <div class="row" style="flex-wrap:wrap;gap:6px">
                <button class="chip" data-ace-dryer-preset="${unit.index}:45:240">PLA 45°C / 240m</button>
                <button class="chip" data-ace-dryer-preset="${unit.index}:55:240">PETG 55°C / 240m</button>
                <button class="chip" data-ace-dryer-preset="${unit.index}:65:360">ABS 65°C / 360m</button>
              </div>
              <div class="row" style="flex-wrap:wrap;gap:6px;align-items:flex-end">
                <label class="field" style="width:92px">
                  <span class="subtext">${esc(s.aceDryerTemp || 'Teplota (°C)')}</span>
                  <input type="number" class="input" data-ace-dryer-temp="${unit.index}" value="${esc(String(dTemp))}" min="0" max="120" />
                </label>
                <label class="field" style="width:96px">
                  <span class="subtext">${esc(s.aceDryerDuration || 'Čas (min)')}</span>
                  <input type="number" class="input" data-ace-dryer-dur="${unit.index}" value="${esc(String(dDur))}" min="1" max="1440" />
                </label>
                <button class="btn btn-primary btn-sm" data-ace-dryer-start="${unit.index}">${esc(s.aceDryerStart || 'Spustit sušení')}</button>
                <button class="btn btn-sm" data-ace-dryer-stop="${unit.index}">${esc(s.aceDryerStop || 'Zastavit sušení')}</button>
              </div>
            </div>
          </div>
        `;
      }).join('');
    } else {
      const chips = (p.aceUnits || []).map(u => `<span class="chip active">${esc(u)}</span>`).join('');
      const draft = appState.aceDryerDrafts[0] || { temp: 50, dur: 240 };
      const dryerHtml = ma.hasDryerMacro ? `
        <div class="row" style="flex-wrap:wrap;gap:6px;align-items:flex-end">
          <label class="field" style="width:92px">
            <span class="subtext">${esc(s.aceDryerTemp || 'Teplota (°C)')}</span>
            <input type="number" class="input" data-ace-dryer-temp="0" value="${esc(String(draft.temp))}" min="0" max="120" />
          </label>
          <label class="field" style="width:96px">
            <span class="subtext">${esc(s.aceDryerDuration || 'Čas (min)')}</span>
            <input type="number" class="input" data-ace-dryer-dur="0" value="${esc(String(draft.dur))}" min="1" max="1440" />
          </label>
          <button class="btn btn-primary btn-sm" data-ace-dryer-start="0">${esc(s.aceDryerStart || 'Spustit sušení')}</button>
          <button class="btn btn-sm" data-ace-dryer-stop="0">${esc(s.aceDryerStop || 'Zastavit sušení')}</button>
        </div>
      ` : '';
      unitsHtml = `<div class="row" style="flex-wrap:wrap;gap:6px">${chips}</div>${dryerHtml}`;
    }

    return `
      <div class="card col-stack">
        <div class="row-between">
          <h3 class="card-title">${esc(s.multiAceTitle || 'Multi-ACE / Anycubic ACE Pro')}</h3>
          ${activeHeadHtml}
        </div>
        ${orchChips.length ? `<div class="row" style="flex-wrap:wrap;gap:6px">${orchChips.join('')}</div>` : ''}
        ${changeToolHtml}
        ${unitsHtml}
      </div>
    `;
  }

  function renderHeadsTab() {
    const s = S();
    const p = appState.printer;
    const toolheads = (p.toolheads && p.toolheads.length > 0)
      ? p.toolheads
      : [{ index: 0, objectName: 'extruder', label: 'T0', temp: 0, target: 0 }];
    const activeSpool = (p.spoolmanSpools || []).find(sp => sp.id === p.spoolmanActiveId);
    const activeSpoolColor = activeSpool?.colorHex ? `#${String(activeSpool.colorHex).replace(/^#/, '').slice(0, 6)}` : '#64748b';

    document.getElementById('mainContent').innerHTML = `
      <div class="col-stack">
        <div class="card">
          <div class="row-between">
            <h3 class="card-title">${esc(s.headsAndFilaments || 'Hlavy a filamenty')}</h3>
          </div>
        </div>
        ${p.spoolmanConnected ? `
          <div class="card">
            <div class="row-between">
              <div class="row" style="flex:1;min-width:0">
                <span class="spool-dot" style="background:${esc(activeSpoolColor)}"></span>
                <div style="min-width:0">
                  <div class="subtext" style="color:var(--primary);font-weight:700">${esc(s.spoolmanTitle || 'Spoolman')}</div>
                  ${activeSpool
                    ? `<div style="font-weight:700;font-size:14px">${esc(`${activeSpool.vendor} ${activeSpool.name} (${activeSpool.material})`.trim())}</div>
                       <div class="subtext">#${activeSpool.id} • ${Math.round(activeSpool.remainingWeightG || 0)} / ${Math.round(activeSpool.initialWeightG || 0)} g</div>`
                    : `<div class="subtext">${esc(s.spoolmanNone || 'Nevybrána žádná cívka')}</div>`}
                </div>
              </div>
              <button class="btn btn-tonal btn-sm" id="btnPickSpoolman">${esc(s.spoolmanPick || 'Vybrat cívku')}</button>
            </div>
          </div>
        ` : ''}
        ${renderMultiAceSection(s, p)}
        <div class="filament-grid">
          ${toolheads.map((tool, idx) => {
            const slotIdx = tool.index != null ? tool.index : idx;
            const slot = resolveHeadFilament(tool, slotIdx);
            const isActive = p.activeExtruder === tool.objectName;
            const extraBadges = [slot.subType, slot.official ? 'RFID' : ''].filter(Boolean).join(' • ');
            const titleText = `${tool.label}${isActive ? ' ★' : ''} • ${slot.material}${extraBadges ? ` (${extraBadges})` : ''}`;
            return `
              <div class="card col-stack head-card ${isActive ? 'active-head' : ''}" data-slot-card="${slotIdx}">
                <div class="row-between">
                  <div class="row" data-edit-head="${slotIdx}" style="cursor:pointer;flex:1;min-width:0">
                    <span class="head-color-dot" style="background:${esc(slot.colorCss)}"></span>
                    <div style="min-width:0">
                      <div style="font-weight:700;font-size:15px">${esc(titleText)}</div>
                      <div class="subtext">${esc(tool.objectName)} • ${(tool.temp || 0).toFixed(1)}°C / ${(tool.target || 0).toFixed(0)}°C (preset ${slot.temp}°C)</div>
                    </div>
                  </div>
                  <button class="btn btn-sm" data-edit-head="${slotIdx}" title="${esc(s.edit || 'Upravit')}">✎</button>
                </div>
                <div class="row">
                  ${toolheads.length > 1 ? (isActive
                    ? `<button class="btn btn-tonal btn-sm" style="flex:1" id="btnDetachHead">${esc(s.detachHead || 'Odložit hlavu')}</button>`
                    : `<button class="btn btn-sm" style="flex:1" data-select-t="${tool.index}">${esc(s.takeHead || 'Vzít')} ${esc(tool.label)}</button>`) : ''}
                  <button class="btn btn-primary btn-sm" style="flex:1" data-slot-load="${tool.index}" data-slot-idx="${slotIdx}">${esc(s.loadFilament)}</button>
                  <button class="btn btn-sm" style="flex:1" data-slot-unload="${tool.index}" data-slot-idx="${slotIdx}">${esc(s.unloadFilament)}</button>
                </div>
              </div>
            `;
          }).join('')}
        </div>
      </div>
    `;

    const main = document.getElementById('mainContent');
    document.getElementById('btnPickSpoolman')?.addEventListener('click', async () => {
      try { await apiJson('/api/spoolman/refresh', { method: 'POST', body: '{}' }); } catch {}
      openSpoolmanModal();
    });
    document.getElementById('btnDetachHead')?.addEventListener('click', () => sendCmd('detach_tool'));
    main.querySelectorAll('[data-select-t]').forEach(b => {
      b.onclick = () => sendCmd('select_tool', { index: Number(b.dataset.selectT) });
    });
    main.querySelectorAll('[data-edit-head]').forEach(el => {
      el.onclick = () => openEditFilamentModal(Number(el.dataset.editHead));
    });
    main.querySelectorAll('[data-slot-load]').forEach(b => {
      b.onclick = () => {
        const slotIdx = Number(b.dataset.slotIdx);
        const tool = (appState.printer.toolheads || []).find(t => t.index === slotIdx) || appState.printer.toolheads?.[slotIdx];
        const slot = resolveHeadFilament(tool, slotIdx);
        sendCmd('load_filament', { index: Number(b.dataset.slotLoad), temp: slot.temp });
      };
    });
    main.querySelectorAll('[data-slot-unload]').forEach(b => {
      b.onclick = () => {
        const slotIdx = Number(b.dataset.slotIdx);
        const tool = (appState.printer.toolheads || []).find(t => t.index === slotIdx) || appState.printer.toolheads?.[slotIdx];
        const slot = resolveHeadFilament(tool, slotIdx);
        sendCmd('unload_filament', { index: Number(b.dataset.slotUnload), temp: slot.temp });
      };
    });

    main.querySelectorAll('[data-ace-tool]').forEach(b => {
      b.onclick = () => sendCmd('ace_change_tool', { tool: Number(b.dataset.aceTool) });
    });
    main.querySelectorAll('[data-ace-stop]').forEach(b => {
      b.onclick = () => sendCmd('ace_stop', { unit: Number(b.dataset.aceStop), slot: 0 });
    });
    main.querySelectorAll('[data-ace-feed]').forEach(b => {
      b.onclick = () => {
        const [unit, slot] = String(b.dataset.aceFeed).split(':').map(Number);
        sendCmd('ace_feed', { unit, slot, length: 50 });
      };
    });
    main.querySelectorAll('[data-ace-retract]').forEach(b => {
      b.onclick = () => {
        const [unit, slot] = String(b.dataset.aceRetract).split(':').map(Number);
        sendCmd('ace_retract', { unit, slot, length: 50 });
      };
    });
    main.querySelectorAll('[data-ace-park]').forEach(b => {
      b.onclick = () => {
        const [unit, slot] = String(b.dataset.acePark).split(':').map(Number);
        sendCmd('ace_park', { unit, slot });
      };
    });
    main.querySelectorAll('[data-ace-assist]').forEach(b => {
      b.onclick = () => {
        const [unit, slot, en] = String(b.dataset.aceAssist).split(':').map(Number);
        sendCmd('ace_feed_assist', { unit, slot, enable: en === 1 });
      };
    });
    main.querySelectorAll('[data-ace-dryer-temp]').forEach(inp => {
      inp.oninput = () => {
        const u = Number(inp.dataset.aceDryerTemp);
        appState.aceDryerDrafts[u] = Object.assign({}, appState.aceDryerDrafts[u], { temp: inp.value });
      };
    });
    main.querySelectorAll('[data-ace-dryer-dur]').forEach(inp => {
      inp.oninput = () => {
        const u = Number(inp.dataset.aceDryerDur);
        appState.aceDryerDrafts[u] = Object.assign({}, appState.aceDryerDrafts[u], { dur: inp.value });
      };
    });
    main.querySelectorAll('[data-ace-dryer-preset]').forEach(b => {
      b.onclick = () => {
        const [unit, temp, duration] = String(b.dataset.aceDryerPreset).split(':').map(Number);
        appState.aceDryerDrafts[unit] = { temp, dur: duration };
        const tInp = main.querySelector(`[data-ace-dryer-temp="${unit}"]`);
        const dInp = main.querySelector(`[data-ace-dryer-dur="${unit}"]`);
        if (tInp) tInp.value = String(temp);
        if (dInp) dInp.value = String(duration);
        sendCmd('ace_start_dryer', { unit, temp, duration });
      };
    });
    main.querySelectorAll('[data-ace-dryer-start]').forEach(b => {
      b.onclick = () => {
        const unit = Number(b.dataset.aceDryerStart);
        const temp = parseInt(main.querySelector(`[data-ace-dryer-temp="${unit}"]`)?.value || '50', 10) || 50;
        const duration = parseInt(main.querySelector(`[data-ace-dryer-dur="${unit}"]`)?.value || '240', 10) || 240;
        sendCmd('ace_start_dryer', { unit, temp, duration });
      };
    });
    main.querySelectorAll('[data-ace-dryer-stop]').forEach(b => {
      b.onclick = () => sendCmd('ace_stop_dryer', { unit: Number(b.dataset.aceDryerStop) });
    });
  }

  function openEditFilamentModal(idx) {
    const s = S();
    const tool = (appState.printer.toolheads || []).find(t => t.index === idx) || appState.printer.toolheads?.[idx];
    const cur = resolveHeadFilament(tool, idx);
    const canEditPrinter = cur.editable !== false;
    let selectedMat = cur.material || 'PLA';
    let selectedColor = cur.colorCss || FILAMENT_PALETTE[idx % FILAMENT_PALETTE.length];
    let selectedTemp = Number(cur.temp || 210);

    const paletteList = FILAMENT_PALETTE.some(h => h.toUpperCase() === selectedColor.toUpperCase())
      ? FILAMENT_PALETTE
      : [selectedColor, ...FILAMENT_PALETTE];
    const matPresetsList = MATERIAL_PRESETS.some(([m]) => m.toUpperCase() === selectedMat.toUpperCase())
      ? MATERIAL_PRESETS
      : [...MATERIAL_PRESETS, [selectedMat, selectedTemp]];

    const isLightHex = (hex) => {
      const clean = String(hex || '').replace('#', '');
      if (clean.length < 6) return false;
      const r = parseInt(clean.slice(0, 2), 16) || 0;
      const g = parseInt(clean.slice(2, 4), 16) || 0;
      const b = parseInt(clean.slice(4, 6), 16) || 0;
      return (r * 299 + g * 587 + b * 114) / 1000 > 160;
    };

    const renderModalBody = () => {
      openModal(`
        <div class="card-header">
          <h3 class="card-title">T${idx} – ${esc(s.material || 'Materiál')}${cur.official ? ' (RFID)' : ''}</h3>
          <button class="btn btn-sm" id="mClose">✕</button>
        </div>
        <div class="col-stack">
          <div>
            <div class="subtext" style="margin-bottom:6px">${esc(s.material || 'Materiál')}</div>
            <div class="row">
              ${matPresetsList.map(([mat, presetTemp]) => `
                <button type="button" class="chip ${selectedMat.toUpperCase() === mat.toUpperCase() ? 'active' : ''}" data-m-mat="${esc(mat)}" data-m-ptemp="${presetTemp}" ${canEditPrinter ? '' : 'disabled'}>${esc(mat)}</button>
              `).join('')}
            </div>
          </div>
          <div>
            <div class="subtext" style="margin-bottom:6px">${esc(s.color || 'Barva')}</div>
            <div class="row">
              ${paletteList.map(hex => {
                const isSel = selectedColor.toUpperCase() === hex.toUpperCase();
                return `<button type="button" class="swatch ${isSel ? 'selected' : ''}" style="background:${esc(hex)};color:${isLightHex(hex) ? '#111' : '#fff'}" data-m-col="${esc(hex)}" ${canEditPrinter ? '' : 'disabled'}>${isSel ? '✓' : ''}</button>`;
              }).join('')}
            </div>
          </div>
          <div>
            <div class="row-between" style="margin-bottom:4px">
              <span class="subtext">${esc(s.loadTempLabel || 'Teplota zavedení')}</span>
              <strong id="mTempLbl">${selectedTemp} °C</strong>
            </div>
            <div class="slider-row">
              <input type="range" min="180" max="300" value="${selectedTemp}" id="mTempRange"/>
            </div>
          </div>
          <div class="row" style="justify-content:flex-end">
            <button class="btn" id="mCancel">${esc(s.cancel || 'Zrušit')}</button>
            <button class="btn btn-primary" id="mSave">${esc(s.save)}</button>
          </div>
        </div>
      `);
      document.getElementById('mClose').onclick = closeModal;
      document.getElementById('mCancel').onclick = closeModal;
      if (canEditPrinter) {
        document.querySelectorAll('[data-m-mat]').forEach(b => {
          b.onclick = () => {
            selectedMat = b.dataset.mMat;
            selectedTemp = Number(b.dataset.mPtemp);
            renderModalBody();
          };
        });
        document.querySelectorAll('[data-m-col]').forEach(b => {
          b.onclick = () => {
            selectedColor = b.dataset.mCol;
            renderModalBody();
          };
        });
      }
      document.getElementById('mTempRange').oninput = (e) => {
        selectedTemp = Number(e.target.value);
        document.getElementById('mTempLbl').textContent = `${selectedTemp} °C`;
      };
      document.getElementById('mSave').onclick = async () => {
        try {
          const res = await apiJson('/api/filaments', {
            method: 'POST',
            body: JSON.stringify({ index: idx, material: selectedMat, colorCss: selectedColor, temp: selectedTemp })
          });
          appState.filaments = res.filaments;
          closeModal();
          renderHeadsTab();
        } catch (e) {
          toast(S().saveError || 'Save error', e.message, 'error');
        }
      };
    };

    renderModalBody();
  }

  // ---- Tab 5: History & Energy ----
  async function loadHistory() {
    appState.historyLoading = true;
    renderHistoryTab();
    try {
      appState.historyData = await apiJson('/api/history?limit=100');
    } catch (e) {
      toast(S().tabHistory, e.message, 'error');
    } finally {
      appState.historyLoading = false;
      if (appState.tab === 'history') renderHistoryTab();
    }
  }

  function renderHistoryTab() {
    const s = S();
    const d = appState.historyData;
    const main = document.getElementById('mainContent');

    if (appState.historyLoading && !d) {
      main.innerHTML = `<div class="card subtext">${esc(s.loadingHistory || 'Loading print history...')}</div>`;
      return;
    }

    const jobs = d?.jobs || [];
    const totals = d?.totals;
    const cfg = d?.energySettings || appState.energySettings;
    const cur = cfg.currency || 'Kč';

    main.innerHTML = `
      <div class="col-stack">
        <div class="card">
          <div class="card-header">
            <h3 class="card-title">${esc(s.tabHistory)}</h3>
            <button class="btn btn-sm" id="btnHistRefresh">${esc(s.refresh)}</button>
          </div>
          <div class="metric-grid">
            <div class="metric-box static">
              <div class="metric-label">${esc(s.thisMonth)}</div>
              <div class="metric-value">${(d?.monthKwh || 0).toFixed(2)} kWh</div>
              <div class="metric-sub">${(d?.monthCost || 0).toFixed(2)} ${esc(cur)}</div>
            </div>
            <div class="metric-box static">
              <div class="metric-label">${esc(s.avgWatts)}</div>
              <div class="metric-value">${d?.autoAvgWatts ? d.autoAvgWatts.toFixed(0) : cfg.estimatedAvgWatts.toFixed(0)} W</div>
              <div class="metric-sub">${d?.autoAvgWatts ? esc(s.measured) : esc(s.estimated)}</div>
            </div>
            ${totals ? `
              <div class="metric-box static">
                <div class="metric-label">${esc(s.totalPrintsLabel || 'Total prints')}</div>
                <div class="metric-value">${totals.totalJobs}</div>
                <div class="metric-sub">${formatDuration(totals.totalPrintTimeSec)}</div>
              </div>
              <div class="metric-box static">
                <div class="metric-label">${esc(s.totalFilamentLabel || 'Total filament')}</div>
                <div class="metric-value">${(totals.totalFilamentMm / 1000).toFixed(1)} m</div>
              </div>
            ` : ''}
          </div>
        </div>

        <div class="file-list">
          ${jobs.map(j => {
            const cls = j.status === 'completed' ? 'chip-success' : (j.status === 'error' ? 'chip-danger' : 'chip-muted');
            return `
              <div class="file-row">
                <div class="file-meta">
                  <div class="file-name">${esc(j.filename)}</div>
                  <div class="subtext">
                    ${j.startTimeSec ? new Date(j.startTimeSec * 1000).toLocaleString() : ''} •
                    ${formatDuration(j.printDurationSec)} •
                    ${(j.filamentUsedMm / 1000).toFixed(2)} m •
                    ${j.kwh.toFixed(3)} kWh (${j.cost.toFixed(2)} ${esc(cur)}, ${j.isMeasured ? esc(s.measured) : esc(s.estimated)})
                  </div>
                </div>
                <span class="chip ${cls}">${esc(j.status)}</span>
              </div>
            `;
          }).join('')}
        </div>
      </div>
    `;
    document.getElementById('btnHistRefresh').onclick = loadHistory;
  }

  // ---- Tab 6: Extended FW / Remote Screen ----
  function renderFwTab() {
    const s = S();
    const profId = appState.activeProfile?.id || '';
    const page = appState.fwPage || 'firmware-config';
    const src = page === 'screen'
      ? `/proxy/screen/${encodeURIComponent(profId)}/screen/`
      : `/proxy/fw/${encodeURIComponent(profId)}/firmware-config/`;

    document.getElementById('mainContent').innerHTML = `
      <div class="col-stack">
        <div class="row-between">
          <div class="row">
            <button class="chip ${page === 'firmware-config' ? 'active' : ''}" data-fw-page="firmware-config">${esc(s.fwSettings)}</button>
            <button class="chip ${page === 'screen' ? 'active' : ''}" data-fw-page="screen">${esc(s.remoteScreen)}</button>
          </div>
          <div class="row">
            <button class="btn btn-sm" id="btnFwReload">${esc(s.refresh)}</button>
            <a class="btn btn-sm btn-tonal" href="${src}" target="_blank" rel="noopener">${esc(s.newTabBtn || 'New tab ↗')}</a>
          </div>
        </div>
        <iframe id="fwIframe" class="iframe-shell" src="${src}"></iframe>
      </div>
    `;
    document.querySelectorAll('[data-fw-page]').forEach(b => {
      b.onclick = () => { appState.fwPage = b.dataset.fwPage; renderFwTab(); };
    });
    document.getElementById('btnFwReload').onclick = () => {
      const f = document.getElementById('fwIframe');
      if (f) f.src = f.src;
    };
  }

  // ---- Tab 7: Settings ----
  function renderSettingsTab() {
    const s = S();
    const cfg = appState.config;
    const profiles = cfg.profiles || [];
    const editId = appState.editingProfileId;
    const editing = profiles.find(p => p.id === editId) || null;
    const eCfg = appState.energySettings || {};

    document.getElementById('mainContent').innerHTML = `
      <div class="grid-2">
        <div class="col-stack">
          <div class="card">
            <div class="card-header">
              <h3 class="card-title">${esc(s.printerProfilesTitle)}</h3>
              <button class="btn btn-sm btn-primary" id="btnNewProfile">${esc(s.addProfile)}</button>
            </div>
            <div class="col-stack" style="margin-bottom:14px">
              ${profiles.map(p => `
                <div class="file-row">
                  <div class="file-meta">
                    <div class="file-name">${esc(p.name)} ${p.id === cfg.activeProfileId ? `<span class="chip active">${esc(s.activeLabel)}</span>` : ''}</div>
                    <div class="subtext">${esc(p.host)}:${esc(p.port)} ${p.remote_url ? '• CF: ' + esc(p.remote_url) : ''}</div>
                  </div>
                  <button class="btn btn-sm" data-edit-prof="${esc(p.id)}">${esc(s.edit)}</button>
                  <button class="btn btn-sm btn-danger-soft" data-del-prof="${esc(p.id)}">✕</button>
                </div>
              `).join('')}
            </div>

            <form id="frmProfile" class="col-stack">
              <h4 style="margin:4px 0">${editing ? esc(s.editProfileTitle) + ': ' + esc(editing.name) : esc(s.addProfile)}</h4>
              <input type="hidden" id="pfId" value="${esc(editing?.id || '')}"/>
              <div class="row">
                <div class="field"><label>${esc(s.profileNameLabel)}</label><input class="input" id="pfName" value="${esc(editing?.name || '')}" placeholder="Snapmaker U1" required/></div>
                <div class="field"><label>LAN IP / Host</label><input class="input" id="pfHost" value="${esc(editing?.host || '')}" placeholder="192.168.1.50"/></div>
                <div class="field" style="max-width:100px"><label>Port</label><input class="input" id="pfPort" value="${esc(editing?.port || '7125')}"/></div>
              </div>
              <div class="row">
                <div class="field"><label>Cloudflare / Remote URL</label><input class="input" id="pfRemoteUrl" value="${esc(editing?.remote_url || '')}" placeholder="https://printer.domena.cz"/></div>
                <div class="field"><label>Bearer / CF Token</label><input class="input" id="pfToken" type="password" value="${esc(editing?.remote_token || '')}"/></div>
              </div>
              <label class="switch">
                <input type="checkbox" id="pfUseRemote" ${editing?.use_remote ? 'checked' : ''}/>
                <span>${esc(s.useRemoteLabel)}</span>
              </label>
              <div class="row">
                <div class="field"><label>${esc(s.fallbackCamUrl)}</label><input class="input" id="pfCamUrl" value="${esc(editing?.cam_url || '')}"/></div>
                <div class="field" style="max-width:190px"><label>${esc(s.webrtcModeLabel)}</label>
                  <select class="select" id="pfCamMode">
                    <option value="CAMERA_STREAMER" ${(!editing?.cam_mode || editing?.cam_mode === 'CAMERA_STREAMER') ? 'selected' : ''}>CAMERA_STREAMER (Crowsnest)</option>
                    <option value="WHEP" ${editing?.cam_mode === 'WHEP' ? 'selected' : ''}>WHEP (go2rtc / MediaMTX)</option>
                    <option value="GO2RTC_WS" ${editing?.cam_mode === 'GO2RTC_WS' ? 'selected' : ''}>go2rtc WebSocket</option>
                    <option value="JANUS" ${editing?.cam_mode === 'JANUS' ? 'selected' : ''}>Janus WebRTC</option>
                    <option value="UV4L" ${editing?.cam_mode === 'UV4L' ? 'selected' : ''}>UV4L WebRTC</option>
                  </select>
                </div>
              </div>
              <div class="row">
                <div class="field" style="max-width:180px"><label>${esc(s.smartPlugLabel)}</label>
                  <select class="select" id="pfPowerMode">
                    <option value="NONE" ${editing?.power_mode === 'NONE' || !editing ? 'selected' : ''}>${esc(s.plugNone)}</option>
                    <option value="SHELLY_HTTP" ${editing?.power_mode === 'SHELLY_HTTP' ? 'selected' : ''}>Shelly HTTP</option>
                    <option value="MQTT" ${editing?.power_mode === 'MQTT' ? 'selected' : ''}>MQTT (Tasmota)</option>
                  </select>
                </div>
                <div class="field"><label>Shelly LAN IP</label><input class="input" id="pfShellyHost" value="${esc(editing?.shelly_host || '')}"/></div>
                <div class="field"><label>Shelly Remote URL</label><input class="input" id="pfShellyRemote" value="${esc(editing?.shelly_remote_url || '')}"/></div>
                <div class="field"><label>MQTT Topic Prefix</label><input class="input" id="pfMqttPrefix" value="${esc(editing?.mqtt_prefix || '')}"/></div>
              </div>
              <div class="row" style="justify-content:flex-end">
                <button class="btn btn-primary" type="submit">${esc(s.save)}</button>
              </div>
            </form>
          </div>
        </div>

        <div class="col-stack">
          <form id="frmGlobalSettings" class="card col-stack">
            <h3 class="card-title">${esc(s.globalSettingsTitle)}</h3>
            <div class="row">
              <div class="field"><label>${esc(s.languageLabel || 'Language')}</label>
                <select class="select" id="stLang">
                  ${(() => {
                    const builtin = [['auto', 'Auto'], ['cs', 'Čeština'], ['en', 'English'], ['de', 'Deutsch'], ['pl', 'Polski'], ['es', 'Español'], ['fr', 'Français'], ['zh', '中文']];
                    const customMap = new Map((appState.customLanguages || []).map(p => [String(p.code || '').toLowerCase(), p]));
                    const opts = builtin.map(([c, l]) => {
                      const ov = customMap.get(c);
                      const label = ov ? `${l} (+ JSON)` : l;
                      return `<option value="${esc(c)}" ${cfg.language === c ? 'selected' : ''}>${esc(label)}</option>`;
                    });
                    const builtinCodes = new Set(builtin.map(([c]) => c));
                    (appState.customLanguages || []).forEach(p => {
                      const c = String(p.code || '').toLowerCase();
                      if (c && !builtinCodes.has(c)) {
                        opts.push(`<option value="${esc(c)}" ${cfg.language === c ? 'selected' : ''}>${esc(p.name || c)} [${esc(c)}.json]</option>`);
                      }
                    });
                    return opts.join('');
                  })()}
                </select>
              </div>
              <div class="field"><label>Snapshot interval (ms)</label><input class="input" type="number" id="stSnapMs" min="250" max="10000" value="${cfg.snapshotIntervalMs || 600}"/></div>
            </div>
            <label class="switch">
              <input type="checkbox" id="stAutoLanCf" ${cfg.autoSwitchLanCf ? 'checked' : ''}/>
              <span>${esc(s.autoLanCfLabel)}</span>
            </label>
            <div class="row">
              <div class="field"><label>MQTT Broker Host</label><input class="input" id="stMqttHost" value="${esc(cfg.mqtt?.host || '')}"/></div>
              <div class="field" style="max-width:100px"><label>Port</label><input class="input" id="stMqttPort" value="${esc(cfg.mqtt?.port || '1883')}"/></div>
            </div>
            <div class="row">
              <div class="field"><label>${esc(s.mqttUserLabel)}</label><input class="input" id="stMqttUser" value="${esc(cfg.mqtt?.user || '')}"/></div>
              <div class="field"><label>${esc(s.mqttPassLabel)}</label><input class="input" type="password" id="stMqttPass" value="${esc(cfg.mqtt?.pass || '')}"/></div>
            </div>
            <div class="row">
              <div class="field"><label>${esc(s.kwhPriceLabel)}</label><input class="input" type="number" step="0.01" id="stPrice" value="${eCfg.pricePerKwh ?? 6}"/></div>
              <div class="field"><label>${esc(s.currencyLabel)}</label><input class="input" id="stCurrency" value="${esc(eCfg.currency || 'Kč')}"/></div>
              <div class="field"><label>${esc(s.estWattsLabel)}</label><input class="input" type="number" id="stEstWatts" value="${eCfg.estimatedAvgWatts ?? 150}"/></div>
              <div class="field"><label>${esc(s.wattLimitLabel)}</label><input class="input" type="number" id="stMaxWatts" value="${eCfg.maxWattsAlert ?? 0}"/></div>
            </div>
            <div class="field"><label>${esc(s.orcaBinaryPath || 'OrcaSlicer CLI path (optional)')}</label>
              <input class="input" id="stOrcaSlicerPath" value="${esc(cfg.orcaSlicerPath || '')}" placeholder="orca-slicer"/>
            </div>
            <div class="row" style="justify-content:flex-end">
              <button class="btn btn-primary" type="submit">${esc(s.save)}</button>
            </div>
          </form>

          <div class="card col-stack">
            <div class="card-header">
              <div>
                <h3 class="card-title">${esc(s.dashboardLayoutTitle)}</h3>
                <div class="subtext">${esc(s.dashboardLayoutDesc)}</div>
              </div>
              <button type="button" class="btn btn-sm" id="btnResetDashCards">${esc(s.resetDefault)}</button>
            </div>
            <div class="col-stack" id="dashCardOrderList">
              ${(() => {
                const allCards = normalizeDashboardCards(cfg.dashboardCards);
                const webIndices = allCards.map((c, idx) => WEB_DASHBOARD_CARD_IDS.has(c.id) ? idx : -1).filter(i => i >= 0);
                return webIndices.map((fullIdx, pos) => {
                  const c = allCards[fullIdx];
                  return `
                    <div class="file-row">
                      <div class="row" style="gap:4px">
                        <button type="button" class="btn btn-sm" data-card-up="${fullIdx}" ${pos === 0 ? 'disabled' : ''}>▲</button>
                        <button type="button" class="btn btn-sm" data-card-down="${fullIdx}" ${pos === webIndices.length - 1 ? 'disabled' : ''}>▼</button>
                      </div>
                      <div class="file-meta">
                        <div class="file-name" style="${c.enabled ? '' : 'opacity:0.55'}">${esc(dashboardCardLabel(c.id, s))}</div>
                      </div>
                      <label class="switch" style="margin:0">
                        <input type="checkbox" data-card-toggle="${esc(c.id)}" ${c.enabled ? 'checked' : ''}/>
                      </label>
                    </div>
                  `;
                }).join('');
              })()}
            </div>
          </div>

          <div class="card col-stack">
            <div>
              <h3 class="card-title">${esc(s.externalLanguagesTitle || 'Externí jazyky (JSON)')}</h3>
              <div class="subtext">${esc(s.externalLanguagesDesc || 'Nahrajte vlastní překladový .json soubor nebo si stáhněte šablonu ke úpravě.')}</div>
            </div>
            <div class="row" style="flex-wrap:wrap">
              <button type="button" class="btn btn-sm" id="btnDownloadLangTemplate">${esc(s.downloadTemplateJson || 'Stáhnout šablonu (en.json)')}</button>
              <button type="button" class="btn btn-sm" id="btnDownloadCurrentLang">${esc(s.downloadCurrentLangJson || 'Exportovat aktuální jazyk')}</button>
              <label class="btn btn-sm btn-tonal" style="cursor:pointer">
                ${esc(s.uploadLanguageJson || 'Nahrát jazyk (.json)')}
                <input type="file" id="inpUploadLangJson" accept=".json,application/json" class="hidden"/>
              </label>
            </div>
            ${(appState.customLanguages || []).length === 0
              ? `<div class="subtext">${esc(s.noCustomLanguages || 'Zatím nejsou nahrané žádné vlastní jazyky.')}</div>`
              : `<div class="col-stack">
                  ${(appState.customLanguages || []).map(p => {
                    const isAct = cfg.language === p.code;
                    return `
                      <div class="file-row">
                        <div class="file-meta">
                          <div class="file-name">${esc(p.name || p.code)} <span class="badge">${esc(p.fileName || `${p.code}.json`)}</span></div>
                          <div class="file-sub">${Number(p.keysCount || 0)} ${esc(s.languageKeysCount || 'klíčů')}${p.author ? ` • ${esc(p.author)}` : ''}</div>
                        </div>
                        <div class="row" style="gap:6px">
                          <button type="button" class="btn btn-sm ${isAct ? 'btn-primary' : ''}" data-activate-lang="${esc(p.code)}">${isAct ? esc(s.activeLabel || 'Aktivní') : esc(s.activateLabel || 'Aktivovat')}</button>
                          <button type="button" class="btn btn-sm btn-danger" data-del-lang="${esc(p.code)}">✕</button>
                        </div>
                      </div>
                    `;
                  }).join('')}
                </div>`
            }
          </div>

          <div class="card col-stack">
            <div>
              <h3 class="card-title">${esc(s.themeDesignerTitle || 'Web Theme Designer')}</h3>
              <div class="subtext">${esc(s.themeDesignerDesc || 'Přizpůsobte si barvy, rozložení, navigaci nebo přidejte vlastní CSS pro úplnou úpravu vzhledu.')}</div>
            </div>
            <div class="row" style="flex-wrap:wrap">
              ${Object.entries(WEB_THEME_PRESETS).map(([pid, p]) => `
                <button type="button" class="chip ${(appState.theme?.presetId || 'default') === pid ? 'active' : ''}" data-quick-preset="${esc(pid)}">
                  <span style="display:inline-block;width:10px;height:10px;border-radius:50%;background:${esc(p.vars['--primary'])};border:1px solid rgba(255,255,255,0.3)"></span>
                  ${esc(p.name)}
                </button>
              `).join('')}
            </div>
            <button type="button" class="btn btn-tonal" id="btnOpenThemeDesigner">${esc(s.openThemeDesigner || 'Otevřít Designer vzhledu')}</button>
          </div>

          <div class="card col-stack">
            <div>
              <h3 class="card-title">${esc(s.pluginsTitle || 'Pluginy & API')}</h3>
              <div class="subtext">${esc(s.pluginsDesc || 'Install JS/CSS plugins (.json) via window.KlipperControlAPI.')}</div>
            </div>
            <div class="subtext" style="font-family:monospace;font-size:11px">${esc(s.pluginApiHint || 'window.KlipperControlAPI')}</div>
            <div class="row" style="flex-wrap:wrap">
              <label class="btn btn-sm btn-primary" style="cursor:pointer">
                ${esc(s.installPluginBtn || 'Nahrát plugin (.json)')}
                <input type="file" id="inpInstallPlugin" accept=".json,application/json" class="hidden"/>
              </label>
              <button type="button" class="btn btn-sm" id="btnDownloadSamplePlugin">${esc(s.samplePluginBtn || 'Stáhnout ukázkový plugin (.json)')}</button>
            </div>
            ${(appState.plugins || []).length === 0
              ? `<div class="subtext">${esc(s.noPluginsInstalled || 'No plugins installed.')}</div>`
              : `<div class="col-stack">
                  ${(appState.plugins || []).map(pl => `
                    <div class="file-row">
                      <div class="file-meta">
                        <div class="file-name">${esc(pl.name || pl.id)} <span class="badge">v${esc(pl.version || '1.0')}</span>${pl.hasJs ? ' <span class="badge">JS</span>' : ''}${pl.hasCss ? ' <span class="badge">CSS</span>' : ''}</div>
                        <div class="file-sub">${esc(pl.description || pl.id)}${pl.author ? ` • ${esc(pl.author)}` : ''}</div>
                      </div>
                      <div class="row" style="gap:8px;align-items:center">
                        <label class="switch" style="margin:0">
                          <input type="checkbox" data-plugin-toggle="${esc(pl.id)}" ${pl.enabled ? 'checked' : ''}/>
                        </label>
                        <button type="button" class="btn btn-sm btn-danger" data-plugin-del="${esc(pl.id)}">✕</button>
                      </div>
                    </div>
                  `).join('')}
                </div>`
            }
          </div>

          <div class="card col-stack">
            <h3 class="card-title">${esc(s.systemAndUpdatesTitle || 'Systém, služby & Update Manager')}</h3>
            <button type="button" class="btn btn-tonal" id="btnOpenSystemUpdates">${esc(s.systemAndUpdatesBtn || 'Systém hostitele, služby & aktualizace')}</button>
          </div>

          <div class="card col-stack">
            <h3 class="card-title">${esc(s.backupCompatTitle || 'Settings Backup (Android / Desktop compatible)')}</h3>
            <div class="row">
              <a class="btn btn-tonal" href="/api/backup/export">${esc(s.exportBackup)}</a>
              <label class="btn" style="cursor:pointer">
                ${esc(s.importBackup)}
                <input type="file" id="inpImportBackup" accept=".json,application/json" class="hidden"/>
              </label>
            </div>
          </div>
        </div>
      </div>
    `;

    document.getElementById('btnOpenThemeDesigner').onclick = openThemeDesignerModal;
    document.querySelectorAll('[data-quick-preset]').forEach(btn => {
      btn.onclick = async () => {
        const pid = btn.dataset.quickPreset;
        const preset = WEB_THEME_PRESETS[pid];
        if (!preset) return;
        const nextTheme = {
          presetId: pid,
          layoutDensity: appState.theme?.layoutDensity || 'comfortable',
          navStyle: appState.theme?.navStyle || 'rail',
          fontFamily: appState.theme?.fontFamily || 'default',
          vars: Object.assign({}, preset.vars),
          customCss: appState.theme?.customCss || ''
        };
        const res = await apiJson('/api/theme', { method: 'POST', body: JSON.stringify(nextTheme) });
        applyBootstrap(res);
        toast(S().themeSaved || 'Web theme saved', preset.name, 'success');
        renderSettingsTab();
      };
    });
    document.getElementById('btnOpenSystemUpdates').onclick = openSystemAndUpdatesModal;
    document.getElementById('btnNewProfile').onclick = () => {
      appState.editingProfileId = null;
      renderSettingsTab();
    };
    document.querySelectorAll('[data-edit-prof]').forEach(b => {
      b.onclick = () => { appState.editingProfileId = b.dataset.editProf; renderSettingsTab(); };
    });
    document.querySelectorAll('[data-del-prof]').forEach(b => {
      b.onclick = async () => {
        if (!confirm(S().confirmDelProfile || 'Delete this profile?')) return;
        const res = await apiJson(`/api/profiles/${encodeURIComponent(b.dataset.delProf)}`, { method: 'DELETE' });
        applyBootstrap(res);
        appState.editingProfileId = null;
        renderChrome();
        renderSettingsTab();
      };
    });

    document.getElementById('frmProfile').onsubmit = async (e) => {
      e.preventDefault();
      const body = {
        id: document.getElementById('pfId').value,
        name: document.getElementById('pfName').value,
        host: document.getElementById('pfHost').value,
        port: document.getElementById('pfPort').value,
        remote_url: document.getElementById('pfRemoteUrl').value,
        remote_token: document.getElementById('pfToken').value,
        use_remote: document.getElementById('pfUseRemote').checked,
        cam_url: document.getElementById('pfCamUrl').value,
        cam_mode: document.getElementById('pfCamMode').value,
        power_mode: document.getElementById('pfPowerMode').value,
        shelly_host: document.getElementById('pfShellyHost').value,
        shelly_remote_url: document.getElementById('pfShellyRemote').value,
        mqtt_prefix: document.getElementById('pfMqttPrefix').value
      };
      const res = await apiJson('/api/profiles/save', { method: 'POST', body: JSON.stringify(body) });
      applyBootstrap(res);
      appState.editingProfileId = res.activeProfile?.id || null;
      toast(S().profileSaved || 'Profile saved', body.name, 'success');
      renderChrome();
      renderSettingsTab();
    };

    document.getElementById('frmGlobalSettings').onsubmit = async (e) => {
      e.preventDefault();
      const body = {
        language: document.getElementById('stLang').value,
        snapshotIntervalMs: Number(document.getElementById('stSnapMs').value),
        autoSwitchLanCf: document.getElementById('stAutoLanCf').checked,
        mqtt: {
          host: document.getElementById('stMqttHost').value,
          port: document.getElementById('stMqttPort').value,
          user: document.getElementById('stMqttUser').value,
          pass: document.getElementById('stMqttPass').value
        },
        energySettings: {
          pricePerKwh: Number(document.getElementById('stPrice').value),
          currency: document.getElementById('stCurrency').value,
          estimatedAvgWatts: Number(document.getElementById('stEstWatts').value),
          maxWattsAlert: Number(document.getElementById('stMaxWatts').value)
        },
        orcaSlicerPath: document.getElementById('stOrcaSlicerPath')?.value.trim() || ''
      };
      const res = await apiJson('/api/settings', { method: 'POST', body: JSON.stringify(body) });
      applyBootstrap(res);
      toast(S().settingsSaved || 'Settings saved', '', 'success');
      renderChrome();
      renderSettingsTab();
    };

    const saveDashCards = async (nextCards) => {
      const normalized = normalizeDashboardCards(nextCards);
      appState.config.dashboardCards = normalized;
      renderSettingsTab();
      try {
        const res = await apiJson('/api/settings', {
          method: 'POST',
          body: JSON.stringify({ dashboardCards: normalized })
        });
        applyBootstrap(res);
      } catch (err) {
        toast(S().layoutSaveError || 'Layout save error', err.message, 'error');
      }
    };

    document.getElementById('btnResetDashCards').onclick = () => saveDashCards(defaultDashboardCards());
    document.querySelectorAll('[data-card-up]').forEach(btn => {
      btn.onclick = () => {
        const allCards = normalizeDashboardCards(appState.config.dashboardCards);
        const webIndices = allCards.map((c, idx) => WEB_DASHBOARD_CARD_IDS.has(c.id) ? idx : -1).filter(i => i >= 0);
        const fullIdx = Number(btn.dataset.cardUp);
        const pos = webIndices.indexOf(fullIdx);
        if (pos > 0) {
          const prevIdx = webIndices[pos - 1];
          const tmp = allCards[prevIdx];
          allCards[prevIdx] = allCards[fullIdx];
          allCards[fullIdx] = tmp;
          saveDashCards(allCards);
        }
      };
    });
    document.querySelectorAll('[data-card-down]').forEach(btn => {
      btn.onclick = () => {
        const allCards = normalizeDashboardCards(appState.config.dashboardCards);
        const webIndices = allCards.map((c, idx) => WEB_DASHBOARD_CARD_IDS.has(c.id) ? idx : -1).filter(i => i >= 0);
        const fullIdx = Number(btn.dataset.cardDown);
        const pos = webIndices.indexOf(fullIdx);
        if (pos >= 0 && pos < webIndices.length - 1) {
          const nextIdx = webIndices[pos + 1];
          const tmp = allCards[nextIdx];
          allCards[nextIdx] = allCards[fullIdx];
          allCards[fullIdx] = tmp;
          saveDashCards(allCards);
        }
      };
    });
    document.querySelectorAll('[data-card-toggle]').forEach(chk => {
      chk.onchange = () => {
        const id = chk.dataset.cardToggle;
        const next = normalizeDashboardCards(appState.config.dashboardCards).map(c =>
          c.id === id ? { ...c, enabled: chk.checked } : c
        );
        saveDashCards(next);
      };
    });

    document.getElementById('btnDownloadLangTemplate').onclick = () => {
      const jsonStr = window.buildWebLanguageTemplateJson('en');
      const blob = new Blob([jsonStr], { type: 'application/json' });
      const a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = 'klippercontrol-web-lang-en.json';
      a.click();
      URL.revokeObjectURL(a.href);
    };

    document.getElementById('btnDownloadCurrentLang').onclick = () => {
      const lang = appState.config.language || 'en';
      const jsonStr = window.buildWebLanguageTemplateJson(lang);
      const blob = new Blob([jsonStr], { type: 'application/json' });
      const a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = `klippercontrol-web-lang-${lang === 'auto' ? 'current' : lang}.json`;
      a.click();
      URL.revokeObjectURL(a.href);
    };

    document.getElementById('inpUploadLangJson').onchange = async (e) => {
      const f = e.target.files?.[0];
      if (!f) return;
      try {
        const text = await f.text();
        const res = await apiJson('/api/languages/upload', {
          method: 'POST',
          body: JSON.stringify({ fileName: f.name, content: text, activate: true })
        });
        applyBootstrap(res);
        toast(S().languagePackSaved || 'Jazykový balíček uložen', f.name, 'success');
        renderChrome();
        renderSettingsTab();
      } catch (err) {
        toast(S().langFileError || 'Language file error', err.message, 'error');
      }
      e.target.value = '';
    };

    document.querySelectorAll('[data-activate-lang]').forEach(btn => {
      btn.onclick = async () => {
        const code = btn.dataset.activateLang;
        const res = await apiJson('/api/settings', {
          method: 'POST',
          body: JSON.stringify({ language: code })
        });
        applyBootstrap(res);
        renderChrome();
        renderSettingsTab();
      };
    });

    document.querySelectorAll('[data-del-lang]').forEach(btn => {
      btn.onclick = async () => {
        const code = btn.dataset.delLang;
        const res = await apiJson(`/api/languages/${encodeURIComponent(code)}`, { method: 'DELETE' });
        applyBootstrap(res);
        toast(S().languagePackDeleted || 'Language pack deleted', code, 'info');
        renderChrome();
        renderSettingsTab();
      };
    });

    document.getElementById('inpImportBackup').onchange = async (e) => {
      const f = e.target.files?.[0];
      if (!f) return;
      try {
        const text = await f.text();
        const res = await apiJson('/api/backup/import', { method: 'POST', body: text });
        applyBootstrap(res);
        toast(S().backupRestored || 'Backup restored', `${appState.config.profiles.length} ${S().profilesCountWord || 'profiles'}`, 'success');
        renderChrome();
        renderSettingsTab();
      } catch (err) {
        toast(S().importError || 'Import error', err.message, 'error');
      }
    };

    document.getElementById('inpInstallPlugin').onchange = async (e) => {
      const f = e.target.files?.[0];
      if (!f) return;
      try {
        const text = await f.text();
        const res = await apiJson('/api/plugins/install', {
          method: 'POST',
          body: JSON.stringify({ fileName: f.name, content: text })
        });
        applyBootstrap(res);
        toast(S().pluginSaved || 'Plugin saved', f.name, 'success');
        renderChrome();
        renderSettingsTab();
      } catch (err) {
        toast(S().pluginLoadError || 'Plugin error', err.message, 'error');
      }
      e.target.value = '';
    };

    document.getElementById('btnDownloadSamplePlugin').onclick = () => {
      const sample = {
        id: 'quick-telemetry',
        name: 'Quick Telemetry & Info',
        version: '1.0.0',
        author: 'KlipperControl',
        description: 'Adds a live telemetry dashboard card and Moonraker API inspector tab.',
        enabled: true,
        css: '.qt-pill { display:inline-block; padding:4px 10px; border-radius:999px; background:var(--primary-bg); color:var(--primary); font-weight:600; font-size:12px; }',
        js: `(function(api){\n  if (!api) return;\n  function renderCard(el){\n    const st = api.getState();\n    el.innerHTML = '<div class="col-stack"><div class="row-between"><span>State</span><span class="qt-pill">' + (st.printState || 'standby') + '</span></div><div class="row-between"><span>Bed / Tool0</span><strong>' + Number(st.bedTemp || 0).toFixed(1) + '°C / ' + Number((st.toolheads && st.toolheads[0] && st.toolheads[0].temp) || 0).toFixed(1) + '°C</strong></div><button type="button" class="btn btn-sm btn-tonal" id="qtBtnM115">Firmware Info (M115)</button></div>';\n    var b = el.querySelector('#qtBtnM115');\n    if (b) b.onclick = function(){ api.sendGcode('M115'); api.toast('M115', 'Sent to Klipper', 'info'); };\n  }\n  api.registerDashboardCard({\n    pluginId: 'quick-telemetry',\n    id: 'telemetry',\n    title: 'Plugin: Quick Telemetry',\n    render: renderCard,\n    onUpdate: renderCard\n  });\n  api.registerTab({\n    pluginId: 'quick-telemetry',\n    id: 'qt-inspector',\n    label: 'Plugin Demo',\n    render: async function(el){\n      el.innerHTML = '<div class="subtext">Loading /server/info...</div>';\n      try {\n        var info = await api.moonrakerGet('/server/info');\n        el.innerHTML = '<pre class="console-log" style="white-space:pre-wrap;margin:0">' + JSON.stringify(info, null, 2) + '</pre>';\n      } catch (err) {\n        el.innerHTML = '<div class="banner-error">' + err.message + '</div>';\n      }\n    }\n  });\n})(window.KlipperControlAPI);`
      };
      const blob = new Blob([JSON.stringify(sample, null, 2)], { type: 'application/json' });
      const a = document.createElement('a');
      a.href = URL.createObjectURL(blob);
      a.download = 'klippercontrol-sample-plugin.json';
      a.click();
      URL.revokeObjectURL(a.href);
    };

    document.querySelectorAll('[data-plugin-toggle]').forEach(chk => {
      chk.onchange = async () => {
        const res = await apiJson('/api/plugins/toggle', {
          method: 'POST',
          body: JSON.stringify({ id: chk.dataset.pluginToggle, enabled: chk.checked })
        });
        applyBootstrap(res);
        renderChrome();
        renderSettingsTab();
      };
    });

    document.querySelectorAll('[data-plugin-del]').forEach(btn => {
      btn.onclick = async () => {
        const id = btn.dataset.pluginDel;
        const res = await apiJson(`/api/plugins/${encodeURIComponent(id)}`, { method: 'DELETE' });
        applyBootstrap(res);
        toast(S().pluginDeleted || 'Plugin deleted', id, 'info');
        renderChrome();
        renderSettingsTab();
      };
    });
  }

  function openThemeDesignerModal() {
    const s = S();
    const cur = appState.theme || { presetId: 'default', layoutDensity: 'comfortable', navStyle: 'rail', fontFamily: 'default', vars: {}, customCss: '' };
    const presetBase = (WEB_THEME_PRESETS[cur.presetId] || WEB_THEME_PRESETS.default).vars;
    const draft = {
      presetId: cur.presetId || 'default',
      layoutDensity: cur.layoutDensity || 'comfortable',
      navStyle: cur.navStyle || 'rail',
      fontFamily: cur.fontFamily || 'default',
      vars: Object.assign({}, WEB_THEME_PRESETS.default.vars, presetBase, cur.vars || {}),
      customCss: cur.customCss || ''
    };

    const colorFields = [
      ['--bg', s.themeColBg || 'Background'],
      ['--surface', s.themeColSurface || 'Cards (Surface)'],
      ['--surface-2', s.themeColSurface2 || 'Secondary Surface'],
      ['--surface-3', s.themeColSurface3 || 'Active Elements'],
      ['--border', s.themeColBorder || 'Borders'],
      ['--text', s.themeColText || 'Primary Text'],
      ['--text-dim', s.themeColTextDim || 'Muted Text'],
      ['--primary', s.themeColPrimary || 'Accent (Primary)'],
      ['--primary-solid', s.themeColPrimarySolid || 'Buttons (Solid)'],
      ['--success', s.themeColSuccess || 'Success'],
      ['--warning', s.themeColWarning || 'Warning'],
      ['--danger', s.themeColDanger || 'Danger'],
      ['--canvas-bg', s.themeColCanvas || 'Charts & Mesh BG']
    ];

    const renderDesigner = () => {
      applyWebTheme(draft);
      const radiusPx = parseInt(String(draft.vars['--radius'] || '14px'), 10) || 14;
      openModal(`
        <div class="row-between" style="margin-bottom:12px">
          <h3 style="margin:0">${esc(s.themeDesignerTitle || 'Web Theme Designer')}</h3>
          <button class="btn btn-sm" id="btnCloseThemeModal">${esc(s.close)}</button>
        </div>

        <div class="col-stack">
          <div>
            <div style="font-weight:700;margin-bottom:6px">${esc(s.themePresetsTitle || 'Theme Presets')}</div>
            <div class="theme-preset-grid">
              ${Object.entries(WEB_THEME_PRESETS).map(([pid, p]) => `
                <button type="button" class="theme-preset-card ${draft.presetId === pid ? 'active' : ''}" data-td-preset="${esc(pid)}">
                  <div style="font-weight:700;font-size:13px">${esc(p.name)}</div>
                  <div class="theme-swatches">
                    <span class="theme-swatch" style="background:${esc(p.vars['--bg'])}"></span>
                    <span class="theme-swatch" style="background:${esc(p.vars['--surface'])}"></span>
                    <span class="theme-swatch" style="background:${esc(p.vars['--primary'])}"></span>
                    <span class="theme-swatch" style="background:${esc(p.vars['--success'])}"></span>
                  </div>
                </button>
              `).join('')}
            </div>
          </div>

          <div>
            <div style="font-weight:700;margin-bottom:6px">${esc(s.themeLayoutTitle || 'Layout & Typography')}</div>
            <div class="row">
              <div class="field"><label>${esc(s.themeDensityLabel || 'Layout Density')}</label>
                <select class="select" id="tdDensity">
                  <option value="compact" ${draft.layoutDensity === 'compact' ? 'selected' : ''}>${esc(s.themeDensityCompact || 'Compact')}</option>
                  <option value="comfortable" ${draft.layoutDensity === 'comfortable' ? 'selected' : ''}>${esc(s.themeDensityComfortable || 'Comfortable')}</option>
                  <option value="spacious" ${draft.layoutDensity === 'spacious' ? 'selected' : ''}>${esc(s.themeDensitySpacious || 'Spacious')}</option>
                </select>
              </div>
              <div class="field"><label>${esc(s.themeNavStyleLabel || 'Navigation Style')}</label>
                <select class="select" id="tdNav">
                  <option value="rail" ${draft.navStyle === 'rail' ? 'selected' : ''}>${esc(s.themeNavRail || 'Side Rail')}</option>
                  <option value="top" ${draft.navStyle === 'top' ? 'selected' : ''}>${esc(s.themeNavTop || 'Top Bar')}</option>
                </select>
              </div>
              <div class="field"><label>${esc(s.themeFontLabel || 'Font Family')}</label>
                <select class="select" id="tdFont">
                  <option value="default" ${draft.fontFamily === 'default' ? 'selected' : ''}>${esc(s.themeFontDefault || 'System / Inter')}</option>
                  <option value="rounded" ${draft.fontFamily === 'rounded' ? 'selected' : ''}>${esc(s.themeFontRounded || 'Rounded')}</option>
                  <option value="mono" ${draft.fontFamily === 'mono' ? 'selected' : ''}>${esc(s.themeFontMono || 'Monospace')}</option>
                </select>
              </div>
              <div class="field"><label>${esc(s.themeRadiusLabel || 'Card Radius (px)')}: <span id="tdRadiusVal">${radiusPx}px</span></label>
                <input type="range" id="tdRadius" min="0" max="28" value="${radiusPx}"/>
              </div>
            </div>
          </div>

          <div>
            <div style="font-weight:700;margin-bottom:6px">${esc(s.themeColorsTitle || 'Color Palette')}</div>
            <div class="theme-color-grid">
              ${colorFields.map(([k, label]) => `
                <label class="theme-color-item">
                  <span style="font-size:12px">${esc(label)}</span>
                  <input type="color" data-td-color="${esc(k)}" value="${esc(draft.vars[k] || '#000000')}"/>
                </label>
              `).join('')}
            </div>
          </div>

          <div>
            <div class="row-between" style="margin-bottom:6px">
              <div style="font-weight:700">${esc(s.themeCustomCssTitle || 'Custom CSS Override')}</div>
              <button type="button" class="btn btn-sm" id="btnTdCssExample">${esc(s.insertCssExample || 'Insert CSS example')}</button>
            </div>
            <textarea class="textarea theme-css-editor" id="tdCustomCss" placeholder="${esc(s.themeCssPlaceholder || '/* e.g. .card { box-shadow: 0 8px 24px rgba(0,0,0,0.35); } */')}">${esc(draft.customCss)}</textarea>
          </div>

          <div class="row-between" style="flex-wrap:wrap">
            <div class="row">
              <button type="button" class="btn btn-sm" id="btnTdExport">${esc(s.exportTheme || 'Exportovat téma (.json)')}</button>
              <label class="btn btn-sm" style="cursor:pointer">
                ${esc(s.importTheme || 'Importovat téma (.json)')}
                <input type="file" id="inpTdImport" accept=".json,application/json" class="hidden"/>
              </label>
              <button type="button" class="btn btn-sm btn-danger-soft" id="btnTdReset">${esc(s.resetTheme || 'Resetovat téma')}</button>
            </div>
            <button type="button" class="btn btn-primary" id="btnTdSave">${esc(s.save)}</button>
          </div>
        </div>
      `, true);

      document.getElementById('btnCloseThemeModal').onclick = () => {
        applyWebTheme(appState.theme);
        closeModal();
      };
      document.querySelectorAll('[data-td-preset]').forEach(b => {
        b.onclick = () => {
          const pid = b.dataset.tdPreset;
          const p = WEB_THEME_PRESETS[pid];
          if (!p) return;
          draft.presetId = pid;
          draft.vars = Object.assign({}, WEB_THEME_PRESETS.default.vars, p.vars);
          renderDesigner();
        };
      });
      document.getElementById('tdDensity').onchange = (e) => { draft.layoutDensity = e.target.value; applyWebTheme(draft); };
      document.getElementById('tdNav').onchange = (e) => { draft.navStyle = e.target.value; applyWebTheme(draft); };
      document.getElementById('tdFont').onchange = (e) => { draft.fontFamily = e.target.value; applyWebTheme(draft); };
      document.getElementById('tdRadius').oninput = (e) => {
        const px = Number(e.target.value);
        draft.vars['--radius'] = `${px}px`;
        draft.vars['--radius-sm'] = `${Math.max(4, Math.round(px * 0.72))}px`;
        document.getElementById('tdRadiusVal').textContent = `${px}px`;
        applyWebTheme(draft);
      };
      document.querySelectorAll('[data-td-color]').forEach(inp => {
        inp.oninput = () => {
          draft.vars[inp.dataset.tdColor] = inp.value;
          applyWebTheme(draft);
        };
      });
      document.getElementById('tdCustomCss').oninput = (e) => {
        draft.customCss = e.target.value;
        applyWebTheme(draft);
      };
      document.getElementById('btnTdCssExample').onclick = () => {
        const example = `.card {\n  backdrop-filter: blur(8px);\n  box-shadow: 0 10px 28px rgba(0, 0, 0, 0.28);\n}\n.topbar {\n  border-bottom: 2px solid var(--primary);\n}`;
        draft.customCss = draft.customCss ? `${draft.customCss}\n\n${example}` : example;
        document.getElementById('tdCustomCss').value = draft.customCss;
        applyWebTheme(draft);
      };
      document.getElementById('btnTdExport').onclick = () => {
        const blob = new Blob([JSON.stringify(draft, null, 2)], { type: 'application/json' });
        const a = document.createElement('a');
        a.href = URL.createObjectURL(blob);
        a.download = `klippercontrol-theme-${draft.presetId || 'custom'}.json`;
        a.click();
        URL.revokeObjectURL(a.href);
      };
      document.getElementById('inpTdImport').onchange = async (e) => {
        const f = e.target.files?.[0];
        if (!f) return;
        try {
          const parsed = JSON.parse(await f.text());
          draft.presetId = parsed.presetId || 'custom';
          draft.layoutDensity = parsed.layoutDensity || 'comfortable';
          draft.navStyle = parsed.navStyle || 'rail';
          draft.fontFamily = parsed.fontFamily || 'default';
          draft.vars = Object.assign({}, WEB_THEME_PRESETS.default.vars, parsed.vars || {});
          draft.customCss = parsed.customCss || '';
          renderDesigner();
        } catch (err) {
          toast(S().themeImportError || 'Theme import error', err.message, 'error');
        }
      };
      document.getElementById('btnTdReset').onclick = async () => {
        const res = await apiJson('/api/theme/reset', { method: 'POST', body: '{}' });
        applyBootstrap(res);
        toast(S().themeResetDone || 'Design obnoven na výchozí', '', 'info');
        closeModal();
        renderSettingsTab();
      };
      document.getElementById('btnTdSave').onclick = async () => {
        const res = await apiJson('/api/theme', { method: 'POST', body: JSON.stringify(draft) });
        applyBootstrap(res);
        toast(S().themeSaved || 'Design webu uložen', '', 'success');
        closeModal();
        renderSettingsTab();
      };
    };

    renderDesigner();
  }

  async function openSystemAndUpdatesModal() {
    if (appState.sysModalTimer) {
      clearInterval(appState.sysModalTimer);
      appState.sysModalTimer = null;
    }
    const s = S();
    let currentStats = null;
    let currentUpdates = null;
    let currentTimelapse = null;
    let activeLogName = null;
    let activeLogText = '';
    let activeLogLoading = false;

    const renderModal = (stats, updates, loading, msg = '', tl = currentTimelapse) => {
      const modalBox = document.getElementById('modalBox');
      const prevScroll = modalBox ? modalBox.scrollTop : 0;
      const prevPre = modalBox ? modalBox.querySelector('pre') : null;
      const prevPreScroll = prevPre ? prevPre.scrollTop : 0;
      currentStats = stats;
      currentUpdates = updates;
      currentTimelapse = tl;
      const repos = updates?.repos || [];
      const anyUpdate = repos.some(r => r.hasUpdate);
      const thrFlags = stats?.throttledFlags || [];
      const thrBits = Number(stats?.throttledBits || 0);
      const hasThrottle = thrBits !== 0 || thrFlags.length > 0;
      const hostMeta = [
        stats?.osDistro,
        stats?.cpuModel,
        (stats?.cpuCount || 0) > 0 ? `${stats.cpuCount} ${s.hostCoresLabel || 'cores'}` : ''
      ].filter(Boolean).join(' • ');
      const loadSuffix = stats?.hostLoad1m != null ? ` • ${s.hostLoadLabel || 'Load (1m)'} ${Number(stats.hostLoad1m).toFixed(2)}` : '';
      const mcus = stats?.mcus || [];

      openModal(`
        <div class="card-header">
          <h3 class="card-title">${esc(s.systemAndUpdatesTitle || 'Unit Diagnostics, Services & Update Manager')}</h3>
          <div class="row">
            <button class="btn btn-sm" id="mSysRefresh">${esc(s.refresh)}</button>
            <button class="btn btn-sm" id="mClose">✕</button>
          </div>
        </div>
        <div class="col-stack">
          ${loading ? `<div class="subtext">${esc(s.loading || 'Loading...')}</div>` : ''}
          ${msg ? `<div class="subtext" style="color:var(--primary)">${esc(msg)}</div>` : ''}
          ${stats ? `
            <div class="col-stack">
              <div style="font-weight:700;font-size:14px">${esc(s.hostHealthTitle || 'Host Health')}</div>
              ${hostMeta ? `<div class="subtext">${esc(hostMeta)}</div>` : ''}
              <div>
                <div class="row-between subtext"><span>CPU</span><strong>${(stats.cpuPercent || 0).toFixed(1)}%${stats.hostTempC != null ? ` (${Number(stats.hostTempC).toFixed(1)} °C)` : ''}${esc(loadSuffix)}</strong></div>
                <div class="progress-track" style="margin-top:4px"><div class="progress-fill" style="width:${Math.min(100, Math.round(stats.cpuPercent || 0))}%"></div></div>
              </div>
              ${(stats.memTotalMb || 0) > 0 ? `
                <div>
                  <div class="row-between subtext"><span>RAM</span><strong>${Math.round(stats.memUsedMb || 0)} / ${Math.round(stats.memTotalMb)} MB</strong></div>
                  <div class="progress-track" style="margin-top:4px"><div class="progress-fill" style="width:${Math.min(100, Math.round(((stats.memUsedMb || 0) / stats.memTotalMb) * 100))}%"></div></div>
                </div>
              ` : ''}
              ${(stats.diskTotalGb || 0) > 0 ? `
                <div>
                  <div class="row-between subtext"><span>Disk</span><strong>${Math.max(0, stats.diskTotalGb - (stats.diskFreeGb || 0)).toFixed(1)} / ${stats.diskTotalGb.toFixed(1)} GB (${esc(s.freeLabel || 'free')} ${(stats.diskFreeGb || 0).toFixed(1)} GB)</strong></div>
                  <div class="progress-track" style="margin-top:4px"><div class="progress-fill" style="width:${Math.min(100, Math.round(((stats.diskTotalGb - (stats.diskFreeGb || 0)) / stats.diskTotalGb) * 100))}%"></div></div>
                </div>
              ` : ''}
              <div style="padding:8px 10px;border-radius:8px;border:1px solid ${hasThrottle ? 'var(--danger)' : '#10b981'};background:${hasThrottle ? 'rgba(239,68,68,0.12)' : 'rgba(16,185,129,0.1)'}">
                <div style="font-weight:700;font-size:12px;color:${hasThrottle ? 'var(--danger)' : '#10b981'}">
                  ${hasThrottle ? `⚠ ${esc(s.throttleAlertTitle || 'Throttle warning')} (0x${thrBits.toString(16)})` : `✓ ${esc(s.throttleOkLabel || 'Power & thermal OK')} (0x0)`}
                </div>
                ${thrFlags.length ? `<div class="subtext" style="color:var(--danger);margin-top:2px">${esc(thrFlags.join(', '))}</div>` : ''}
              </div>
            </div>
            ${mcus.length > 0 ? `
              <div class="col-stack">
                <div style="font-weight:700;font-size:14px">${esc(s.mcuUnitsTitle || 'Klipper MCU Units')}</div>
                ${mcus.map(m => {
                  const retx = m.bytesRetransmit || 0;
                  const inv = m.bytesInvalid || 0;
                  const stall = m.stalledBytes || 0;
                  const bWrite = m.bytesWrite || 0;
                  const highRetx = retx > 1024 && (bWrite <= 0 || (retx / bWrite) > 0.005);
                  const busErr = inv > 0 || stall > 0 || highRetx;
                  const loadPct = Math.max(0, Math.min(100, Number(m.loadPercent || 0)));
                  const chipMeta = [m.chip, (m.freqMhz || 0) > 0 ? `${Number(m.freqMhz).toFixed(0)} MHz` : ''].filter(Boolean).join(' • ');
                  const retxSuffix = retx > 0 ? ` (retx=${retx} B)` : '';
                  return `
                    <div class="file-row" style="flex-direction:column;align-items:stretch;gap:6px;padding:10px;border:1px solid ${busErr ? 'var(--danger)' : 'var(--border)'}">
                      <div class="row-between">
                        <strong>${esc(m.name)}</strong>
                        ${chipMeta ? `<span class="subtext" style="color:var(--primary)">${esc(chipMeta)}</span>` : ''}
                      </div>
                      ${m.version ? `<div class="subtext" style="word-break:break-all">${esc(m.version)}</div>` : ''}
                      <div class="row-between subtext">
                        <span>${esc(s.mcuLoadLabel || 'MCU Load')}: <strong>${loadPct.toFixed(1)}%</strong></span>
                        <span>${esc(s.mcuTaskAvgLabel || 'Task avg')}: ${Number(m.taskAvgUs || 0).toFixed(0)} µs • SRTT: ${Number(m.srttMs || 0).toFixed(2)} ms</span>
                      </div>
                      <div class="progress-track"><div class="progress-fill" style="width:${Math.round(loadPct)}%;${loadPct >= 75 ? 'background:var(--danger)' : ''}"></div></div>
                      <div class="subtext" style="color:${busErr ? 'var(--danger)' : '#10b981'}">
                        ${busErr ? `⚠ ${esc(s.mcuBusErrorsLabel || 'Bus errors')}: retx=${retx}, inv=${inv}, stall=${stall}` : `✓ ${esc(s.mcuNoBusErrors || 'No bus errors')}${retxSuffix}`}
                      </div>
                    </div>
                  `;
                }).join('')}
              </div>
            ` : ''}
            <div class="col-stack">
              <div style="font-weight:700;font-size:14px">${esc(s.logsTitle || 'Klipper / Moonraker Logs')}</div>
              <div class="row">
                <button class="btn btn-sm" data-sys-log="klippy.log">klippy.log</button>
                <button class="btn btn-sm" data-sys-log="moonraker.log">moonraker.log</button>
              </div>
              ${activeLogName ? `
                <div class="col-stack" style="border:1px solid var(--border);border-radius:8px;padding:8px;background:var(--surface-2)">
                  <div class="row-between">
                    <strong>${esc(activeLogName)}</strong>
                    <div class="row">
                      <button class="btn btn-sm" id="mSysLogRefresh">${esc(s.refresh)}</button>
                      <button class="btn btn-sm" id="mSysLogClose">✕</button>
                    </div>
                  </div>
                  ${activeLogLoading ? `<div class="subtext">${esc(s.loading || 'Loading...')}</div>` : `<pre style="margin:0;max-height:240px;overflow:auto;font-size:11px;white-space:pre-wrap;word-break:break-word">${esc(activeLogText || s.logEmpty || 'Log is empty.')}</pre>`}
                </div>
              ` : ''}
            </div>
            ${(stats.services && stats.services.length > 0) ? `
              <div class="col-stack">
                <div style="font-weight:700;font-size:14px">${esc(s.servicesTitle || 'Services')}</div>
                <div class="row">
                  ${stats.services.map(svc => `<button class="btn btn-sm" data-sys-svc="${esc(svc)}">↻ ${esc(svc)}</button>`).join('')}
                </div>
              </div>
            ` : ''}
          ` : ''}
          ${tl ? `
            <div class="col-stack" style="border-top:1px solid var(--border);padding-top:10px">
              <div style="font-weight:700;font-size:14px">${esc(s.timelapseTitle || 'Timelapse (moonraker-timelapse)')}</div>
              <label class="row-between"><span class="subtext">${esc(s.timelapseEnabled || 'Record timelapse')}</span><input type="checkbox" id="mTlEnabled" ${tl.enabled ? 'checked' : ''}/></label>
              <label class="row-between"><span class="subtext">${esc(s.timelapseParkHead || 'Park toolhead')}</span><input type="checkbox" id="mTlPark" ${tl.parkhead ? 'checked' : ''}/></label>
              <label class="row-between"><span class="subtext">${esc(s.timelapseAutoRender || 'Auto-render')}</span><input type="checkbox" id="mTlAuto" ${tl.autorender ? 'checked' : ''}/></label>
              <div class="row">
                <select class="select input-inline" id="mTlMode">
                  <option value="layermacro" ${tl.mode === 'layermacro' ? 'selected' : ''}>layermacro</option>
                  <option value="hyperlapse" ${tl.mode === 'hyperlapse' ? 'selected' : ''}>hyperlapse</option>
                </select>
                <select class="select input-inline" id="mTlFps">
                  <option value="24" ${Number(tl.output_framerate) === 24 ? 'selected' : ''}>24 fps</option>
                  <option value="30" ${Number(tl.output_framerate || 30) === 30 ? 'selected' : ''}>30 fps</option>
                  <option value="60" ${Number(tl.output_framerate) === 60 ? 'selected' : ''}>60 fps</option>
                </select>
              </div>
              <div class="row">
                <button class="btn btn-primary btn-sm" id="mTlSave">${esc(s.save || 'Save')}</button>
                <button class="btn btn-tonal btn-sm" id="mTlRender">${esc(s.timelapseRenderBtn || 'Render video')}</button>
              </div>
            </div>
          ` : ''}
          ${repos.length > 0 ? `
            <div class="col-stack">
              <div class="row-between">
                <div style="font-weight:700;font-size:14px">${esc(s.updatesTitle || 'Update Manager')}</div>
                ${anyUpdate ? `<button class="btn btn-primary btn-sm" id="mSysUpdateAll">${esc(s.updateAllBtn || 'Update All')}</button>` : ''}
              </div>
              ${repos.map(r => `
                <div class="file-row" style="padding:8px 10px">
                  <div class="file-meta">
                    <div class="file-name">${esc(r.name)}</div>
                    <div class="subtext">${r.hasUpdate ? `${esc(r.currentVersion)} → ${esc(r.remoteVersion)}` : `${esc(r.currentVersion)} (${esc(s.upToDate || 'Up to date')})`}</div>
                  </div>
                  ${r.hasUpdate ? `<button class="btn btn-tonal btn-sm" data-sys-up="${esc(r.name)}">${esc(s.updateBtn || 'Update')}</button>` : '<span class="chip chip-success">✓</span>'}
                </div>
              `).join('')}
            </div>
          ` : ''}
        </div>
      `, true);
      document.getElementById('mClose').onclick = closeModal;
      document.getElementById('mSysRefresh').onclick = loadAll;
      document.querySelectorAll('[data-sys-log]').forEach(b => {
        b.onclick = () => openLogTail(b.dataset.sysLog);
      });
      document.getElementById('mSysLogRefresh')?.addEventListener('click', () => {
        if (activeLogName) openLogTail(activeLogName);
      });
      document.getElementById('mSysLogClose')?.addEventListener('click', () => {
        activeLogName = null;
        renderModal(currentStats, currentUpdates, false, '', currentTimelapse);
      });
      document.getElementById('mTlSave')?.addEventListener('click', async () => {
        const nextTl = {
          enabled: document.getElementById('mTlEnabled').checked,
          parkhead: document.getElementById('mTlPark').checked,
          autorender: document.getElementById('mTlAuto').checked,
          mode: document.getElementById('mTlMode').value,
          output_framerate: Number(document.getElementById('mTlFps').value) || 30
        };
        try {
          await apiJson('/api/timelapse/settings', { method: 'POST', body: JSON.stringify(nextTl) });
          renderModal(currentStats, currentUpdates, false, S().timelapseSaved || 'Timelapse saved', nextTl);
        } catch (e) {
          toast('Timelapse', e.message, 'error');
        }
      });
      document.getElementById('mTlRender')?.addEventListener('click', async () => {
        try {
          await apiJson('/api/timelapse/render', { method: 'POST' });
          renderModal(currentStats, currentUpdates, false, S().timelapseRenderStarted || 'Render started', currentTimelapse);
        } catch (e) {
          toast('Timelapse', e.message, 'error');
        }
      });
      document.getElementById('mSysUpdateAll')?.addEventListener('click', async () => {
        try {
          await apiJson('/api/system/upgrade', { method: 'POST', body: JSON.stringify({ target: 'all' }) });
          renderModal(stats, updates, false, S().fullUpdateStarted || 'Full update started', currentTimelapse);
        } catch (e) {
          toast('Update', e.message, 'error');
        }
      });
      document.querySelectorAll('[data-sys-svc]').forEach(b => {
        b.onclick = async () => {
          try {
            await apiJson('/api/system/service', { method: 'POST', body: JSON.stringify({ service: b.dataset.sysSvc, action: 'restart' }) });
            renderModal(stats, updates, false, `Restart: ${b.dataset.sysSvc} OK`, currentTimelapse);
          } catch (e) {
            toast(S().serviceLabel || 'Service', e.message, 'error');
          }
        };
      });
      document.querySelectorAll('[data-sys-up]').forEach(b => {
        b.onclick = async () => {
          try {
            await apiJson('/api/system/upgrade', { method: 'POST', body: JSON.stringify({ target: b.dataset.sysUp }) });
            renderModal(stats, updates, false, `${S().updatingTarget || 'Updating'} ${b.dataset.sysUp}...`, currentTimelapse);
          } catch (e) {
            toast('Update', e.message, 'error');
          }
        };
      });
      if (modalBox && prevScroll > 0) modalBox.scrollTop = prevScroll;
      const nextPre = modalBox ? modalBox.querySelector('pre') : null;
      if (nextPre && prevPreScroll > 0) nextPre.scrollTop = prevPreScroll;
    };
    const openLogTail = async (name) => {
      activeLogName = name;
      activeLogLoading = true;
      activeLogText = '';
      renderModal(currentStats, currentUpdates, false, '', currentTimelapse);
      try {
        const res = await apiJson(`/api/system/log?name=${encodeURIComponent(name)}`);
        activeLogText = res.content || '';
      } catch (e) {
        activeLogText = `${S().errorTitle || 'Error'}: ${e.message}`;
      }
      activeLogLoading = false;
      renderModal(currentStats, currentUpdates, false, '', currentTimelapse);
    };
    const loadAll = async () => {
      renderModal(currentStats, currentUpdates, !currentStats, '', currentTimelapse);
      const [statsRes, updRes, tlRes] = await Promise.all([
        apiJson('/api/system/stats').catch(() => null),
        apiJson('/api/system/updates').catch(() => ({ repos: [] })),
        apiJson('/api/timelapse/settings').catch(() => ({ supported: false }))
      ]);
      renderModal(statsRes || currentStats, updRes, false, '', tlRes?.supported ? (tlRes.settings || {}) : currentTimelapse);
    };
    loadAll();
    let sysPollBusy = false;
    appState.sysModalTimer = setInterval(async () => {
      const backdrop = document.getElementById('modalBackdrop');
      if (!backdrop || backdrop.classList.contains('hidden')) {
        if (appState.sysModalTimer) {
          clearInterval(appState.sysModalTimer);
          appState.sysModalTimer = null;
        }
        return;
      }
      if (sysPollBusy || document.activeElement?.matches('#modalBox input, #modalBox select')) return;
      sysPollBusy = true;
      try {
        const freshStats = await apiJson('/api/system/stats');
        if (freshStats && !backdrop.classList.contains('hidden')) {
          renderModal(freshStats, currentUpdates, false, '', currentTimelapse);
        }
      } catch (_) {}
      finally {
        sysPollBusy = false;
      }
    }, 2000);
  }

  // ---- Fleet Modal ----
  async function openFleetModal() {
    const s = S();
    openModal(`
      <div class="card-header"><h3 class="card-title">${esc(s.fleet)}</h3><button class="btn btn-sm" id="mClose">✕</button></div>
      <div id="fleetList" class="col-stack"><span class="subtext">${esc(s.loadingPrinters || 'Loading printers...')}</span></div>
    `, true);
    document.getElementById('mClose').onclick = closeModal;
    try {
      const res = await apiJson('/api/fleet');
      const items = res.items || [];
      document.getElementById('fleetList').innerHTML = items.map(it => {
        const p = it.profile;
        const pct = Math.round((it.progress || 0) * 100);
        return `
          <div class="card row-between" style="cursor:pointer" data-fleet-pick="${esc(p.id)}">
            <div>
              <div class="row">
                <span class="status-dot ${it.online ? 'online' : 'offline'}"></span>
                <strong>${esc(p.name)}</strong>
                ${p.id === appState.activeProfile?.id ? `<span class="chip active">${esc(s.activeLabel || 'Active')}</span>` : ''}
              </div>
              <div class="subtext" style="margin-top:4px">
                ${it.online ? `${esc(it.printState)} • ${esc((it.filename || '—').split('/').pop())} (${pct}%)` : esc(s.offline)}
              </div>
            </div>
            <div style="text-align:right">
              <div><strong>${(it.extruderTemp || 0).toFixed(0)}°</strong> / ${(it.extruderTarget || 0).toFixed(0)}°</div>
              <div class="subtext">Bed: ${(it.bedTemp || 0).toFixed(0)}° / ${(it.bedTarget || 0).toFixed(0)}°</div>
            </div>
          </div>
        `;
      }).join('');
      document.querySelectorAll('[data-fleet-pick]').forEach(el => {
        el.onclick = async () => {
          const data = await apiJson('/api/profiles/select', { method: 'POST', body: JSON.stringify({ id: el.dataset.fleetPick }) });
          applyBootstrap(data);
          appState.slicer.initialized = false;
          closeModal();
          renderChrome();
          renderActiveTab(true);
        };
      });
    } catch (e) {
      document.getElementById('fleetList').innerHTML = `<div class="banner-error">${esc(e.message)}</div>`;
    }
  }

  function renderActiveTab(fullRebuild = true) {
    if (appState.tab.startsWith('plugin:')) {
      const targetId = appState.tab.slice(7);
      const tab = pluginRegistry.tabs.find(t => t.id === targetId);
      if (tab) {
        const main = document.getElementById('mainContent');
        main.innerHTML = `<div class="card col-stack"><div class="card-header"><h3 class="card-title">${esc(tab.label)}</h3></div><div id="pluginTabBody"></div></div>`;
        const bodyEl = document.getElementById('pluginTabBody');
        try { tab.render(bodyEl, window.KlipperControlAPI); } catch (err) {
          bodyEl.innerHTML = `<div class="banner-error">${esc(err.message || String(err))}</div>`;
        }
        return;
      }
      appState.tab = 'printer';
    }
    switch (appState.tab) {
      case 'printer': renderPrinterTab(fullRebuild); break;
      case 'files': loadFiles(); break;
      case 'slicer': renderSlicerTab(); break;
      case 'control': renderControlTab(); break;
      case 'console': renderConsoleTab(fullRebuild); break;
      case 'heads': renderHeadsTab(); break;
      case 'history': loadHistory(); break;
      case 'fw': renderFwTab(); break;
      case 'settings': renderSettingsTab(); break;
    }
  }

  // ---- Topbar events ----
  document.getElementById('profileSelect').onchange = async (e) => {
    const id = e.target.value;
    if (!id) return;
    const data = await apiJson('/api/profiles/select', { method: 'POST', body: JSON.stringify({ id }) });
    applyBootstrap(data);
    appState.camIndex = null;
    appState.camMode = null;
    appState.slicer.initialized = false;
    renderChrome();
    renderActiveTab(true);
  };

  document.getElementById('btnModeToggle').onclick = async () => {
    const data = await apiJson('/api/profiles/toggle-remote', { method: 'POST', body: '{}' });
    applyBootstrap(data);
    appState.camMode = null;
    renderChrome();
    renderActiveTab(false);
  };

  document.getElementById('btnFleet').onclick = openFleetModal;
  document.getElementById('btnEstop').onclick = () => {
    if (confirm(S().confirmEstop || 'EMERGENCY STOP?')) {
      sendCmd('estop');
    }
  };

  // ---- WebSocket Live Sync ----
  function connectWs() {
    const proto = location.protocol === 'https:' ? 'wss:' : 'ws:';
    const ws = new WebSocket(`${proto}//${location.host}/ws`);
    ws.onmessage = (ev) => {
      try {
        const msg = JSON.parse(ev.data);
        if (msg.type === 'notification') {
          toast(msg.title, msg.message, msg.level || 'info');
          return;
        }
        if (msg.type === 'state') {
          const prevFw = appState.printer.hasExtendedFw;
          const prevProfId = appState.activeProfile?.id;
          const prevQueueSig = `${appState.printer.jobQueueState}|${(appState.printer.jobQueue || []).map(j => j.jobId).join(',')}`;
          const prevCtrlSig = `${appState.printer.hasBedMesh}|${appState.printer.bedMesh?.activeProfile}|${(appState.printer.bedMesh?.profiles || []).join(',')}|${(appState.printer.bedMesh?.probedMatrix || []).length}|${appState.printer.hasProbe}|${appState.printer.hasInputShaper}|${appState.printer.shaperFreqX}|${appState.printer.shaperFreqY}|${(appState.printer.moonrakerPowerDevices || []).map(d => `${d.device}:${d.isOn}`).join(',')}|${appState.printer.printState}`;
          appState.printer = msg.printer;
          appState.power = msg.power;
          appState.autoPowerOff = !!msg.autoPowerOff;
          if (appState.activeProfile && msg.activeProfileId === appState.activeProfile.id) {
            appState.activeProfile.use_remote = !!msg.useRemote;
          }
          notifyPluginListeners();
          renderChrome();
          if (appState.tab === 'printer') renderPrinterTab(false);
          else if (appState.tab === 'console') renderConsoleTab(false);
          else if (appState.tab === 'heads' && !document.activeElement?.matches('input,select')) renderHeadsTab();
          else if (appState.tab === 'files') {
            const nextQueueSig = `${msg.printer.jobQueueState}|${(msg.printer.jobQueue || []).map(j => j.jobId).join(',')}`;
            if (nextQueueSig !== prevQueueSig) {
              renderFilesTab(document.activeElement?.id === 'inpFileSearch');
            }
          }
          else if (appState.tab === 'control' && !document.activeElement?.matches('input,select')) {
            const nextCtrlSig = `${msg.printer.hasBedMesh}|${msg.printer.bedMesh?.activeProfile}|${(msg.printer.bedMesh?.profiles || []).join(',')}|${(msg.printer.bedMesh?.probedMatrix || []).length}|${msg.printer.hasProbe}|${msg.printer.hasInputShaper}|${msg.printer.shaperFreqX}|${msg.printer.shaperFreqY}|${(msg.printer.moonrakerPowerDevices || []).map(d => `${d.device}:${d.isOn}`).join(',')}|${msg.printer.printState}`;
            if (nextCtrlSig !== prevCtrlSig) {
              renderControlTab();
            } else {
              const coordLine = document.getElementById('ctrlCoordLine');
              if (coordLine && msg.printer) {
                const p = msg.printer;
                coordLine.textContent = `Homed: ${p.homedAxes ? p.homedAxes.toUpperCase() : '—'} • X:${p.toolheadX?.toFixed(1) ?? '—'} Y:${p.toolheadY?.toFixed(1) ?? '—'} Z:${p.toolheadZ?.toFixed(2) ?? '—'}`;
                drawBedMeshCanvas(p.bedMesh);
              }
            }
          }
          if (prevFw !== appState.printer.hasExtendedFw || prevProfId !== msg.activeProfileId) {
            renderChrome();
          }
          if (appState.gcodeModalRefresh) {
            appState.gcodeModalRefresh();
          }
        }
      } catch {}
    };
    ws.onclose = () => setTimeout(connectWs, 2000);
  }

  window.addEventListener('beforeunload', () => stopCameraMedia(true));

  // ---- Boot ----
  (async function init() {
    if ('serviceWorker' in navigator) {
      navigator.serviceWorker.register('/sw.js').catch(() => {});
    }
    try {
      const boot = await apiJson('/api/bootstrap');
      applyBootstrap(boot);
      if (!appState.config.profiles || appState.config.profiles.length === 0) {
        appState.tab = 'settings';
      }
    } catch (e) {
      toast(S().connectError || 'Connection error', e.message, 'error');
    }
    renderChrome();
    renderActiveTab(true);
    connectWs();
  })();
})();
