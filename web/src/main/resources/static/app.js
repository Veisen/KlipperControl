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

  const appState = {
    tab: 'printer',
    config: { profiles: [], activeProfileId: '', language: 'auto', snapshotIntervalMs: 600, autoSwitchLanCf: true, multiacePreflight: false, multiaceSelect: 'auto', multiaceTolerance: 'exact', mqtt: {}, dashboardCards: defaultDashboardCards() },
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
    // Snapmaker Cloud account state
    snapmakerCloud: {
      signedIn: false,
      region: 'global',
      email: '',
      hasRefreshToken: false,
      expiresAtSec: 0,
      regions: {
        global: { apiBase: 'https://api.snapmaker.com/iot', webLoginUrl: 'https://id.snapmaker.com?from=orca' },
        cn: { apiBase: 'https://api.snapmaker.cn/iot', webLoginUrl: 'https://id.snapmaker.cn?from=orca' }
      },
      authTab: 'password',
      emailDraft: '',
      codeSent: false,
      busy: false,
      devices: [],
      devicesLoaded: false,
      error: '',
      _regionTouched: false
    },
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
    aceDryerOpen: {},
    slicer: {
      state: null,
      mode: (typeof localStorage !== 'undefined' && localStorage.getItem('kc_slicer_mode') === 'full') ? 'full' : 'quick',
      userPickedMode: false,
      autoPromotedExpert: false,
      widePanel: (typeof localStorage !== 'undefined' && localStorage.getItem('kc_slicer_wide') === '1'),
      showPrinterBar: (typeof localStorage === 'undefined' || localStorage.getItem('kc_slicer_pbar') !== '0'),
      fullTab: 'process',
      fullPageIdx: { print: 0, filament: 0, printer: 0, object: 0 },
      extruderIdx: 0,
      search: '',
      selectedObj: null,
      objectLayerMode: false,
      selectedRange: null,
      gizmoTab: 'move',
      gizmoCoords: 'world',
      uniformScale: true,
      gizmoInfo: null,
      gizmoInfoKey: '',
      layersState: null,
      layersObjKey: '',
      expandedObjs: {},
      appConfigs: {},
      imexState: null,
      schema: null,
      schemaLang: '',
      layout: null,
      layoutLang: '',
      quickConfig: null,
      fullConfig: null,
      fullConfigKey: '',
      presetLists: {},
      vpFetching: false,
      vpPending: false,
      vpPendingInteractive: false,
      vpLastVer: 0,
      vpBlobUrl: '',
      vpDrag: null,
      vpWheelTimer: null,
      vpWheelFactor: 1,
      vpWheelPt: null,
      vpWheelBusy: false,
      vpSettleTimer: null,
      layerBusy: false,
      layerPending: null,
      askShownId: null,
      busy: false,
      renderSig: '',
      frameTimer: null,
      gizmoFolded: false,
      gizmoData: {},
      gizmoDataKey: '',
      sectionState: null,
      sectionOpen: false,
      openMenu: '',
      imexGhost: null,
      overlay: null,
      singleSidedScale: false,
      cutKeep: { keep_upper: true, keep_lower: true, place_upper: true, place_lower: false, flip_upper: false, flip_lower: false, keep_as_parts: false },
      simplifyTimer: null,
      paintLastTs: 0,
      textDebounce: null
    }
  };

  const SLICER_PAINT_GIZMOS = new Set(['Support painting', 'Seam painting', 'Color painting', 'Fuzzy skin painting', 'Texture displacement']);

  function S() {
    return window.resolveWebStrings(appState.config.language);
  }

  function effectiveWebLang() {
    const raw = String(appState.config.language || 'auto').trim().toLowerCase();
    if (!raw || raw === 'auto') {
      return String(navigator.language || 'en').slice(0, 2).toLowerCase() || 'en';
    }
    return raw;
  }

  function invalidateSlicerTranslationCaches() {
    const sl = appState.slicer;
    if (!sl) return;
    sl.schema = null;
    sl.schemaLang = '';
    sl.layout = null;
    sl.layoutLang = '';
    sl.fullConfigKey = '';
    sl.quickConfig = null;
    sl.fullConfig = null;
    sl.presetLists = {};
    sl.imexState = null;
    sl.layersObjKey = '';
    sl.renderSig = '';
  }

  function hasRealAceSlot(as) {
    if (!as) return false;
    if (as.material || as.subType || as.brand || as.sku) return true;
    const css = String(as.colorCss || '').trim().toUpperCase();
    if (css && css !== '#000000') return true;
    if (as.colorHex != null && (Number(as.colorHex) & 0xFFFFFF) !== 0) return true;
    return String(as.status || '').toLowerCase() === 'loaded';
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
    if (data.app) appState.appInfo = data.app;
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
    if (Object.prototype.hasOwnProperty.call(data, 'activeProfile')) {
      appState.activeProfile = data.activeProfile || null;
    }
    if (data.snapmakerCloud) {
      const sc = appState.snapmakerCloud;
      const prevSignedIn = sc.signedIn;
      sc.signedIn = !!data.snapmakerCloud.signedIn;
      if (sc.signedIn || !sc._regionTouched) {
        sc.region = data.snapmakerCloud.region || 'global';
      }
      sc.email = data.snapmakerCloud.email || '';
      sc.hasRefreshToken = !!data.snapmakerCloud.hasRefreshToken;
      sc.expiresAtSec = Number(data.snapmakerCloud.expiresAtSec || 0);
      if (data.snapmakerCloud.regions) sc.regions = data.snapmakerCloud.regions;
      if (!sc.signedIn && prevSignedIn) {
        sc.devices = [];
        sc.devicesLoaded = false;
      }
      if (sc.signedIn) sc.error = '';
    }
    if (data.printer) appState.printer = data.printer;
    if (data.power) appState.power = data.power;
    if (data.dryer) appState.dryer = data.dryer;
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
    if (appState.preflightCancelCb) {
      const cb = appState.preflightCancelCb;
      appState.preflightCancelCb = null;
      cb();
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

    const profileConnectionMode = (p) => {
      if (!p) return 'lan';
      const m = String(p.connection_mode || '').trim().toLowerCase();
      if (m === 'lan' || m === 'cf' || m === 'snapmaker') return m;
      return p.use_remote ? 'cf' : 'lan';
    };
    const profileAvailableModes = (p) => {
      if (!p) return [];
      const cur = profileConnectionMode(p);
      const out = [];
      if (p.host || cur === 'lan') out.push('lan');
      if (p.remote_url || cur === 'cf') out.push('cf');
      if (p.snapmaker_sn || cur === 'snapmaker') out.push('snapmaker');
      return out;
    };
    const connectionModeBadgeLabel = (m) => {
      if (m === 'cf') return 'CF';
      if (m === 'snapmaker') return 'SM Cloud';
      return 'LAN';
    };

    const modeSwitcher = document.getElementById('modeSwitcher');
    const curMode = profileConnectionMode(prof);
    const availModes = profileAvailableModes(prof);
    if (modeSwitcher) {
      if (prof && (availModes.length > 1 || curMode === 'snapmaker')) {
        modeSwitcher.classList.remove('hidden');
        modeSwitcher.innerHTML = availModes.map(m => {
          const isAct = m === curMode;
          return `<button type="button" class="mode-seg ${isAct ? 'active' : ''}" data-conn-mode="${esc(m)}" ${isAct ? 'aria-pressed="true"' : 'aria-pressed="false"'}>${esc(connectionModeBadgeLabel(m))}</button>`;
        }).join('');
        modeSwitcher.querySelectorAll('[data-conn-mode]').forEach(btn => {
          btn.onclick = async () => {
            const targetMode = btn.dataset.connMode;
            if (!targetMode || targetMode === curMode) return;
            modeSwitcher.querySelectorAll('button').forEach(b => { b.disabled = true; });
            try {
              const data = await apiJson('/api/profiles/toggle-remote', {
                method: 'POST',
                body: JSON.stringify({ id: prof.id, mode: targetMode })
              });
              applyBootstrap(data);
              appState.camMode = null;
              appState.camAutoFallback = null;
              appState.camIndex = null;
              stopCameraMedia(true);
              if (appState.camModalOpen) closeModal();
              renderChrome();
              renderActiveTab(false);
            } catch (err) {
              toast(S().connectionModeLabel || 'Connection mode', err.message, 'error');
              renderChrome();
            }
          };
        });
      } else {
        modeSwitcher.classList.add('hidden');
        modeSwitcher.innerHTML = '';
      }
    }

    document.getElementById('btnFleet').textContent = `${s.fleet} (${profiles.length})`;

    // Nav items
    const items = [
      { id: 'printer', label: s.tabPrinter, icon: '<path d="M3 10.5L12 3l9 7.5V20a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z"/>' },
      { id: 'files', label: s.tabFiles, icon: '<path d="M4 6h16M4 12h16M4 18h10"/>' },
      { id: 'control', label: s.tabControl, icon: '<circle cx="12" cy="12" r="3"/><path d="M12 2v3m0 14v3M2 12h3m14 0h3M4.9 4.9l2.1 2.1m9.9 9.9l2.1 2.1m0-14.1l-2.1 2.1M7 17l-2.1 2.1"/>' },
      { id: 'console', label: s.tabConsole, icon: '<polyline points="4 17 10 11 4 5"/><line x1="12" y1="19" x2="20" y2="19"/>' },
      { id: 'heads', label: s.tabHeads, icon: '<rect x="3" y="4" width="18" height="16" rx="2"/><path d="M8 4v16M16 4v16"/>' },
      ...(p.hasExtendedFw ? [{ id: 'fw', label: s.tabFw, icon: '<rect x="2" y="4" width="20" height="14" rx="2"/><path d="M8 21h8M12 18v3"/>' }] : []),
      { id: 'history', label: s.tabHistory, icon: '<circle cx="12" cy="12" r="9"/><polyline points="12 7 12 12 15 15"/>' },
      { id: 'slicer', label: s.tabSlicer || 'Slicer', icon: '<polygon points="12 2 21 7 21 17 12 22 3 17 3 7 12 2"/><polyline points="3 7 12 12 21 7"/><line x1="12" y1="22" x2="12" y2="12"/>' },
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

    const appInfo = appState.appInfo || {};
    const verText = appInfo.version ? `v${appInfo.version}` : '';
    const buildTag = appInfo.build ? `#${appInfo.build}` : (appInfo.commit || '');
    const railFooter = verText
      ? `<button type="button" id="btnRailVersion" title="KlipperControl Web ${esc(verText)}${buildTag ? ' • ' + esc(buildTag) : ''}" style="margin-top:auto;padding:6px 2px;border:none;background:transparent;color:var(--text-dim);font-size:10px;line-height:1.25;cursor:pointer;text-align:center;opacity:.8">${esc(verText)}${buildTag ? `<br><span style="opacity:.7">${esc(buildTag)}</span>` : ''}</button>`
      : '';
    document.getElementById('navRail').innerHTML = navHtml + railFooter;
    document.getElementById('bottomNav').innerHTML = navHtml;
    const btnRailVer = document.getElementById('btnRailVersion');
    if (btnRailVer) {
      btnRailVer.onclick = () => {
        if (appState.tab !== 'settings') {
          stopCameraMedia();
          appState.tab = 'settings';
          renderChrome();
          renderActiveTab();
        }
        setTimeout(() => document.getElementById('cardAboutCredits')?.scrollIntoView({ behavior: 'smooth', block: 'end' }), 80);
      };
    }

    document.querySelectorAll('[data-tab]').forEach(btn => {
      btn.onclick = () => {
        const nextTab = btn.dataset.tab;
        if (nextTab !== appState.tab) {
          stopCameraMedia();
          appState.tab = nextTab;
          renderChrome();
          renderActiveTab();
          if (nextTab === 'heads' || nextTab === 'slicer') {
            apiJson('/api/printer/refresh-ace', { method: 'POST', body: '{}' })
              .then(r => {
                if (r?.printer) {
                  appState.printer = r.printer;
                  if (appState.tab === 'heads') renderHeadsTab();
                  else if (appState.tab === 'slicer') renderSlicerTab(false);
                }
              })
              .catch(() => {});
          }
        }
      };
    });
  }

  // ---- Camera helpers ----
  function isSnapmakerCloudActive() {
    const prof = appState.activeProfile;
    if (!prof) return false;
    return String(prof.connection_mode || '').trim().toLowerCase() === 'snapmaker';
  }

  function getEffectiveCams() {
    const prof = appState.activeProfile;
    const smMode = isSnapmakerCloudActive();
    const rawCams = appState.printer.webcams || [];
    if (smMode) {
      const hasCamBase = !!(prof && (
        String(prof.host || '').trim() ||
        String(prof.remote_url || '').trim() ||
        /^https?:\/\//i.test(String(prof.cam_url || '').trim())
      ));
      const usableCams = rawCams.filter(c => {
        if (c.isRemoteScreen) return false;
        const u = String(c.streamUrl || '').trim();
        return /^https?:\/\//i.test(u) || /^rtsps?:\/\//i.test(u) || (hasCamBase && u.startsWith('/'));
      });
      if (usableCams.length > 0) return usableCams;
    } else if (rawCams.length > 0) {
      return rawCams;
    }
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

  function resolveWebRemoteScreenPath(cam) {
    const raw = String(cam?.streamUrl || '').trim();
    if (!raw) return '/screen/';
    if (raw.startsWith('/')) return raw;
    try {
      const u = new URL(raw);
      return `${u.pathname || '/'}${u.search || ''}`;
    } catch {
      if (raw.toLowerCase().includes('/multiace')) return '/multiace/?panel=1';
      return '/screen/';
    }
  }

  function mountCameraViewport(containerEl, statusEl) {
    const { cam, idx, mode } = resolveCamSelection();
    const prof = appState.activeProfile;
    const profId = prof?.id || '';
    const connMode = prof?.connection_mode || (prof?.use_remote ? 'cf' : 'lan');
    const tfCss = camTransformStyle(cam);
    const key = `${profId}|${idx}|${mode}|${appState.camRunning}|${connMode}|${tfCss}`;
    if (appState.activeCamKey === key && containerEl.childElementCount > 0) return;

    stopCameraMedia();
    appState.activeCamKey = key;

    if (!cam) {
      if (connMode === 'snapmaker') {
        containerEl.innerHTML = `<div class="subtext" style="padding:16px;text-align:center">${esc(S().snapmakerNoCamHint || 'Live camera requires LAN or Cloudflare connection (Snapmaker Cloud does not relay video).')}</div>`;
        if (statusEl) statusEl.textContent = 'Snapmaker Cloud';
      } else {
        containerEl.innerHTML = `<span class="subtext">${esc(S().offline)}</span>`;
        if (statusEl) statusEl.textContent = S().offline;
      }
      return;
    }
    if (!appState.camRunning) {
      containerEl.innerHTML = `<span class="subtext">${esc(S().cameraInactive)}</span>`;
      if (statusEl) statusEl.textContent = S().cameraInactive;
      return;
    }

    if (mode === 'REMOTE_SCREEN') {
      const pathAndQuery = resolveWebRemoteScreenPath(cam);
      const src = `/proxy/screen/${encodeURIComponent(profId)}${pathAndQuery.startsWith('/') ? pathAndQuery : '/' + pathAndQuery}`;
      containerEl.innerHTML = `<iframe src="${src}" allowfullscreen></iframe>`;
      if (statusEl) statusEl.textContent = (cam.name && cam.name.toLowerCase().includes('multiace')) ? cam.name : S().remoteScreen;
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
    const smCloudMode = isSnapmakerCloudActive();
    const hasReachableCam = getEffectiveCams().length > 0;
    const hasExtras = (p.sensors?.length || 0) + (p.fans?.length || 0) + (p.lights?.length || 0) > 0;
    const visibleIds = normalizeDashboardCards(appState.config.dashboardCards)
      .filter(c => c.enabled && WEB_DASHBOARD_CARD_IDS.has(c.id))
      .map(c => c.id)
      .filter(id => {
        if (id === 'camera' && smCloudMode && !hasReachableCam) return false;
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
            ${(p.filename && !smCloudMode) ? `<button class="btn btn-tonal btn-sm" id="btnGcodePreview">${esc(s.gcodePreviewBtn || '2D Preview')}</button>` : ''}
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
              const dryer = appState.dryer || {};
              if (dryer.configured && Array.isArray(dryer.zones) && dryer.zones.length > 0) {
                const srcTag = dryer.source === 'KLIPPER' ? 'Klipper' : (dryer.source === 'DIRECT_HTTP' ? 'HTTP' : '');
                const updTag = dryer.updateAvail && dryer.latestVer ? ` • ↑ ${esc(dryer.latestVer)}` : '';
                const zHtml = dryer.zones.map(z => {
                  const lbl = z.name && z.name.length <= 2 ? z.name : (z.name || 'Z');
                  const rh = z.rhPct != null ? ` RH ${Number(z.rhPct).toFixed(1)}%` : '';
                  const tg = Number(z.targetC || 0) >= 1 ? `→${Math.round(z.targetC)}°` : '';
                  const ph = !dryer.online || !z.online ? 'OFF' : (z.hasFault ? 'ERR' : (z.standby ? 'STBY' : (z.phase || 'IDLE')));
                  return `<span style="margin-right:8px"><strong>${esc(lbl)}:</strong> ${(Number(z.tempC) || 0).toFixed(1)}°C${rh} ${tg} <span style="opacity:.75">${esc(ph)}</span></span>`;
                }).join('');
                boxes.push(`
                  <div class="metric-box" id="boxSpacePiDryer" style="grid-column:1 / -1;cursor:pointer;${dryer.anyFault ? 'border-color:var(--danger)' : ''}">
                    <div class="metric-label">Dryer${srcTag ? ' • ' + esc(srcTag) : ''}${dryer.fwVer ? ' • ' + esc(dryer.fwVer) : ''}${updTag}</div>
                    <div class="metric-sub" style="font-size:13px;margin-top:4px;color:var(--text)">${zHtml}</div>
                  </div>
                `);
              }
              ghs.filter(g => !g.isDryer && (!pb.detected || (g.objectName !== pb.heaterObjectName && !g.isBreath))).forEach(g => {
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
      const dryerBox = document.getElementById('boxSpacePiDryer');
      if (dryerBox) dryerBox.onclick = () => openSpacePiDryerModal();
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
    } else {
      if (camSlot.dataset.controlsKey || camSlot.childElementCount > 0) {
        stopCameraMedia(true);
        camSlot.dataset.controlsKey = '';
        camSlot.innerHTML = '';
      }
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

  async function openGcodePreviewModal(filename) {
    const s = S();
    const shortName = String(filename || '').split('/').pop();
    openModal(`
      <div class="card-header">
        <div style="min-width:0;flex:1">
          <h3 class="card-title">${esc(s.gcodePreviewTitle || '2D G-Code Toolpath Preview')}</h3>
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
      const data = await apiJson(`/api/files/gcode-preview?path=${encodeURIComponent(filename)}`);
      const body = document.getElementById('gcodePreviewBody');
      if (!body) return;
      const layers = data.layers || [];
      if (layers.length === 0) {
        body.innerHTML = `<div class="subtext">${esc(s.gcodeEmpty || 'No printable toolpaths found.')}</div>`;
        return;
      }

      const isPrintingSame = () => {
        const p = appState.printer;
        const pf = String(p.filename || '');
        if (!pf || (p.printState !== 'printing' && p.printState !== 'paused')) return false;
        return pf === filename || pf.split('/').pop() === shortName;
      };

      let layerIdx = 0;
      let zoom = 1;
      let panX = 0;
      let panY = 0;
      let showTravel = false;
      let showGhost = true;
      let autoFollow = isPrintingSame();

      body.innerHTML = `
        <div style="position:relative;background:#0a0f18;border:1px solid var(--border);border-radius:10px;overflow:hidden">
          <canvas id="gcodeCanvas" width="760" height="460" style="width:100%;height:420px;display:block;cursor:grab;touch-action:none"></canvas>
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
            <input type="range" id="gcLayerSlider" min="0" max="${layers.length - 1}" value="0" style="flex:1;accent-color:var(--primary)"/>
            <button class="btn btn-sm" id="gcLayerNext">+</button>
          </div>
        ` : ''}
        <div class="row" style="gap:6px;flex-wrap:wrap">
          <button class="chip" id="gcToggleTravel">${esc(s.gcodeShowTravel || 'Travel')}</button>
          <button class="chip active" id="gcToggleGhost">${esc(s.gcodeGhostLayers || 'All layers')}</button>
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

        const pad = 18;
        const baseScale = Math.min((canvas.width - pad * 2) / worldW, (canvas.height - pad * 2) / worldH);
        const effScale = baseScale * zoom;
        const cx = canvas.width / 2 + panX;
        const cy = canvas.height / 2 + panY;
        const midX = (bedMinX + bedMaxX) / 2;
        const midY = (bedMinY + bedMaxY) / 2;
        const sx = (wx) => cx + (wx - midX) * effScale;
        const sy = (wy) => cy - (wy - midY) * effScale;

        ctx.clearRect(0, 0, canvas.width, canvas.height);

        // Bed grid
        const bMinX = p.bedMinX ?? 0, bMaxX = p.bedMaxX ?? 220;
        const bMinY = p.bedMinY ?? 0, bMaxY = p.bedMaxY ?? 220;
        ctx.strokeStyle = '#141c2b';
        ctx.lineWidth = 1;
        for (let gx = Math.ceil(bMinX / 50) * 50; gx < bMaxX; gx += 50) {
          ctx.beginPath();
          ctx.moveTo(sx(gx), sy(bMaxY));
          ctx.lineTo(sx(gx), sy(bMinY));
          ctx.stroke();
        }
        for (let gy = Math.ceil(bMinY / 50) * 50; gy < bMaxY; gy += 50) {
          ctx.beginPath();
          ctx.moveTo(sx(bMinX), sy(gy));
          ctx.lineTo(sx(bMaxX), sy(gy));
          ctx.stroke();
        }
        ctx.strokeStyle = '#334155';
        ctx.lineWidth = 1.5;
        ctx.strokeRect(sx(bMinX), sy(bMaxY), sx(bMaxX) - sx(bMinX), sy(bMinY) - sy(bMaxY));

        // Exclude object polygons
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

        // Ghost background layers
        if (showGhost && layerIdx > 0) {
          ctx.strokeStyle = 'rgba(148,163,184,0.16)';
          ctx.lineWidth = 1;
          const stepLayer = Math.max(1, Math.floor(layerIdx / 25));
          for (let li = 0; li < layerIdx; li += stepLayer) {
            const segs = layers[li].segs || [];
            const segStep = Math.max(1, Math.floor((segs.length / 6) / 300)) * 6;
            ctx.beginPath();
            for (let i = 0; i + 5 < segs.length; i += segStep) {
              if (segs[i + 5] === 0) {
                ctx.moveTo(sx(segs[i]), sy(segs[i + 1]));
                ctx.lineTo(sx(segs[i + 2]), sy(segs[i + 3]));
              }
            }
            ctx.stroke();
          }
        }

        // Current layer
        const cur = layers[layerIdx];
        const segs = cur.segs || [];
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

        // Live nozzle crosshair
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

      let dragging = false, lastX = 0, lastY = 0;
      canvas.onpointerdown = (e) => { dragging = true; lastX = e.clientX; lastY = e.clientY; canvas.setPointerCapture(e.pointerId); canvas.style.cursor = 'grabbing'; };
      canvas.onpointermove = (e) => {
        if (!dragging) return;
        panX += e.clientX - lastX;
        panY += e.clientY - lastY;
        lastX = e.clientX;
        lastY = e.clientY;
        draw();
      };
      canvas.onpointerup = () => { dragging = false; canvas.style.cursor = 'grab'; };
      canvas.onwheel = (e) => {
        e.preventDefault();
        zoom = Math.max(0.6, Math.min(14, zoom * (e.deltaY < 0 ? 1.15 : 0.87)));
        draw();
      };

      document.getElementById('gcZoomIn').onclick = () => { zoom = Math.min(14, zoom * 1.35); draw(); };
      document.getElementById('gcZoomOut').onclick = () => { zoom = Math.max(0.6, zoom / 1.35); draw(); };
      document.getElementById('gcZoomReset').onclick = () => { zoom = 1; panX = 0; panY = 0; draw(); };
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
          ${(() => {
            const smFiles = isSnapmakerCloudActive();
            const canUploadRoot = !smFiles ? (appState.filesRoot === 'gcodes' || appState.filesRoot === 'config') : (appState.filesRoot === 'gcodes');
            return `
          <div class="row">
            ${canUploadRoot ? `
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

          ${canUploadRoot ? `
          <div class="dropzone" id="fileDropzone">
            <span>${esc(s.dropzoneHint || 'Drop file here to upload')}${appState.filesRoot === 'gcodes' ? ` ${esc(s.dropzonePrintHint || '')}` : ''}</span>
          </div>
          ` : ''}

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
              ${!smFiles ? `<button class="btn btn-sm btn-tonal" id="btnDownloadSelected">${esc(s.download)} (${appState.filesSelected.size})</button>` : ''}
              <button class="btn btn-sm" id="btnMoveSelected">${esc(s.move)} (${appState.filesSelected.size})</button>
              <button class="btn btn-sm btn-danger-soft" id="btnDelSelected">${esc(s.delete)} (${appState.filesSelected.size})</button>
            </div>
          ` : ''}`;
          })()}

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

            const smFilesRow = isSnapmakerCloudActive();
            let thumbHtml = `<div class="file-thumb">${isVideo ? '🎬' : (isGcode ? 'G' : '📄')}</div>`;
            if (!smFilesRow && isImage) {
              const imgUrl = `/api/files/download?root=${encodeURIComponent(appState.filesRoot)}&path=${encodeURIComponent(f.path)}&inline=1`;
              thumbHtml = `<img class="file-thumb" src="${imgUrl}" data-view-image="${esc(f.path)}" style="cursor:pointer" alt=""/>`;
            } else if (!smFilesRow && isVideo) {
              const base = f.path.replace(/\.[^.]+$/, '').toLowerCase();
              const thumbRel = itemByPathLower.get(`${base}.jpg`) || itemByPathLower.get(`${base}.jpeg`) || itemByPathLower.get(`${base}.png`);
              if (thumbRel) {
                const vThumbUrl = `/api/files/download?root=${encodeURIComponent(appState.filesRoot)}&path=${encodeURIComponent(thumbRel)}&inline=1`;
                thumbHtml = `<img class="file-thumb" src="${vThumbUrl}" data-play-video="${esc(f.path)}" style="cursor:pointer" alt=""/>`;
              }
            } else if (!smFilesRow && appState.filesRoot === 'gcodes' && isGcode) {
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
                    ${(appState.filesRoot === 'gcodes' && isGcode) ? `<button class="btn btn-sm btn-primary" data-print-path="${esc(f.path)}">${esc(s.startPrint)}</button>${!smFilesRow ? `<button class="btn btn-sm btn-tonal" data-preview-gcode="${esc(f.path)}">2D</button>` : ''}<button class="btn btn-sm" data-queue-path="${esc(f.path)}" title="${esc(s.addToQueue || 'Do fronty')}">+Q</button>` : ''}
                    ${(!smFilesRow && isVideo) ? `<button class="btn btn-sm btn-tonal" data-play-video="${esc(f.path)}">${esc(s.playVideo || 'Play')}</button>` : ''}
                    ${(!smFilesRow && isImage) ? `<button class="btn btn-sm btn-tonal" data-view-image="${esc(f.path)}">${esc(s.viewImage || 'View')}</button>` : ''}
                    ${(!smFilesRow && isTextEditable) ? `<button class="btn btn-sm btn-tonal" data-edit-text="${esc(f.path)}">${esc(s.edit || 'Upravit')}</button>` : ''}
                    ${!smFilesRow ? `<a class="btn btn-sm" data-dl-path="${esc(f.path)}" href="/api/files/download?root=${encodeURIComponent(appState.filesRoot)}&path=${encodeURIComponent(f.path)}">${esc(s.download)}</a>` : ''}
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
    const dz = document.getElementById('fileDropzone');
    if (dz) {
      dz.ondragover = (e) => { e.preventDefault(); dz.classList.add('dragover'); };
      dz.ondragleave = () => dz.classList.remove('dragover');
      dz.ondrop = (e) => {
        e.preventDefault();
        dz.classList.remove('dragover');
        if (e.dataTransfer.files?.[0]) uploadFile(e.dataTransfer.files[0], null);
      };
    }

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
          ${!isSnapmakerCloudActive() ? `<img src="/api/files/thumbnail?path=${encodeURIComponent(path)}" onerror="this.style.display='none'" style="width:110px;height:110px;border-radius:10px;object-fit:cover;background:#0a0e16;border:1px solid var(--border)" alt=""/>` : ''}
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
            <div class="row" style="margin-bottom:12px;flex-wrap:wrap">
              <button class="btn btn-primary btn-sm" data-home="">${esc(s.homeAll)}</button>
              <button class="btn btn-sm" data-home="X">Home X</button>
              <button class="btn btn-sm" data-home="Y">Home Y</button>
              <button class="btn btn-sm" data-home="Z">Home Z</button>
              <button class="btn btn-sm btn-danger-soft" id="btnCtrlMotorsOff" ${p.printState === 'printing' ? 'disabled' : ''}>${esc(s.motorsOff || 'Motory Off (M84)')}</button>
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
            <div class="row" style="margin-bottom:10px">
              <button class="btn btn-tonal" id="btnExtrude">Extrude +${ext} mm</button>
              <button class="btn" id="btnRetract">Retract -${ext} mm</button>
            </div>
            <div class="row" style="flex-wrap:wrap;gap:6px">
              <button class="btn btn-sm" data-ctrl-preheat="pla">PLA (210/60)</button>
              <button class="btn btn-sm" data-ctrl-preheat="petg">PETG (240/80)</button>
              <button class="btn btn-sm" data-ctrl-preheat="abs">ABS (260/100)</button>
              <button class="btn btn-sm" data-ctrl-preheat="tpu">TPU (225/50)</button>
              <button class="btn btn-sm btn-tonal" id="btnCtrlCooldown">${esc(s.cooldown || 'Vypnout topení')}</button>
            </div>
          </div>

          <div class="card col-stack">
            <div class="card-header">
              <h3 class="card-title">${esc(s.liveTuningTitle || 'Live Ladění (Z-Offset, Rychlost, Flow)')}</h3>
              <span class="subtext" id="ctrlZOffsetReadout">Z-Offset: <strong>${(Number(p.zOffset) || 0) >= 0 ? '+' : ''}${(Number(p.zOffset) || 0).toFixed(3)} mm</strong></span>
            </div>
            <div class="row" style="gap:6px;flex-wrap:wrap">
              <button class="btn btn-sm" data-ctrl-z="-0.05">-0.05</button>
              <button class="btn btn-sm" data-ctrl-z="-0.01">-0.01</button>
              <button class="btn btn-sm" data-ctrl-z="0.01">+0.01</button>
              <button class="btn btn-sm" data-ctrl-z="0.05">+0.05</button>
            </div>
            <div>
              <div class="row-between">
                <span class="subtext">${esc(s.speedFactorLabel || 'Rychlost (M220)')}</span>
                <div class="row" style="gap:6px"><strong id="ctrlSpeedVal">${Number(p.speedFactor) || 100}%</strong><button type="button" class="btn btn-sm" id="btnCtrlResetSpeed" style="padding:1px 6px;font-size:11px">100%</button></div>
              </div>
              <div class="slider-row"><input type="range" min="10" max="300" value="${Number(p.speedFactor) || 100}" id="rngCtrlSpeed"/></div>
            </div>
            <div>
              <div class="row-between">
                <span class="subtext">${esc(s.flowFactorLabel || 'Flow / Extruze (M221)')}</span>
                <div class="row" style="gap:6px"><strong id="ctrlFlowVal">${Number(p.extrudeFactor) || 100}%</strong><button type="button" class="btn btn-sm" id="btnCtrlResetFlow" style="padding:1px 6px;font-size:11px">100%</button></div>
              </div>
              <div class="slider-row"><input type="range" min="50" max="200" value="${Number(p.extrudeFactor) || 100}" id="rngCtrlFlow"/></div>
            </div>
          </div>

          <div class="card col-stack">
            <div class="card-header"><h3 class="card-title">${esc(s.motionTuningTitle || 'Kinematika, Pressure Advance & Retrakce')}</h3></div>
            <div class="row">
              <div class="field"><label>${esc(s.maxVelocityLabel || 'Max Velocity (mm/s)')}</label><input class="input" type="number" step="10" min="1" id="inpCtrlMaxVel" value="${Math.round(Number(p.maxVelocity) || 300)}"/></div>
              <div class="field"><label>${esc(s.maxAccelLabel || 'Max Accel (mm/s²)')}</label><input class="input" type="number" step="100" min="1" id="inpCtrlMaxAccel" value="${Math.round(Number(p.maxAccel) || 3000)}"/></div>
            </div>
            <div class="row">
              <div class="field"><label>${esc(s.scvLabel || 'Square Corner Vel (mm/s)')}</label><input class="input" type="number" step="0.5" min="0.1" id="inpCtrlScv" value="${(Number(p.squareCornerVelocity) || 5).toFixed(1)}"/></div>
              ${p.minCruiseRatio != null
                ? `<div class="field"><label>Min Cruise Ratio</label><input class="input" type="number" step="0.05" min="0" max="0.99" id="inpCtrlCruise" value="${Number(p.minCruiseRatio).toFixed(2)}"/></div>`
                : `<div class="field"><label>Max Accel To Decel</label><input class="input" type="number" step="100" min="1" id="inpCtrlDecel" value="${Math.round(Number(p.maxAccelToDecel) || 1500)}"/></div>`
              }
            </div>
            <div class="row" style="justify-content:flex-end">
              <button type="button" class="btn btn-tonal btn-sm" id="btnCtrlApplyLimits">${esc(s.applyLimitsBtn || 'Aplikovat limity (M204/SET_VEL)')}</button>
            </div>
            <div class="row" style="border-top:1px solid var(--border);padding-top:10px">
              <div class="field"><label>Pressure Advance</label><input class="input" type="number" step="0.005" min="0" id="inpCtrlPa" value="${(Number(p.pressureAdvance) || 0).toFixed(3)}"/></div>
              <div class="field"><label>Smooth Time (s)</label><input class="input" type="number" step="0.005" min="0.005" id="inpCtrlPaSmooth" value="${(Number(p.smoothTime) || 0.04).toFixed(3)}"/></div>
              <button type="button" class="btn btn-tonal btn-sm" id="btnCtrlApplyPa" style="align-self:flex-end">${esc(s.set || 'Nastavit')} PA</button>
            </div>
            ${p.hasFirmwareRetraction ? `
              <div class="row" style="border-top:1px solid var(--border);padding-top:10px">
                <div class="field"><label>Retract (mm)</label><input class="input" type="number" step="0.1" min="0" id="inpCtrlRetLen" value="${(Number(p.retractLength) || 0).toFixed(2)}"/></div>
                <div class="field"><label>Retract Speed</label><input class="input" type="number" step="5" min="1" id="inpCtrlRetSpd" value="${Math.round(Number(p.retractSpeed) || 20)}"/></div>
                <div class="field"><label>Unretract Extra</label><input class="input" type="number" step="0.05" min="0" id="inpCtrlUnretExtra" value="${(Number(p.unretractExtraLength) || 0).toFixed(2)}"/></div>
                <div class="field"><label>Unretract Speed</label><input class="input" type="number" step="5" min="1" id="inpCtrlUnretSpd" value="${Math.round(Number(p.unretractSpeed) || 10)}"/></div>
                <button type="button" class="btn btn-tonal btn-sm" id="btnCtrlApplyRet" style="align-self:flex-end">${esc(s.set || 'Nastavit')} FW Retract</button>
              </div>
            ` : ''}
          </div>

          ${((p.fans && p.fans.length > 0) || (p.lights && p.lights.length > 0)) ? `
            <div class="card col-stack">
              <div class="card-header"><h3 class="card-title">${esc(s.fansAndLightsTitle || 'Ventilátory & Osvětlení')}</h3></div>
              ${(p.fans || []).map(f => {
                const pctVal = Math.round((Number(f.speed) || 0) * 100);
                return `
                  <div>
                    <div class="row-between">
                      <span style="font-size:13px;font-weight:600">${esc(f.label || f.objectName)}</span>
                      <span class="subtext"><strong data-ctrl-fan-val="${esc(f.objectName)}">${pctVal}%</strong>${f.rpm != null ? ` • ${f.rpm} RPM` : ''}</span>
                    </div>
                    ${f.controllable ? `<div class="slider-row"><input type="range" min="0" max="100" value="${pctVal}" data-ctrl-fan="${esc(f.objectName)}"/></div>` : `<div class="progress-track" style="margin-top:6px"><div class="progress-fill" style="width:${pctVal}%"></div></div>`}
                  </div>
                `;
              }).join('')}
              ${(p.lights || []).map(l => {
                const lPct = Math.round((Number(l.brightness) || 0) * 100);
                return `
                  <div class="col-stack" style="gap:4px">
                    <div class="row-between">
                      <span style="font-size:13px;font-weight:600">${esc(l.label || l.objectName)}</span>
                      <span class="subtext"><strong data-ctrl-light-val="${esc(l.objectName)}">${lPct}%</strong></span>
                    </div>
                    <div class="row">
                      <input type="range" min="0" max="100" value="${lPct}" data-ctrl-light="${esc(l.objectName)}" style="flex:1;accent-color:var(--primary)"/>
                      <button class="btn btn-sm" data-ctrl-light-toggle="${esc(l.objectName)}" data-cur="${l.brightness}">${l.brightness > 0.05 ? 'Off' : 'On'}</button>
                    </div>
                  </div>
                `;
              }).join('')}
            </div>
          ` : ''}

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
            const extraGhs = ghs.filter(g => !g.isDryer && (!pb.detected || (g.objectName !== pb.heaterObjectName && !g.isBreath)));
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
    document.getElementById('btnCtrlMotorsOff')?.addEventListener('click', () => sendCmd('motors_off'));
    document.getElementById('btnCtrlCooldown')?.addEventListener('click', () => sendCmd('cooldown'));
    main.querySelectorAll('[data-ctrl-preheat]').forEach(b => {
      b.onclick = () => {
        if (b.dataset.ctrlPreheat === 'pla') sendCmd('preheat', { nozzle: 210, bed: 60 });
        if (b.dataset.ctrlPreheat === 'petg') sendCmd('preheat', { nozzle: 240, bed: 80 });
        if (b.dataset.ctrlPreheat === 'abs') sendCmd('preheat', { nozzle: 260, bed: 100 });
        if (b.dataset.ctrlPreheat === 'tpu') sendCmd('preheat', { nozzle: 225, bed: 50 });
      };
    });
    main.querySelectorAll('[data-ctrl-z]').forEach(b => { b.onclick = () => sendCmd('z_offset', { delta: Number(b.dataset.ctrlZ) }); });
    const rngCtrlSpd = document.getElementById('rngCtrlSpeed');
    if (rngCtrlSpd) {
      rngCtrlSpd.oninput = () => { const el = document.getElementById('ctrlSpeedVal'); if (el) el.textContent = `${rngCtrlSpd.value}%`; };
      rngCtrlSpd.onchange = () => sendCmd('speed_factor', { percent: Number(rngCtrlSpd.value) });
    }
    const rngCtrlFlw = document.getElementById('rngCtrlFlow');
    if (rngCtrlFlw) {
      rngCtrlFlw.oninput = () => { const el = document.getElementById('ctrlFlowVal'); if (el) el.textContent = `${rngCtrlFlw.value}%`; };
      rngCtrlFlw.onchange = () => sendCmd('extrude_factor', { percent: Number(rngCtrlFlw.value) });
    }
    document.getElementById('btnCtrlResetSpeed')?.addEventListener('click', () => sendCmd('speed_factor', { percent: 100 }));
    document.getElementById('btnCtrlResetFlow')?.addEventListener('click', () => sendCmd('extrude_factor', { percent: 100 }));
    document.getElementById('btnCtrlApplyLimits')?.addEventListener('click', () => {
      const payload = {
        velocity: Number(document.getElementById('inpCtrlMaxVel')?.value || 0),
        accel: Number(document.getElementById('inpCtrlMaxAccel')?.value || 0),
        scv: Number(document.getElementById('inpCtrlScv')?.value || 0)
      };
      const crEl = document.getElementById('inpCtrlCruise');
      const decEl = document.getElementById('inpCtrlDecel');
      if (crEl) payload.minCruiseRatio = Number(crEl.value);
      if (decEl) payload.accelToDecel = Number(decEl.value);
      sendCmd('velocity_limit', payload);
    });
    document.getElementById('btnCtrlApplyPa')?.addEventListener('click', () => {
      sendCmd('pressure_advance', {
        advance: Number(document.getElementById('inpCtrlPa')?.value || 0),
        smoothTime: Number(document.getElementById('inpCtrlPaSmooth')?.value || 0.04)
      });
    });
    document.getElementById('btnCtrlApplyRet')?.addEventListener('click', () => {
      sendCmd('retraction', {
        retractLength: Number(document.getElementById('inpCtrlRetLen')?.value || 0),
        retractSpeed: Number(document.getElementById('inpCtrlRetSpd')?.value || 20),
        unretractExtra: Number(document.getElementById('inpCtrlUnretExtra')?.value || 0),
        unretractSpeed: Number(document.getElementById('inpCtrlUnretSpd')?.value || 10)
      });
    });
    main.querySelectorAll('[data-ctrl-fan]').forEach(inp => {
      inp.oninput = () => {
        const lbl = main.querySelector(`[data-ctrl-fan-val="${CSS.escape(inp.dataset.ctrlFan)}"]`);
        if (lbl) lbl.textContent = `${inp.value}%`;
      };
      inp.onchange = () => sendCmd('fan', { objectName: inp.dataset.ctrlFan, speed: Number(inp.value) / 100 });
    });
    main.querySelectorAll('[data-ctrl-light]').forEach(inp => {
      inp.oninput = () => {
        const lbl = main.querySelector(`[data-ctrl-light-val="${CSS.escape(inp.dataset.ctrlLight)}"]`);
        if (lbl) lbl.textContent = `${inp.value}%`;
      };
      inp.onchange = () => sendCmd('light', { objectName: inp.dataset.ctrlLight, brightness: Number(inp.value) / 100 });
    });
    main.querySelectorAll('[data-ctrl-light-toggle]').forEach(btn => {
      btn.onclick = () => sendCmd('light', { objectName: btn.dataset.ctrlLightToggle, brightness: Number(btn.dataset.cur) > 0.05 ? 0 : 1 });
    });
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

  function formatChannelStateInfo(s, chState) {
    const low = String(chState || '').trim().toLowerCase();
    switch (low) {
      case 'load_finish':
        return { label: s.channelStateLoadFinish || 'Zavedeno', cls: 'is-ok' };
      case 'preload_finish':
        return { label: s.channelStatePreloadFinish || 'Přednabito', cls: 'is-ok' };
      case 'wait_insert':
        return { label: s.channelStateWaitInsert || 'Čeká na vložení', cls: '' };
      case 'unload_doing':
        return { label: s.channelStateUnloadDoing || 'Vysouvání — vytáhněte ručně', cls: 'is-warn' };
      default:
        return { label: String(chState || '').trim(), cls: '' };
    }
  }

  function formatToolSourceBadge(s, tool) {
    if (!tool) return '';
    if (tool.aceIndex != null && tool.aceSlot != null && !tool.feeder && !tool.manual) {
      const lbl = (s.aceSourceLabel || 'ACE #{unit} #{slot}')
        .replace('{unit}', String(tool.aceIndex + 1))
        .replace('{slot}', String(tool.aceSlot + 1));
      return `<span class="spool-source-pill is-ace">${esc(lbl)}</span>`;
    }
    if (tool.feeder) {
      return `<span class="spool-source-pill is-feeder">${esc(s.feederSourceLabel || 'Feeder')}</span>`;
    }
    if (tool.manual) {
      return `<span class="spool-source-pill">${esc(s.manualSourceLabel || 'Ručně')}</span>`;
    }
    return '';
  }

  function renderMultiAceSection(s, p) {
    const units = p.aceUnitStates || [];
    const ma = p.multiAce || {};
    if (!units.length && !(p.aceUnits && p.aceUnits.length) && !ma.detected) return '';
    appState.aceDryerDrafts = appState.aceDryerDrafts || {};
    appState.aceAutoDryDrafts = appState.aceAutoDryDrafts || {};
    appState.aceDryerOpen = appState.aceDryerOpen || {};

    const activeHeadHtml = (ma.currentIndex !== null && ma.currentIndex !== undefined)
      ? `<span class="spool-state-pill is-ok">${esc(s.aceActiveHeadLabel || 'Aktivní v hlavě')}: T${ma.currentIndex} (ACE #${Math.floor(ma.currentIndex / 4) + 1} #${(ma.currentIndex % 4) + 1})</span>`
      : '';

    const orchChips = [];
    if (ma.mode) orchChips.push(`<span class="spool-state-pill">Mode: ${esc(ma.mode)}</span>`);
    if (ma.headSource) {
      const mPart = (!String(ma.headSource).includes('→') && ma.headManual !== null && ma.headManual !== undefined) ? ` (#${ma.headManual})` : '';
      orchChips.push(`<span class="spool-state-pill">Head: ${esc(ma.headSource)}${esc(mPart)}</span>`);
    }
    if (ma.swapInProgress) {
      orchChips.push(`<span class="spool-state-pill is-warn">${esc(s.aceSwapInProgress || 'Probíhá výměna')}${ma.swapPhase ? `: ${esc(ma.swapPhase)}` : ''}</span>`);
    } else if (ma.lastSwapResult) {
      orchChips.push(`<span class="spool-state-pill">${esc(ma.lastSwapResult)}</span>`);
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
        const hasDryer = unit.hasDryer !== false;
        const hasHumidity = !!(unit.hasHumidity && unit.humidity !== null && unit.humidity !== undefined);

        const draft = appState.aceDryerDrafts[unit.index] || {};
        const dTemp = draft.temp !== undefined ? draft.temp : (unit.dryerTargetTemp > 0 ? unit.dryerTargetTemp : 50);
        const dDur = draft.dur !== undefined ? draft.dur : (unit.dryerDurationMin > 0 ? unit.dryerDurationMin : 240);

        const adDraft = appState.aceAutoDryDrafts[unit.index] || {};
        const adEnabled = adDraft.enabled !== undefined ? !!adDraft.enabled : !!unit.autoDryEnabled;
        const adRhStart = adDraft.rhStart !== undefined ? adDraft.rhStart : (unit.autoDryRhStart ?? 45);
        const adRhEnd = adDraft.rhEnd !== undefined ? adDraft.rhEnd : (unit.autoDryRhEnd ?? 35);
        const adTemp = adDraft.temp !== undefined ? adDraft.temp : (unit.autoDryTemp ?? 50);
        const adAddTime = adDraft.addTime !== undefined ? adDraft.addTime : (unit.autoDryAddTime ?? 60);

        const dryerUserOpen = appState.aceDryerOpen[unit.index];
        const dryerExpanded = dryerUserOpen !== undefined ? !!dryerUserOpen : (dryerRunning || !!unit.autoDryRunning);
        const dryerSummaryText = dryerRunning
          ? `${s.dryingLabel || 'Sušení'}: ${unit.dryerTargetTemp}°C • ${formatAceRemainSec(unit.dryerRemainSec)}`
          : unit.autoDryRunning
            ? (s.aceAutoDryRunning || 'Auto-sušení aktivní')
            : adEnabled
              ? `Auto-RH ${adRhStart}%→${adRhEnd}%`
              : (unit.dryerStatus || '');

        const ejectLocks = new Set(Array.isArray(ma.ejectLockSlots) ? ma.ejectLockSlots : []);
        const slotsHtml = slots.map(slot => {
          const globalIdx = unit.index * 4 + slot.index;
          const slotLow = String(slot.status || '').toLowerCase();
          const isLoaded = slotLow === 'loaded' || ma.currentIndex === globalIdx;
          const isReady = slotLow === 'ready';
          const isAssist = ma.activeFeedAssistSlot === globalIdx;
          const isLocked = ejectLocks.has(`${unit.index}:${slot.index}`);
          const statusLabel = isLoaded
            ? (s.aceLoadedSlot || 'V hlavě')
            : isReady
              ? (s.aceReadySlot || 'Připraven')
              : (!slotLow || slotLow === 'empty')
                ? (s.aceEmptySlot || 'Prázdný')
                : slot.status;
          const pillCls = isLoaded ? 'is-ok' : isReady ? 'is-ok' : '';
          const dotColor = slot.colorCss || '#64748b';
          const details = [slot.subType, slot.brand, slot.source].filter(Boolean).join(' • ');
          const subLine = `ACE #${unit.index + 1} #${slot.index + 1}${details ? ` • ${details}` : ''}`;

          return `
            <div class="spool-card head-card ace-slot-card ${isLoaded ? 'active-spool active-head' : ''}">
              <div class="row-between">
                <div class="row" data-edit-ace-slot="${unit.index}:${slot.index}" style="flex:1;min-width:0;gap:10px;cursor:pointer">
                  <span class="head-color-dot" style="background:${esc(dotColor)}"></span>
                  <div style="min-width:0">
                    <div style="font-weight:700;font-size:15px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${isLocked ? '🔒 ' : ''}#${slot.index + 1} • ${esc(slot.material || s.aceEmptySlot || 'Prázdný')}</div>
                    <div class="subtext" style="white-space:nowrap;overflow:hidden;text-overflow:ellipsis">${esc(subLine)}</div>
                  </div>
                </div>
                <div class="row" style="gap:6px;flex-shrink:0">
                  <span class="spool-state-pill ${pillCls}">${esc(statusLabel)}</span>
                  <button class="btn btn-sm" data-edit-ace-slot="${unit.index}:${slot.index}" title="${esc(s.edit || 'Upravit')}">✎</button>
                </div>
              </div>
              <div class="row ace-slot-actions">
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

        const autoDryHtml = (unit.hasHumidity || unit.autoDryEnabled || ma.detected) ? `
          <div class="autodry-box">
            <div class="row-between">
              <label class="switch" style="margin:0">
                <input type="checkbox" data-ace-autodry-en="${unit.index}" ${adEnabled ? 'checked' : ''}/>
                <span style="font-weight:600;font-size:12px">${esc(s.aceAutoDryTitle || 'Auto-sušení (RH)')}</span>
              </label>
              ${unit.autoDryRunning ? `<span class="spool-state-pill is-warn">${esc(s.aceAutoDryRunning || 'Auto-sušení aktivní')}</span>` : ''}
            </div>
            <div class="row" style="flex-wrap:wrap;gap:6px;align-items:flex-end">
              <label class="field" style="width:82px">
                <span class="subtext">${esc(s.aceAutoDryRhStart || 'Start RH (%)')}</span>
                <input type="number" class="input" data-ace-autodry-start="${unit.index}" value="${esc(String(adRhStart))}" min="5" max="95" />
              </label>
              <label class="field" style="width:82px">
                <span class="subtext">${esc(s.aceAutoDryRhEnd || 'Cíl RH (%)')}</span>
                <input type="number" class="input" data-ace-autodry-end="${unit.index}" value="${esc(String(adRhEnd))}" min="1" max="94" />
              </label>
              <label class="field" style="width:82px">
                <span class="subtext">${esc(s.aceAutoDryTemp || 'Teplota (°C)')}</span>
                <input type="number" class="input" data-ace-autodry-temp="${unit.index}" value="${esc(String(adTemp))}" min="35" max="80" />
              </label>
              <label class="field" style="width:82px">
                <span class="subtext">${esc(s.aceAutoDryAddTime || 'Navíc (min)')}</span>
                <input type="number" class="input" data-ace-autodry-add="${unit.index}" value="${esc(String(adAddTime))}" min="0" max="600" />
              </label>
              <button class="btn btn-sm btn-tonal" data-ace-autodry-save="${unit.index}">${esc(s.aceAutoDryApply || 'Uložit auto-sušení')}</button>
            </div>
          </div>
        ` : '';

        const dryerBlockHtml = hasDryer ? `
          <div class="ace-dryer-panel">
            <button type="button" class="ace-dryer-toggle" data-ace-dryer-toggle="${unit.index}" aria-expanded="${dryerExpanded ? 'true' : 'false'}">
              <div class="row" style="gap:8px;min-width:0">
                <span style="font-weight:700;font-size:13px">${esc(s.aceDryerTitle || 'Sušička filamentu')}</span>
                ${dryerSummaryText ? `<span class="spool-state-pill ${dryerRunning || unit.autoDryRunning ? 'is-ok' : ''}">${esc(dryerSummaryText)}</span>` : ''}
              </div>
              <span class="subtext" style="font-weight:700">${dryerExpanded ? '▾' : '▸'}</span>
            </button>
            ${dryerExpanded ? `
              <div class="ace-dryer-body col-stack" style="gap:8px">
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
                ${autoDryHtml}
              </div>
            ` : ''}
          </div>
        ` : '';

        return `
          <div class="card col-stack ace-unit-card">
            <div class="row-between">
              <div class="row" style="flex-wrap:wrap;gap:6px">
                <span style="font-weight:700;font-size:15px">${esc(unit.label)}</span>
                ${unit.protocol ? `<span class="spool-state-pill">${esc(unit.protocol)}</span>` : ''}
                ${unit.status ? `<span class="spool-state-pill">${esc(unit.status)}</span>` : ''}
                ${actionBusy ? `<span class="spool-state-pill is-warn">${esc(unit.action)}</span>` : ''}
                ${unit.enableRfid ? `<span class="spool-state-pill is-ace">RFID</span>` : ''}
              </div>
              <div class="row" style="gap:8px">
                ${unit.temp !== null && unit.temp !== undefined ? `<span class="spool-state-pill">${Number(unit.temp).toFixed(1)}°C</span>` : ''}
                ${hasHumidity ? `<span class="spool-state-pill is-ace">${Math.round(Number(unit.humidity))}% RH</span>` : ''}
                ${actionBusy ? `<button class="btn btn-danger btn-sm" data-ace-stop="${unit.index}">${esc(s.aceStopBtn || 'Stop')}</button>` : ''}
              </div>
            </div>

            <div class="filament-grid ace-slot-grid">
              ${slotsHtml}
            </div>

            ${dryerBlockHtml}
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
      <div class="col-stack">
        <div class="card">
          <div class="row-between">
            <div class="row" style="gap:8px;flex-wrap:wrap">
              <h3 class="card-title">${esc(s.multiAceTitle || 'Multi-ACE / Anycubic ACE Pro')}</h3>
              <button class="btn btn-sm" id="btnRefreshAce" type="button" title="${esc(s.aceRefreshBtn || 'Obnovit stav ACE')}">↻</button>
              <button class="btn btn-sm" id="btnMultiAceSettings" type="button" title="${esc(s.aceSettingsBtn || 'Nastavení multiACE')}">⚙</button>
            </div>
            ${activeHeadHtml}
          </div>
          ${orchChips.length ? `<div class="row" style="flex-wrap:wrap;gap:6px;margin-top:8px">${orchChips.join('')}</div>` : ''}
          ${changeToolHtml ? `<div style="margin-top:8px">${changeToolHtml}</div>` : ''}
        </div>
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
            <button class="btn btn-sm" id="btnRefreshHeadsAce" type="button" title="${esc(s.aceRefreshBtn || 'Obnovit stav ACE')}">↻</button>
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
            const sourcePill = formatToolSourceBadge(s, tool);
            const chInfo = formatChannelStateInfo(s, tool.channelState);
            const isUnloadDoing = String(tool.channelState || '').trim().toLowerCase() === 'unload_doing';
            return `
              <div class="spool-card head-card ${isActive ? 'active-spool active-head' : ''}" data-slot-card="${slotIdx}">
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
                ${(sourcePill || chInfo.label || tool.channelError) ? `
                  <div class="row" style="flex-wrap:wrap;gap:6px">
                    ${sourcePill}
                    ${chInfo.label ? `<span class="spool-state-pill ${chInfo.cls}">${esc(chInfo.label)}</span>` : ''}
                    ${tool.channelError ? `<span class="spool-state-pill is-danger">${esc(tool.channelError)}</span>` : ''}
                  </div>
                ` : ''}
                ${isUnloadDoing ? `<div class="unload-doing-banner">⚠ ${esc(s.unloadDoingHint || 'Vysuňte filament ručně z tiskové hlavy!')}</div>` : ''}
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
    const doRefreshAce = async () => {
      try {
        const res = await apiJson('/api/printer/refresh-ace', { method: 'POST', body: '{}' });
        if (res?.printer) {
          appState.printer = res.printer;
          renderHeadsTab();
        }
      } catch (e) { toast(s.multiAceTitle || 'ACE', e.message, 'error'); }
    };
    document.getElementById('btnRefreshAce')?.addEventListener('click', doRefreshAce);
    document.getElementById('btnMultiAceSettings')?.addEventListener('click', openMultiAceSettingsModal);
    document.getElementById('btnRefreshHeadsAce')?.addEventListener('click', doRefreshAce);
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
    main.querySelectorAll('[data-edit-ace-slot]').forEach(el => {
      el.onclick = () => {
        const [u, sl] = String(el.dataset.editAceSlot).split(':').map(Number);
        openEditAceSlotModal(u, sl);
      };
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
    main.querySelectorAll('[data-ace-dryer-toggle]').forEach(el => {
      el.onclick = () => {
        const unit = Number(el.dataset.aceDryerToggle);
        appState.aceDryerOpen = appState.aceDryerOpen || {};
        const curOpen = el.getAttribute('aria-expanded') === 'true';
        appState.aceDryerOpen[unit] = !curOpen;
        renderHeadsTab();
      };
    });

    const readAutoDryVals = (unit) => {
      const enable = !!main.querySelector(`[data-ace-autodry-en="${unit}"]`)?.checked;
      const rhStart = parseInt(main.querySelector(`[data-ace-autodry-start="${unit}"]`)?.value || '45', 10) || 45;
      const rhEnd = parseInt(main.querySelector(`[data-ace-autodry-end="${unit}"]`)?.value || '35', 10) || 35;
      const temp = parseInt(main.querySelector(`[data-ace-autodry-temp="${unit}"]`)?.value || '50', 10) || 50;
      const addTime = parseInt(main.querySelector(`[data-ace-autodry-add="${unit}"]`)?.value || '60', 10) || 60;
      appState.aceAutoDryDrafts[unit] = { enabled: enable, rhStart, rhEnd, temp, addTime };
      return { unit, enable, rhStart, rhEnd, temp, addTime };
    };
    main.querySelectorAll('[data-ace-autodry-start], [data-ace-autodry-end], [data-ace-autodry-temp], [data-ace-autodry-add]').forEach(inp => {
      inp.oninput = () => {
        const unit = Number(inp.dataset.aceAutodryStart ?? inp.dataset.aceAutodryEnd ?? inp.dataset.aceAutodryTemp ?? inp.dataset.aceAutodryAdd);
        readAutoDryVals(unit);
      };
    });
    main.querySelectorAll('[data-ace-autodry-en]').forEach(chk => {
      chk.onchange = () => {
        const unit = Number(chk.dataset.aceAutodryEn);
        sendCmd('ace_set_auto_dry', readAutoDryVals(unit));
      };
    });
    main.querySelectorAll('[data-ace-autodry-save]').forEach(b => {
      b.onclick = () => {
        const unit = Number(b.dataset.aceAutodrySave);
        sendCmd('ace_set_auto_dry', readAutoDryVals(unit));
      };
    });
  }

  async function ensureMultiAceMaterials() {
    if (appState.multiAceMaterialsLoaded) return appState.multiAceMaterials || { materials: [], db: {} };
    try {
      const res = await apiJson('/api/multiace/materials');
      appState.multiAceMaterials = res || { materials: [], db: {} };
      appState.multiAceMaterialsLoaded = true;
    } catch {
      const mats = appState.printer?.multiAce?.availableMaterials || [];
      appState.multiAceMaterials = { materials: mats, db: {} };
    }
    return appState.multiAceMaterials;
  }

  function normalizeHexColor(val, fallback = '#3B82F6') {
    const raw = String(val || '').trim().replace(/^#/, '');
    if (/^[0-9a-fA-F]{6}$/.test(raw)) return `#${raw.toUpperCase()}`;
    if (/^[0-9a-fA-F]{8}$/.test(raw)) return `#${raw.slice(0, 6).toUpperCase()}`;
    return fallback;
  }

  function openEditAceSlotModal(unitIdx, slotIdx) {
    const s = S();
    const p = appState.printer || {};
    const ma = p.multiAce || {};
    const unit = (p.aceUnitStates || []).find(u => u.index === unitIdx) || p.aceUnitStates?.[unitIdx];
    const slot = (unit?.slots || []).find(sl => sl.index === slotIdx) || { index: slotIdx, material: 'PLA', subType: '', brand: '', colorCss: '#3B82F6' };
    const ejectLocks = new Set(Array.isArray(ma.ejectLockSlots) ? ma.ejectLockSlots : []);

    let selectedMat = (slot.material || 'PLA').trim() || 'PLA';
    let selectedBrand = (slot.brand || '').trim();
    let selectedSubType = (slot.subType || '').trim();
    let selectedColor = normalizeHexColor(slot.colorCss, FILAMENT_PALETTE[slotIdx % FILAMENT_PALETTE.length]);
    let isLocked = ejectLocks.has(`${unitIdx}:${slotIdx}`);

    const isLightHex = (hex) => {
      const clean = String(hex || '').replace('#', '');
      if (clean.length < 6) return false;
      const r = parseInt(clean.slice(0, 2), 16) || 0;
      const g = parseInt(clean.slice(2, 4), 16) || 0;
      const b = parseInt(clean.slice(4, 6), 16) || 0;
      return (r * 299 + g * 587 + b * 114) / 1000 > 160;
    };

    const renderBody = () => {
      const apiMats = (appState.multiAceMaterials?.materials || ma.availableMaterials || []);
      const matSet = [];
      const seenMat = new Set();
      [...MATERIAL_PRESETS.map(m => m[0]), ...apiMats, selectedMat].forEach(m => {
        const clean = String(m || '').trim();
        if (clean && !seenMat.has(clean.toUpperCase())) {
          seenMat.add(clean.toUpperCase());
          matSet.push(clean);
        }
      });
      const paletteList = FILAMENT_PALETTE.some(h => h.toUpperCase() === selectedColor.toUpperCase())
        ? FILAMENT_PALETTE
        : [selectedColor, ...FILAMENT_PALETTE];

      openModal(`
        <div class="card-header">
          <div>
            <h3 class="card-title">${esc(s.aceEditSlotTitle || 'Upravit slot ACE')} • ACE #${unitIdx + 1} #${slotIdx + 1}</h3>
            <div class="subtext">${esc(s.aceSlotOverrideHint || '')}</div>
          </div>
          <button class="btn btn-sm" id="mClose">✕</button>
        </div>
        <div class="col-stack">
          <div>
            <div class="subtext" style="margin-bottom:6px">${esc(s.material || 'Materiál')}</div>
            <div class="row" style="flex-wrap:wrap;gap:6px">
              ${matSet.map(mat => `
                <button type="button" class="chip ${selectedMat.toUpperCase() === mat.toUpperCase() ? 'active' : ''}" data-ace-mat="${esc(mat)}">${esc(mat)}</button>
              `).join('')}
            </div>
          </div>
          <div class="row" style="flex-wrap:wrap;gap:8px">
            <label class="field" style="flex:1;min-width:130px">
              <span class="subtext">${esc(s.aceCustomMaterialLabel || 'Vlastní materiál')}</span>
              <input type="text" class="input" id="mAceMatInput" value="${esc(selectedMat)}" placeholder="PLA" />
            </label>
            <label class="field" style="flex:1;min-width:130px">
              <span class="subtext">${esc(s.aceBrandLabel || 'Výrobce / značka')}</span>
              <input type="text" class="input" id="mAceBrandInput" value="${esc(selectedBrand)}" placeholder="Generic" />
            </label>
            <label class="field" style="flex:1;min-width:130px">
              <span class="subtext">${esc(s.aceSubTypeLabel || 'Podtyp (Basic, Matte...)')}</span>
              <input type="text" class="input" id="mAceSubInput" value="${esc(selectedSubType)}" placeholder="Basic" />
            </label>
          </div>
          <div>
            <div class="subtext" style="margin-bottom:6px">${esc(s.color || 'Barva')}</div>
            <div class="row" style="flex-wrap:wrap;gap:6px;align-items:center">
              ${paletteList.map(hex => {
                const isSel = selectedColor.toUpperCase() === hex.toUpperCase();
                return `<button type="button" class="swatch ${isSel ? 'selected' : ''}" style="background:${esc(hex)};color:${isLightHex(hex) ? '#111' : '#fff'}" data-ace-col="${esc(hex)}">${isSel ? '✓' : ''}</button>`;
              }).join('')}
              <input type="color" id="mAceColorPicker" value="${esc(selectedColor)}" style="width:38px;height:34px;border:1px solid var(--border);border-radius:8px;background:none;cursor:pointer;padding:2px" />
              <input type="text" class="input" id="mAceHexInput" value="${esc(selectedColor)}" style="width:96px;font-family:monospace" maxlength="7" />
            </div>
          </div>
          <label class="switch" style="margin:2px 0">
            <input type="checkbox" id="mAceLockChk" ${isLocked ? 'checked' : ''}/>
            <span>🔒 ${esc(s.aceEjectLock || 'Zámek vysunutí (Eject Lock)')}</span>
          </label>
          <div class="row-between" style="flex-wrap:wrap;gap:8px">
            ${!isSnapmakerCloudActive() ? `<button type="button" class="btn btn-danger-soft" id="mAceClearOverride">${esc(s.aceClearOverride || 'Zrušit přepis')}</button>` : '<span></span>'}
            <div class="row">
              <button type="button" class="btn" id="mCancel">${esc(s.cancel || 'Zrušit')}</button>
              ${!isSnapmakerCloudActive() ? `<button type="button" class="btn btn-primary" id="mSave">${esc(s.save)}</button>` : ''}
            </div>
          </div>
        </div>
      `);

      document.getElementById('mClose').onclick = closeModal;
      document.getElementById('mCancel').onclick = closeModal;
      document.querySelectorAll('[data-ace-mat]').forEach(b => {
        b.onclick = () => {
          selectedMat = b.dataset.aceMat;
          renderBody();
        };
      });
      document.getElementById('mAceMatInput').oninput = (e) => { selectedMat = e.target.value; };
      document.getElementById('mAceBrandInput').oninput = (e) => { selectedBrand = e.target.value; };
      document.getElementById('mAceSubInput').oninput = (e) => { selectedSubType = e.target.value; };
      document.querySelectorAll('[data-ace-col]').forEach(b => {
        b.onclick = () => {
          selectedColor = normalizeHexColor(b.dataset.aceCol, selectedColor);
          renderBody();
        };
      });
      document.getElementById('mAceColorPicker').oninput = (e) => {
        selectedColor = normalizeHexColor(e.target.value, selectedColor);
        const hx = document.getElementById('mAceHexInput');
        if (hx) hx.value = selectedColor;
      };
      document.getElementById('mAceHexInput').oninput = (e) => {
        const v = String(e.target.value || '').trim();
        if (/^#?[0-9a-fA-F]{6}$/.test(v)) {
          selectedColor = normalizeHexColor(v, selectedColor);
          const pk = document.getElementById('mAceColorPicker');
          if (pk) pk.value = selectedColor;
        }
      };
      document.getElementById('mAceLockChk').onchange = async (e) => {
        isLocked = !!e.target.checked;
        try {
          const res = await apiJson('/api/multiace/settings', {
            method: 'POST',
            body: JSON.stringify({ action: 'eject_lock', unit: unitIdx, slot: slotIdx, lock: isLocked })
          });
          if (res?.printer) appState.printer = res.printer;
        } catch (err) {
          toast(s.aceEjectLock || 'Eject Lock', err.message, 'error');
        }
      };
      document.getElementById('mAceClearOverride')?.addEventListener('click', async () => {
        try {
          const res = await apiJson(`/api/multiace/slot-override/${unitIdx}/${slotIdx}`, { method: 'DELETE' });
          if (res?.printer) appState.printer = res.printer;
          closeModal();
          renderHeadsTab();
        } catch (err) {
          toast(s.aceClearOverride || 'Override', err.message, 'error');
        }
      });
      document.getElementById('mSave')?.addEventListener('click', async () => {
        const cleanHex = normalizeHexColor(document.getElementById('mAceHexInput')?.value || selectedColor, selectedColor);
        try {
          const res = await apiJson('/api/multiace/slot-override', {
            method: 'POST',
            body: JSON.stringify({
              unit: unitIdx,
              slot: slotIdx,
              material: (selectedMat || 'PLA').trim() || 'PLA',
              brand: (selectedBrand || '').trim() || 'Generic',
              subType: (selectedSubType || '').trim() || 'Basic',
              colorCss: cleanHex
            })
          });
          if (res?.printer) appState.printer = res.printer;
          closeModal();
          renderHeadsTab();
        } catch (err) {
          toast(s.saveError || 'Save error', err.message, 'error');
        }
      });
    };

    renderBody();
    ensureMultiAceMaterials().then(() => {
      if (document.getElementById('mAceMatInput')) renderBody();
    });
  }

  function openMultiAceSettingsModal() {
    const s = S();
    const renderBody = () => {
      const p = appState.printer || {};
      const ma = p.multiAce || {};
      const units = p.aceUnitStates || [];
      const unitCount = Math.max(1, units.length || (p.aceUnits?.length || 1));
      const toolheads = (p.toolheads && p.toolheads.length > 0)
        ? p.toolheads
        : [0, 1, 2, 3].map(i => ({ index: i, label: `T${i}` }));

      const currentMode = String(ma.mode || 'multi').toLowerCase();
      const headAceMap = ma.headAceMap || {};
      const headFeederMap = ma.headFeederMap || {};
      const headManualSet = new Set(Array.isArray(ma.headManualList) ? ma.headManualList : []);

      const applySetting = async (payload, closeAfter = false) => {
        try {
          const res = await apiJson('/api/multiace/settings', {
            method: 'POST',
            body: JSON.stringify(payload)
          });
          if (res?.printer) appState.printer = res.printer;
          toast(s.aceSettingsTitle || 'multiACE', s.aceSavedMsg || 'Saved');
          if (closeAfter) closeModal();
          else renderBody();
          if (appState.tab === 'heads') renderHeadsTab();
        } catch (err) {
          toast(s.aceSettingsTitle || 'multiACE', err.message, 'error');
        }
      };

      const modesList = [
        ['normal', s.aceModeNormal || 'Normal'],
        ['single', s.aceModeSingle || 'Single'],
        ['head', s.aceModeHead || 'Head'],
        ['multi', s.aceModeMulti || 'Multi']
      ];
      const togglesList = [
        ['airprint_detection', !!ma.airprintDetection, s.aceToggleAirprint || 'Airprint detection'],
        ['quad_replenish', !!ma.quadReplenish, s.aceToggleQuadReplenish || 'Quad Replenish'],
        ['quad_first', !!ma.quadFirst, s.aceToggleQuadFirst || 'Quad First'],
        ['pa_sync', !!ma.paSync, s.aceTogglePaSync || 'PA Sync'],
        ['pickup_cleaning', !!ma.pickupCleaning, s.aceTogglePickupCleaning || 'Pickup cleaning'],
        ['remember_filament', !!ma.rememberFilament, s.aceToggleRememberFilament || 'Remember filament'],
        ['confirm_commands', !!ma.confirmCommands, s.aceToggleConfirmCommands || 'Confirm commands']
      ];

      openModal(`
        <div class="card-header">
          <h3 class="card-title">⚙ ${esc(s.aceSettingsTitle || 'Nastavení multiACE')}</h3>
          <button class="btn btn-sm" id="mClose">✕</button>
        </div>
        <div class="col-stack" style="max-height:76vh;overflow:auto;padding-right:4px">
          <div class="card" style="padding:10px;background:var(--surface-2)">
            <div style="font-weight:700;font-size:13px;margin-bottom:6px">${esc(s.aceModeLabel || 'Režim provozu')}</div>
            <div class="row" style="flex-wrap:wrap;gap:6px">
              ${modesList.map(([mKey, mLbl]) => `
                <button type="button" class="chip ${currentMode === mKey ? 'active' : ''}" data-ma-mode="${mKey}">${esc(mLbl)}</button>
              `).join('')}
            </div>
            <div class="subtext" style="margin-top:6px">${esc(s.aceModeRebootHint || '')}</div>
          </div>

          <div class="card" style="padding:10px;background:var(--surface-2)">
            <div style="font-weight:700;font-size:13px;margin-bottom:6px">${esc(s.aceHeadWiringTitle || 'Zapojení hlav (T0–T3)')}</div>
            <div class="col-stack" style="gap:6px">
              ${toolheads.map(th => {
                const hIdx = th.index != null ? th.index : 0;
                const isManual = headManualSet.has(hIdx) || !!th.manual;
                const isFeeder = !isManual && (!!headFeederMap[String(hIdx)] || !!th.feeder);
                const mappedAce = (!isManual && !isFeeder)
                  ? (headAceMap[String(hIdx)] !== undefined ? Number(headAceMap[String(hIdx)]) : (th.aceIndex != null ? Number(th.aceIndex) : -1))
                  : -1;
                const aceBtns = [];
                for (let u = 0; u < unitCount; u++) {
                  aceBtns.push(`<button type="button" class="chip ${mappedAce === u ? 'active' : ''}" data-ma-head-ace="${hIdx}:${u}">ACE #${u + 1}</button>`);
                }
                return `
                  <div class="row-between" style="flex-wrap:wrap;gap:6px;padding:4px 0;border-bottom:1px solid var(--border)">
                    <strong style="min-width:38px">${esc(th.label || `T${hIdx}`)}</strong>
                    <div class="row" style="flex-wrap:wrap;gap:6px">
                      ${aceBtns.join('')}
                      <button type="button" class="chip ${isFeeder ? 'active' : ''}" data-ma-head-feeder="${hIdx}:${isFeeder ? 0 : 1}">${esc(s.feederSourceLabel || 'Feeder')}</button>
                      <button type="button" class="chip ${isManual ? 'active' : ''}" data-ma-head-manual="${hIdx}:${isManual ? 0 : 1}">${esc(s.aceManualHead || 'Ručně')}</button>
                    </div>
                  </div>
                `;
              }).join('')}
            </div>
          </div>

          <div class="card" style="padding:10px;background:var(--surface-2)">
            <div style="font-weight:700;font-size:13px;margin-bottom:6px">${esc(s.aceTogglesTitle || 'Funkce a chování')}</div>
            <div class="col-stack" style="gap:6px">
              ${togglesList.map(([tKey, tVal, tLbl]) => `
                <label class="switch" style="margin:0">
                  <input type="checkbox" data-ma-toggle="${tKey}" ${tVal ? 'checked' : ''}/>
                  <span>${esc(tLbl)}</span>
                </label>
              `).join('')}
            </div>
          </div>

          <div class="card" style="padding:10px;background:var(--surface-2)">
            <div style="font-weight:700;font-size:13px;margin-bottom:6px">${esc(s.acePurgeTitle || 'Čištění při výměně (Purge)')}</div>
            <label class="switch" style="margin:0 0 8px 0">
              <input type="checkbox" id="mMaPurgeMatrix" ${ma.purgeMatrix ? 'checked' : ''}/>
              <span>${esc(s.acePurgeMatrix || 'Purge matice')}</span>
            </label>
            <div class="row" style="flex-wrap:wrap;gap:8px;align-items:flex-end">
              <label class="field" style="width:92px">
                <span class="subtext">${esc(s.acePurgeScale || 'Měřítko (%)')}</span>
                <input type="number" class="input" id="mMaPurgeScale" value="${Number(ma.purgeScale || 100)}" min="25" max="200" />
              </label>
              <label class="field" style="width:92px">
                <span class="subtext">${esc(s.acePurgeFloor || 'Minimum (mm)')}</span>
                <input type="number" class="input" id="mMaPurgeFloor" value="${Number(ma.purgeFloor || 0)}" min="0" max="500" />
              </label>
              <label class="field" style="width:92px">
                <span class="subtext">${esc(s.acePurgeCap || 'Maximum (mm)')}</span>
                <input type="number" class="input" id="mMaPurgeCap" value="${Number(ma.purgeCap || 0)}" min="0" max="1000" />
              </label>
              <button type="button" class="btn btn-primary btn-sm" id="mMaPurgeSave">${esc(s.acePurgeApply || 'Uložit Purge')}</button>
              <button type="button" class="btn btn-sm" id="mMaPurgeDefaults">${esc(s.acePurgeDefaults || 'Výchozí')}</button>
            </div>
          </div>

          <div class="card" style="padding:10px;background:var(--surface-2)">
            <div style="font-weight:700;font-size:13px;margin-bottom:6px">${esc(s.acePreflightCopiesTitle || 'Preflight kopie')}</div>
            <div class="row" style="flex-wrap:wrap;gap:10px;align-items:center">
              <div class="row" style="gap:6px;align-items:center">
                <span class="subtext">${esc(s.acePreflightMaxCopies || 'Max. kopií')}:</span>
                ${[1, 2, 3, 4].map(n => `
                  <button type="button" class="chip ${Number(ma.preflightMaxCopies || 1) === n ? 'active' : ''}" data-ma-copies="${n}">${n}</button>
                `).join('')}
              </div>
              <label class="switch" style="margin:0">
                <input type="checkbox" id="mMaCopiesStrict" ${ma.preflightCopiesStrict ? 'checked' : ''}/>
                <span>${esc(s.acePreflightStrict || 'Striktní kontrola')}</span>
              </label>
            </div>
          </div>

          <div class="row" style="justify-content:flex-end">
            <button type="button" class="btn" id="mCancel">${esc(s.close || 'Zavřít')}</button>
          </div>
        </div>
      `, true);

      document.getElementById('mClose').onclick = closeModal;
      document.getElementById('mCancel').onclick = closeModal;

      document.querySelectorAll('[data-ma-mode]').forEach(b => {
        b.onclick = () => {
          const targetMode = b.dataset.maMode;
          const anyLoaded = (p.toolheads || []).some(t => t.filamentLoaded === true);
          if (anyLoaded && !confirm(s.aceModeLoadedWarn || 'Filament is loaded! Switch mode anyway?')) return;
          applySetting({ action: 'mode', mode: targetMode });
        };
      });
      document.querySelectorAll('[data-ma-head-ace]').forEach(b => {
        b.onclick = () => {
          const [head, ace] = b.dataset.maHeadAce.split(':').map(Number);
          applySetting({ action: 'head_ace', head, ace });
        };
      });
      document.querySelectorAll('[data-ma-head-feeder]').forEach(b => {
        b.onclick = () => {
          const [head, en] = b.dataset.maHeadFeeder.split(':').map(Number);
          applySetting({ action: 'head_feeder', head, enable: en === 1 });
        };
      });
      document.querySelectorAll('[data-ma-head-manual]').forEach(b => {
        b.onclick = () => {
          const [head, en] = b.dataset.maHeadManual.split(':').map(Number);
          applySetting({ action: 'head_manual', head, enable: en === 1 });
        };
      });
      document.querySelectorAll('[data-ma-toggle]').forEach(chk => {
        chk.onchange = () => applySetting({ action: 'toggle', key: chk.dataset.maToggle, enable: !!chk.checked });
      });
      document.getElementById('mMaPurgeSave').onclick = () => {
        applySetting({
          action: 'purge',
          matrix: !!document.getElementById('mMaPurgeMatrix')?.checked,
          scale: parseInt(document.getElementById('mMaPurgeScale')?.value || '100', 10) || 100,
          floor: parseInt(document.getElementById('mMaPurgeFloor')?.value || '0', 10) || 0,
          cap: parseInt(document.getElementById('mMaPurgeCap')?.value || '0', 10) || 0
        });
      };
      document.getElementById('mMaPurgeDefaults').onclick = () => applySetting({ action: 'purge', defaults: true });
      document.querySelectorAll('[data-ma-copies]').forEach(b => {
        b.onclick = () => applySetting({
          action: 'preflight_copies',
          max: Number(b.dataset.maCopies),
          strict: !!document.getElementById('mMaCopiesStrict')?.checked
        });
      });
      document.getElementById('mMaCopiesStrict').onchange = (e) => {
        applySetting({
          action: 'preflight_copies',
          max: Number(ma.preflightMaxCopies || 1),
          strict: !!e.target.checked
        });
      };
    };

    renderBody();
  }

  function openEditFilamentModal(idx) {
    const s = S();
    const p = appState.printer || {};
    const ma = p.multiAce || {};
    const tool = (p.toolheads || []).find(t => t.index === idx) || p.toolheads?.[idx];
    const cur = resolveHeadFilament(tool, idx);
    const aceDriven = !!(tool && tool.aceIndex != null && tool.aceSlot != null && !tool.feeder && !tool.manual && ma.detected);
    const canEditPrinter = aceDriven || cur.editable !== false;
    let selectedMat = (cur.material || 'PLA').trim() || 'PLA';
    let selectedSubType = (cur.subType || '').trim();
    let selectedVendor = (cur.vendor || '').trim();
    let selectedColor = normalizeHexColor(cur.colorCss, FILAMENT_PALETTE[idx % FILAMENT_PALETTE.length]);
    let selectedTemp = Number(cur.temp || 210);

    const isLightHex = (hex) => {
      const clean = String(hex || '').replace('#', '');
      if (clean.length < 6) return false;
      const r = parseInt(clean.slice(0, 2), 16) || 0;
      const g = parseInt(clean.slice(2, 4), 16) || 0;
      const b = parseInt(clean.slice(4, 6), 16) || 0;
      return (r * 299 + g * 587 + b * 114) / 1000 > 160;
    };

    const renderModalBody = () => {
      const paletteList = FILAMENT_PALETTE.some(h => h.toUpperCase() === selectedColor.toUpperCase())
        ? FILAMENT_PALETTE
        : [selectedColor, ...FILAMENT_PALETTE];
      const apiMats = (appState.multiAceMaterials?.materials || ma.availableMaterials || []);
      const matEntries = [];
      const seenMat = new Set();
      MATERIAL_PRESETS.forEach(([m, t]) => {
        seenMat.add(m.toUpperCase());
        matEntries.push([m, t]);
      });
      [...apiMats, selectedMat].forEach(m => {
        const clean = String(m || '').trim();
        if (clean && !seenMat.has(clean.toUpperCase())) {
          seenMat.add(clean.toUpperCase());
          matEntries.push([clean, defaultTempForMaterial(clean)]);
        }
      });

      openModal(`
        <div class="card-header">
          <h3 class="card-title">T${idx} – ${esc(s.material || 'Materiál')}${aceDriven ? ` (ACE #${tool.aceIndex + 1} #${tool.aceSlot + 1})` : ''}${cur.official ? ' (RFID)' : ''}</h3>
          <button class="btn btn-sm" id="mClose">✕</button>
        </div>
        <div class="col-stack">
          <div>
            <div class="subtext" style="margin-bottom:6px">${esc(s.material || 'Materiál')}</div>
            <div class="row" style="flex-wrap:wrap;gap:6px">
              ${matEntries.map(([mat, presetTemp]) => `
                <button type="button" class="chip ${selectedMat.toUpperCase() === mat.toUpperCase() ? 'active' : ''}" data-m-mat="${esc(mat)}" data-m-ptemp="${presetTemp}" ${canEditPrinter ? '' : 'disabled'}>${esc(mat)}</button>
              `).join('')}
            </div>
          </div>
          <div class="row" style="flex-wrap:wrap;gap:8px">
            <label class="field" style="flex:1;min-width:120px">
              <span class="subtext">${esc(s.aceCustomMaterialLabel || 'Vlastní materiál')}</span>
              <input type="text" class="input" id="mHeadMatInput" value="${esc(selectedMat)}" ${canEditPrinter ? '' : 'disabled'} />
            </label>
            <label class="field" style="flex:1;min-width:120px">
              <span class="subtext">${esc(s.aceBrandLabel || 'Výrobce / značka')}</span>
              <input type="text" class="input" id="mHeadVendorInput" value="${esc(selectedVendor)}" placeholder="Generic" ${canEditPrinter ? '' : 'disabled'} />
            </label>
            <label class="field" style="flex:1;min-width:120px">
              <span class="subtext">${esc(s.aceSubTypeLabel || 'Podtyp (Basic, Matte...)')}</span>
              <input type="text" class="input" id="mHeadSubInput" value="${esc(selectedSubType)}" placeholder="Basic" ${canEditPrinter ? '' : 'disabled'} />
            </label>
          </div>
          <div>
            <div class="subtext" style="margin-bottom:6px">${esc(s.color || 'Barva')}</div>
            <div class="row" style="flex-wrap:wrap;gap:6px;align-items:center">
              ${paletteList.map(hex => {
                const isSel = selectedColor.toUpperCase() === hex.toUpperCase();
                return `<button type="button" class="swatch ${isSel ? 'selected' : ''}" style="background:${esc(hex)};color:${isLightHex(hex) ? '#111' : '#fff'}" data-m-col="${esc(hex)}" ${canEditPrinter ? '' : 'disabled'}>${isSel ? '✓' : ''}</button>`;
              }).join('')}
              <input type="color" id="mHeadColorPicker" value="${esc(selectedColor)}" style="width:38px;height:34px;border:1px solid var(--border);border-radius:8px;background:none;cursor:pointer;padding:2px" ${canEditPrinter ? '' : 'disabled'} />
              <input type="text" class="input" id="mHeadHexInput" value="${esc(selectedColor)}" style="width:96px;font-family:monospace" maxlength="7" ${canEditPrinter ? '' : 'disabled'} />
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
        document.getElementById('mHeadMatInput').oninput = (e) => { selectedMat = e.target.value; };
        document.getElementById('mHeadVendorInput').oninput = (e) => { selectedVendor = e.target.value; };
        document.getElementById('mHeadSubInput').oninput = (e) => { selectedSubType = e.target.value; };
        document.querySelectorAll('[data-m-col]').forEach(b => {
          b.onclick = () => {
            selectedColor = normalizeHexColor(b.dataset.mCol, selectedColor);
            renderModalBody();
          };
        });
        document.getElementById('mHeadColorPicker').oninput = (e) => {
          selectedColor = normalizeHexColor(e.target.value, selectedColor);
          const hx = document.getElementById('mHeadHexInput');
          if (hx) hx.value = selectedColor;
        };
        document.getElementById('mHeadHexInput').oninput = (e) => {
          const v = String(e.target.value || '').trim();
          if (/^#?[0-9a-fA-F]{6}$/.test(v)) {
            selectedColor = normalizeHexColor(v, selectedColor);
            const pk = document.getElementById('mHeadColorPicker');
            if (pk) pk.value = selectedColor;
          }
        };
      }
      document.getElementById('mTempRange').oninput = (e) => {
        selectedTemp = Number(e.target.value);
        document.getElementById('mTempLbl').textContent = `${selectedTemp} °C`;
      };
      document.getElementById('mSave').onclick = async () => {
        const cleanHex = normalizeHexColor(document.getElementById('mHeadHexInput')?.value || selectedColor, selectedColor);
        try {
          const res = await apiJson('/api/filaments', {
            method: 'POST',
            body: JSON.stringify({
              index: idx,
              material: (selectedMat || 'PLA').trim() || 'PLA',
              subType: (selectedSubType || '').trim(),
              vendor: (selectedVendor || '').trim(),
              colorCss: cleanHex,
              temp: selectedTemp
            })
          });
          appState.filaments = res.filaments;
          if (res?.printer) appState.printer = res.printer;
          closeModal();
          renderHeadsTab();
        } catch (e) {
          toast(S().saveError || 'Save error', e.message, 'error');
        }
      };
    };

    renderModalBody();
    ensureMultiAceMaterials().then(() => {
      if (document.getElementById('mHeadMatInput')) renderModalBody();
    });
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
    const cams = appState.printer?.webcams || [];
    const guiCam = cams.find(c => c.isRemoteScreen && (String(c.streamUrl || '').toLowerCase().includes('/screen') || String(c.name || '').toLowerCase() === 'gui'))
      || cams.find(c => c.isRemoteScreen);
    const screenPath = guiCam ? resolveWebRemoteScreenPath(guiCam) : '/screen/';
    const src = page === 'screen'
      ? `/proxy/screen/${encodeURIComponent(profId)}${screenPath.startsWith('/') ? screenPath : '/' + screenPath}`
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

    const sc = appState.snapmakerCloud;
    const activeRegionSpec = (sc.regions && sc.regions[sc.region]) || { webLoginUrl: sc.region === 'cn' ? 'https://id.snapmaker.cn?from=orca' : 'https://id.snapmaker.com?from=orca' };
    const connModeOf = (p) => {
      const m = String(p?.connection_mode || '').toLowerCase();
      if (m === 'lan' || m === 'cf' || m === 'snapmaker') return m;
      return p?.use_remote ? 'cf' : 'lan';
    };
    const connModeLabel = (m) => m === 'cf' ? 'CF' : (m === 'snapmaker' ? 'SM Cloud' : 'LAN');
    const editingConnMode = editing ? connModeOf(editing) : 'lan';

    document.getElementById('mainContent').innerHTML = `
      <div class="grid-2">
        <div class="col-stack">
          <div class="card">
            <div class="card-header">
              <h3 class="card-title">${esc(s.printerProfilesTitle)}</h3>
              <button class="btn btn-sm btn-primary" id="btnNewProfile">${esc(s.addProfile)}</button>
            </div>
            <div class="col-stack" style="margin-bottom:14px">
              ${profiles.map(p => {
                const pm = connModeOf(p);
                const epParts = [];
                if (p.host) epParts.push(`${p.host}:${p.port}`);
                if (p.remote_url) epParts.push(`CF: ${p.remote_url}`);
                if (p.snapmaker_sn) epParts.push(`SM: ${p.snapmaker_sn}`);
                return `
                <div class="file-row">
                  <div class="file-meta">
                    <div class="file-name">${esc(p.name)} <span class="badge">${esc(connModeLabel(pm))}</span> ${p.id === cfg.activeProfileId ? `<span class="chip active">${esc(s.activeLabel)}</span>` : ''}</div>
                    <div class="subtext">${esc(epParts.join(' • ') || '—')}</div>
                  </div>
                  <button class="btn btn-sm" data-edit-prof="${esc(p.id)}">${esc(s.edit)}</button>
                  <button class="btn btn-sm btn-danger-soft" data-del-prof="${esc(p.id)}">✕</button>
                </div>
              `;
              }).join('')}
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
              <div class="row">
                <div class="field"><label>${esc(s.connectionModeLabel || 'Connection mode')}</label>
                  <select class="select" id="pfConnectionMode">
                    <option value="lan" ${editingConnMode === 'lan' ? 'selected' : ''}>${esc(s.connectionModeLan || 'LAN (local network)')}</option>
                    <option value="cf" ${editingConnMode === 'cf' ? 'selected' : ''}>${esc(s.connectionModeCf || 'Cloudflare / Remote URL')}</option>
                    <option value="snapmaker" ${editingConnMode === 'snapmaker' ? 'selected' : ''}>${esc(s.connectionModeSnapmaker || 'Snapmaker Cloud (MQTT)')}</option>
                  </select>
                </div>
                <div class="field"><label>${esc(s.snapmakerSnLabel || 'Snapmaker SN')}</label><input class="input" id="pfSnapmakerSn" value="${esc(editing?.snapmaker_sn || '')}" placeholder="SN / Serial"/></div>
              </div>
              <div class="row">
                <div class="field"><label>${esc(s.snapmakerDeviceIdLabel || 'Device ID')}</label><input class="input" id="pfSnapmakerDeviceId" value="${esc(editing?.snapmaker_device_id || '')}" placeholder="auto"/></div>
                <div class="field"><label>${esc(s.snapmakerDeviceNameLabel || 'Device name')}</label><input class="input" id="pfSnapmakerDeviceName" value="${esc(editing?.snapmaker_device_name || '')}" placeholder="Snapmaker U1"/></div>
              </div>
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
              <div class="row">
                <div class="field"><label>Dryer IP / URL (Space Pi X4L)</label><input class="input" id="pfDryerHost" placeholder="192.168.1.26" value="${esc(editing?.dryer_host || '')}"/></div>
                <div class="field"><label>Dryer Remote URL (volitelné)</label><input class="input" id="pfDryerRemote" value="${esc(editing?.dryer_remote_url || '')}"/></div>
              </div>
              <div class="row" style="justify-content:flex-end">
                <button class="btn btn-primary" type="submit">${esc(s.save)}</button>
              </div>
            </form>
          </div>

          <div class="card col-stack">
            <div class="card-header">
              <div>
                <h3 class="card-title">${esc(s.snapmakerCloudTitle || 'Snapmaker Cloud (U1)')}</h3>
                <div class="subtext">${esc(s.snapmakerCloudDesc || 'Remote control for Snapmaker U1 via Snapmaker Cloud and AWS IoT MQTT.')}</div>
              </div>
              <span class="chip ${sc.signedIn ? 'chip-success' : 'chip-muted'}">${sc.signedIn ? esc((s.snapmakerSignedIn || 'Signed in') + (sc.email ? ': ' + sc.email : '')) : esc(s.snapmakerSignedOut || 'Signed out')}</span>
            </div>
            ${sc.error ? `<div class="banner-error">${esc(sc.error)}</div>` : ''}
            ${!sc.signedIn ? `
              <div class="row">
                <div class="field" style="max-width:240px">
                  <label>${esc(s.snapmakerRegionLabel || 'Region')}</label>
                  <select class="select" id="smRegion">
                    <option value="global" ${sc.region === 'global' ? 'selected' : ''}>${esc(s.snapmakerRegionGlobal || 'Global (id.snapmaker.com)')}</option>
                    <option value="cn" ${sc.region === 'cn' ? 'selected' : ''}>${esc(s.snapmakerRegionCn || 'China (api.snapmaker.cn)')}</option>
                  </select>
                </div>
              </div>
              <div class="row" style="flex-wrap:wrap;gap:6px">
                <button type="button" class="chip ${sc.authTab === 'password' ? 'active' : ''}" data-sm-auth-tab="password">${esc(s.snapmakerAuthPassword || 'Email + password')}</button>
                <button type="button" class="chip ${sc.authTab === 'code' ? 'active' : ''}" data-sm-auth-tab="code">${esc(s.snapmakerAuthCode || 'Email code (OTP / Google)')}</button>
                <button type="button" class="chip ${sc.authTab === 'token' ? 'active' : ''}" data-sm-auth-tab="token">${esc(s.snapmakerAuthToken || 'Web token')}</button>
              </div>
              ${sc.authTab === 'password' ? `
                <form id="frmSmPassword" class="col-stack">
                  <div class="row">
                    <div class="field"><label>${esc(s.snapmakerEmailLabel || 'Email')}</label><input class="input" type="email" id="smEmail" value="${esc(sc.emailDraft || sc.email || '')}" required/></div>
                    <div class="field"><label>${esc(s.snapmakerPasswordLabel || 'Password')}</label><input class="input" type="password" id="smPassword" required/></div>
                  </div>
                  <div class="row" style="justify-content:flex-end">
                    <button type="submit" class="btn btn-primary" ${sc.busy ? 'disabled' : ''}>${esc(s.snapmakerLoginBtn || 'Sign in')}</button>
                  </div>
                </form>
              ` : ''}
              ${sc.authTab === 'code' ? `
                <form id="frmSmCode" class="col-stack">
                  <div class="subtext">${esc(s.snapmakerCodeHint || 'For Google-linked or passwordless accounts, request a verification code by email.')}</div>
                  <div class="row">
                    <div class="field"><label>${esc(s.snapmakerEmailLabel || 'Email')}</label><input class="input" type="email" id="smEmail" value="${esc(sc.emailDraft || sc.email || '')}" required/></div>
                    <div class="field" style="flex:0 0 auto;align-self:flex-end">
                      <button type="button" class="btn btn-tonal" id="btnSmSendCode" ${sc.busy ? 'disabled' : ''}>${esc(s.snapmakerSendCode || 'Send code')}</button>
                    </div>
                  </div>
                  ${sc.codeSent ? `<div class="subtext" style="color:var(--success)">${esc(s.snapmakerCodeSent || 'Verification code sent to email')}</div>` : ''}
                  <div class="row">
                    <div class="field"><label>${esc(s.snapmakerCodeLabel || 'Verification code')}</label><input class="input" id="smCode" placeholder="123456" autocomplete="one-time-code"/></div>
                    <div class="field" style="flex:0 0 auto;align-self:flex-end">
                      <button type="submit" class="btn btn-primary" ${sc.busy ? 'disabled' : ''}>${esc(s.snapmakerLoginBtn || 'Sign in')}</button>
                    </div>
                  </div>
                </form>
              ` : ''}
              ${sc.authTab === 'token' ? `
                <form id="frmSmToken" class="col-stack">
                  <div class="subtext">${esc(s.snapmakerTokenHint || 'Open Snapmaker login in your browser, sign in (including Google), and paste the token or full URL.')}</div>
                  <div class="row" style="flex-wrap:wrap">
                    <a class="btn btn-sm btn-tonal" href="${esc(activeRegionSpec.webLoginUrl)}" target="_blank" rel="noopener">${esc(s.snapmakerOpenWebLogin || 'Open Snapmaker login ↗')}</a>
                  </div>
                  <div class="field"><label>${esc(s.snapmakerWebTokenLabel || 'Web token / URL')}</label><input class="input" id="smWebToken" placeholder="token=... / eyJ..." required/></div>
                  <div class="row" style="justify-content:flex-end">
                    <button type="submit" class="btn btn-primary" ${sc.busy ? 'disabled' : ''}>${esc(s.snapmakerLoginBtn || 'Sign in')}</button>
                  </div>
                </form>
              ` : ''}
            ` : `
              <div class="row-between" style="flex-wrap:wrap;gap:8px">
                <div class="subtext">${esc((s.snapmakerRegionLabel || 'Region') + ': ' + String(sc.region || 'global').toUpperCase())}${sc.email ? ' • ' + esc(sc.email) : ''}</div>
                <div class="row" style="gap:8px">
                  <button type="button" class="btn btn-sm btn-tonal" id="btnSmRefreshDevices" ${sc.busy ? 'disabled' : ''}>${esc(s.snapmakerRefreshDevices || 'Refresh printers')}</button>
                  <button type="button" class="btn btn-sm btn-danger-soft" id="btnSmLogout" ${sc.busy ? 'disabled' : ''}>${esc(s.snapmakerLogoutBtn || 'Sign out')}</button>
                </div>
              </div>
              <div class="col-stack" style="border-top:1px solid var(--border);padding-top:10px;gap:8px">
                <div style="font-weight:600;font-size:13px">${esc(s.snapmakerDevicesTitle || 'Account printers')}</div>
                ${sc.busy && !sc.devicesLoaded
                  ? `<div class="subtext">${esc(s.loadingPrinters || 'Loading printers...')}</div>`
                  : (sc.devices || []).length === 0
                    ? `<div class="subtext">${esc(s.snapmakerNoDevices || 'No printers found in this account.')}</div>`
                    : (sc.devices || []).map((d, idx) => `
                      <div class="file-row">
                        <div class="file-meta">
                          <div class="file-name">
                            <span class="status-dot ${d.online ? 'online' : 'offline'}" style="margin-right:6px"></span>
                            ${esc(d.name || d.model || d.sn)}
                            ${d.model ? `<span class="badge">${esc(d.model)}</span>` : ''}
                          </div>
                          <div class="subtext">SN: ${esc(d.sn)} • ${esc(d.online ? (s.onlineLabel || 'Online') : (s.offlineLabel || 'Offline'))}</div>
                        </div>
                        <button type="button" class="btn btn-sm btn-primary" data-sm-bind="${idx}" ${sc.busy ? 'disabled' : ''}>${esc(s.snapmakerBindBtn || 'Bind to profile & switch')}</button>
                      </div>
                    `).join('')
                }
              </div>
            `}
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
            <div class="subtext">${esc(s.autoLanCfSnapmakerNote || 'Applies only to LAN and Cloudflare; explicit Snapmaker Cloud mode is never overridden automatically.')}</div>
            <div class="col-stack" style="border-top:1px solid var(--border);padding-top:10px;gap:8px">
              <label class="switch">
                <input type="checkbox" id="stMultiacePreflight" ${cfg.multiacePreflight ? 'checked' : ''}/>
                <span>${esc(s.multiacePreflightLabel || 'multiACE preflight před tiskem')}</span>
              </label>
              <div class="subtext">${esc(s.multiacePreflightDesc || 'Ověří a namapuje filamenty G-codu vůči živým slotům a feederům přes multiACE API.')}</div>
              <div class="row">
                <div class="field">
                  <label>${esc(s.multiaceSelectLabel || 'Výběr slotů (multiace_select)')}</label>
                  <select class="select" id="stMultiaceSelect" ${cfg.multiacePreflight ? '' : 'disabled'}>
                    <option value="auto" ${(cfg.multiaceSelect || 'auto') === 'auto' ? 'selected' : ''}>${esc(s.multiaceSelectAuto || 'auto')}</option>
                    <option value="on_mismatch" ${cfg.multiaceSelect === 'on_mismatch' ? 'selected' : ''}>${esc(s.multiaceSelectOnMismatch || 'on_mismatch')}</option>
                    <option value="manual" ${cfg.multiaceSelect === 'manual' ? 'selected' : ''}>${esc(s.multiaceSelectManual || 'manual')}</option>
                  </select>
                </div>
                <div class="field">
                  <label>${esc(s.multiaceToleranceLabel || 'Tolerance barev (multiace_tolerance)')}</label>
                  <select class="select" id="stMultiaceTolerance" ${cfg.multiacePreflight ? '' : 'disabled'}>
                    <option value="exact" ${(cfg.multiaceTolerance || 'exact') === 'exact' ? 'selected' : ''}>${esc(s.multiaceToleranceExact || 'exact')}</option>
                    <option value="near" ${cfg.multiaceTolerance === 'near' ? 'selected' : ''}>${esc(s.multiaceToleranceNear || 'near')}</option>
                    <option value="material" ${cfg.multiaceTolerance === 'material' ? 'selected' : ''}>${esc(s.multiaceToleranceMaterial || 'material')}</option>
                  </select>
                </div>
              </div>
            </div>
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
                  <span style="display:inline-block;width:10px;height:10px;border-radius:50%;background:${esc(p.vars['--primary'])};border:1px solid var(--border)"></span>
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

          ${(() => {
            const ai = appState.appInfo || {};
            const ver = ai.version ? `v${ai.version}` : 'dev';
            const build = ai.build ? `Build #${ai.build}` : '';
            const commit = ai.commit ? `commit ${ai.commit}` : '';
            const builtDate = ai.builtAt ? String(ai.builtAt).slice(0, 10) : '';
            const metaLine = [ver, build, commit, builtDate].filter(Boolean).join(' • ');
            const repo = ai.repoUrl || 'https://github.com/Veisen/KlipperControl';
            return `
              <div class="card col-stack" id="cardAboutCredits">
                <div class="row-between">
                  <h3 class="card-title">${esc(ai.name || 'KlipperControl Web')}</h3>
                  <span class="chip chip-muted">${esc(ver)}${ai.build ? ' #' + esc(ai.build) : ''}</span>
                </div>
                <div class="subtext">${esc(metaLine)}</div>
                <div class="subtext">
                  © <strong>${esc(ai.author || 'Veisen')}</strong> •
                  <a href="${esc(repo)}" target="_blank" rel="noopener" style="color:var(--primary)">${esc(repo.replace(/^https?:\/\//, ''))}</a> •
                  ${esc(ai.license || 'GPL-3.0')}
                </div>
                <div class="subtext" style="border-top:1px solid var(--border);padding-top:8px;line-height:1.5">
                  <strong>Credits:</strong><br/>
                  <a href="https://www.klipper3d.org/" target="_blank" rel="noopener" style="color:var(--primary)">Klipper</a> &amp;
                  <a href="https://moonraker.readthedocs.io/" target="_blank" rel="noopener" style="color:var(--primary)">Moonraker</a> •
                  <a href="https://github.com/SoftFever/OrcaSlicer" target="_blank" rel="noopener" style="color:var(--primary)">OrcaSlicer</a> &amp;
                  <a href="https://github.com/prusa3d/PrusaSlicer" target="_blank" rel="noopener" style="color:var(--primary)">PrusaSlicer</a> (AGPL-3.0) •
                  <a href="https://github.com/LucasCoraca/orcaslicer-android" target="_blank" rel="noopener" style="color:var(--primary)">orcaslicer-android</a> (AGPL-3.0) •
                  <a href="https://github.com/Veisen/SpacePI_X4L_CFW" target="_blank" rel="noopener" style="color:var(--primary)">SpacePI X4L CFW</a> •
                  Ktor, OkHttp, Eclipse Paho MQTT, FFmpeg, Mesa
                </div>
              </div>
            `;
          })()}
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
        try {
          const res = await apiJson('/api/theme', { method: 'POST', body: JSON.stringify(nextTheme) });
          applyBootstrap(res);
          toast(S().themeSaved || 'Web theme saved', preset.name, 'success');
          renderSettingsTab();
        } catch (err) {
          toast(S().saveError || 'Chyba uložení tématu', err.message, 'error');
        }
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
        try {
          const res = await apiJson(`/api/profiles/${encodeURIComponent(b.dataset.delProf)}`, { method: 'DELETE' });
          applyBootstrap(res);
          appState.editingProfileId = null;
          renderChrome();
          renderSettingsTab();
        } catch (err) {
          toast(S().deleteError || 'Chyba smazání profilu', err.message, 'error');
        }
      };
    });

    document.getElementById('frmProfile').onsubmit = async (e) => {
      e.preventDefault();
      const nameVal = document.getElementById('pfName').value.trim();
      const hostVal = document.getElementById('pfHost').value.trim();
      const portVal = document.getElementById('pfPort').value.trim();
      const remoteUrlVal = document.getElementById('pfRemoteUrl').value.trim();
      const connMode = document.getElementById('pfConnectionMode')?.value || 'lan';
      const snVal = document.getElementById('pfSnapmakerSn')?.value.trim() || '';
      const devIdVal = document.getElementById('pfSnapmakerDeviceId')?.value.trim() || '';
      const devNameVal = document.getElementById('pfSnapmakerDeviceName')?.value.trim() || '';
      if (!nameVal) {
        toast(S().profileValidationTitle || 'Neplatný profil', S().profileNameRequired || 'Zadejte název tiskárny.', 'warning');
        return;
      }
      if (!hostVal && !remoteUrlVal && !snVal) {
        toast(S().profileValidationTitle || 'Neplatný profil', S().profileEndpointRequiredExtended || 'Zadejte LAN IP/Host, Remote URL nebo Snapmaker SN.', 'warning');
        return;
      }
      if (connMode === 'cf' && !remoteUrlVal) {
        toast(S().profileValidationTitle || 'Neplatný profil', S().profileCfUrlRequired || 'Pro režim Cloudflare zadejte Remote URL.', 'warning');
        return;
      }
      if (connMode === 'snapmaker' && !snVal) {
        toast(S().profileValidationTitle || 'Neplatný profil', S().profileSnapmakerSnRequired || 'Pro režim Snapmaker Cloud zadejte Snapmaker SN.', 'warning');
        return;
      }
      if (portVal) {
        const portNum = Number(portVal);
        if (!Number.isInteger(portNum) || portNum < 1 || portNum > 65535) {
          toast(S().profileValidationTitle || 'Neplatný port', S().profilePortInvalid || 'Port musí být číslo 1–65535.', 'warning');
          return;
        }
      }
      const body = {
        id: document.getElementById('pfId').value,
        name: nameVal,
        host: hostVal,
        port: portVal || '7125',
        remote_url: remoteUrlVal,
        remote_token: document.getElementById('pfToken').value.trim(),
        connection_mode: connMode,
        use_remote: connMode === 'cf',
        snapmaker_sn: snVal,
        snapmaker_device_id: devIdVal,
        snapmaker_device_name: devNameVal,
        cam_url: document.getElementById('pfCamUrl').value.trim(),
        cam_mode: document.getElementById('pfCamMode').value,
        power_mode: document.getElementById('pfPowerMode').value,
        shelly_host: document.getElementById('pfShellyHost').value.trim(),
        shelly_remote_url: document.getElementById('pfShellyRemote').value.trim(),
        mqtt_prefix: document.getElementById('pfMqttPrefix').value.trim(),
        dryer_host: document.getElementById('pfDryerHost').value.trim(),
        dryer_remote_url: document.getElementById('pfDryerRemote').value.trim()
      };
      const submitBtn = e.target.querySelector('button[type="submit"]');
      if (submitBtn) submitBtn.disabled = true;
      try {
        const res = await apiJson('/api/profiles/save', { method: 'POST', body: JSON.stringify(body) });
        applyBootstrap(res);
        appState.editingProfileId = res.activeProfile?.id || null;
        toast(S().profileSaved || 'Profile saved', body.name, 'success');
        renderChrome();
        renderSettingsTab();
      } catch (err) {
        toast(S().saveError || 'Chyba uložení profilu', err.message, 'error');
      } finally {
        if (submitBtn) submitBtn.disabled = false;
      }
    };

    document.getElementById('pfConnectionMode')?.addEventListener('change', (e) => {
      if (e.target.value === 'snapmaker') {
        const snEl = document.getElementById('pfSnapmakerSn');
        const idEl = document.getElementById('pfSnapmakerDeviceId');
        const nameEl = document.getElementById('pfSnapmakerDeviceName');
        const devs = appState.snapmakerCloud?.devices || [];
        if (snEl && !snEl.value.trim() && devs.length === 1) {
          const d = devs[0];
          snEl.value = d.sn || '';
          if (idEl && !idEl.value.trim()) idEl.value = d.id || '';
          if (nameEl && !nameEl.value.trim()) nameEl.value = d.name || d.model || '';
        }
      }
    });

    document.getElementById('stMultiacePreflight')?.addEventListener('change', (e) => {
      const on = !!e.target.checked;
      const selEl = document.getElementById('stMultiaceSelect');
      const tolEl = document.getElementById('stMultiaceTolerance');
      if (selEl) selEl.disabled = !on;
      if (tolEl) tolEl.disabled = !on;
    });

    document.getElementById('frmGlobalSettings').onsubmit = async (e) => {
      e.preventDefault();
      const body = {
        language: document.getElementById('stLang').value,
        snapshotIntervalMs: Number(document.getElementById('stSnapMs').value) || 600,
        autoSwitchLanCf: document.getElementById('stAutoLanCf').checked,
        multiacePreflight: !!document.getElementById('stMultiacePreflight')?.checked,
        multiaceSelect: document.getElementById('stMultiaceSelect')?.value || 'auto',
        multiaceTolerance: document.getElementById('stMultiaceTolerance')?.value || 'exact',
        mqtt: {
          host: document.getElementById('stMqttHost').value.trim(),
          port: document.getElementById('stMqttPort').value.trim() || '1883',
          user: document.getElementById('stMqttUser').value.trim(),
          pass: document.getElementById('stMqttPass').value
        },
        energySettings: {
          pricePerKwh: Number(document.getElementById('stPrice').value) || 0,
          currency: document.getElementById('stCurrency').value.trim() || 'Kč',
          estimatedAvgWatts: Number(document.getElementById('stEstWatts').value) || 0,
          maxWattsAlert: Number(document.getElementById('stMaxWatts').value) || 0
        }
      };
      const submitBtn = e.target.querySelector('button[type="submit"]');
      if (submitBtn) submitBtn.disabled = true;
      try {
        const res = await apiJson('/api/settings', { method: 'POST', body: JSON.stringify(body) });
        applyBootstrap(res);
        invalidateSlicerTranslationCaches();
        loadSlicerState(false);
        toast(S().settingsSaved || 'Settings saved', '', 'success');
        renderChrome();
        renderSettingsTab();
      } catch (err) {
        toast(S().saveError || 'Chyba uložení nastavení', err.message, 'error');
      } finally {
        if (submitBtn) submitBtn.disabled = false;
      }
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
        invalidateSlicerTranslationCaches();
        loadSlicerState(false);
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
        invalidateSlicerTranslationCaches();
        loadSlicerState(false);
        renderChrome();
        renderSettingsTab();
      };
    });

    document.querySelectorAll('[data-del-lang]').forEach(btn => {
      btn.onclick = async () => {
        const code = btn.dataset.delLang;
        const res = await apiJson(`/api/languages/${encodeURIComponent(code)}`, { method: 'DELETE' });
        applyBootstrap(res);
        invalidateSlicerTranslationCaches();
        loadSlicerState(false);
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
        if (res.config?.slicerMode) {
          const sm = res.config.slicerMode === 'full' ? 'full' : 'quick';
          appState.slicer.mode = sm;
          try { localStorage.setItem('kc_slicer_mode', sm); } catch (_) {}
        }
        invalidateSlicerTranslationCaches();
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

    const loadSnapmakerDevices = async (forceToast = false) => {
      const scState = appState.snapmakerCloud;
      if (!scState.signedIn || scState.busy) return;
      scState.busy = true;
      scState.error = '';
      if (appState.tab === 'settings') renderSettingsTab();
      try {
        const res = await apiJson('/api/snapmaker-cloud', {
          method: 'POST',
          body: JSON.stringify({ action: 'devices' })
        });
        if (res.snapmakerCloud) applyBootstrap({ snapmakerCloud: res.snapmakerCloud });
        scState.devices = Array.isArray(res.devices) ? res.devices : [];
        scState.devicesLoaded = true;
        if (forceToast) toast('Snapmaker Cloud', `${scState.devices.length} ${S().profilesCountWord || 'devices'}`, 'info');
      } catch (err) {
        scState.error = err.message;
        scState.devicesLoaded = true;
      } finally {
        scState.busy = false;
        if (appState.tab === 'settings') renderSettingsTab();
      }
    };

    if (sc.signedIn && !sc.devicesLoaded && !sc.busy) {
      loadSnapmakerDevices(false);
    }

    document.getElementById('smRegion')?.addEventListener('change', (e) => {
      sc.region = e.target.value || 'global';
      sc._regionTouched = true;
      renderSettingsTab();
    });
    document.getElementById('smEmail')?.addEventListener('input', (e) => {
      sc.emailDraft = e.target.value;
    });
    document.querySelectorAll('[data-sm-auth-tab]').forEach(btn => {
      btn.onclick = () => {
        sc.authTab = btn.dataset.smAuthTab || 'password';
        sc.error = '';
        renderSettingsTab();
      };
    });

    document.getElementById('frmSmPassword')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const email = document.getElementById('smEmail')?.value.trim() || '';
      const password = document.getElementById('smPassword')?.value || '';
      sc.emailDraft = email;
      sc.busy = true;
      sc.error = '';
      renderSettingsTab();
      try {
        const res = await apiJson('/api/snapmaker-cloud', {
          method: 'POST',
          body: JSON.stringify({ action: 'login_password', region: sc.region, email, password })
        });
        applyBootstrap(res);
        sc.devicesLoaded = false;
        toast('Snapmaker Cloud', S().snapmakerSignedIn || 'Signed in', 'success');
        renderChrome();
      } catch (err) {
        sc.error = err.message;
      } finally {
        sc.busy = false;
        renderSettingsTab();
      }
    });

    document.getElementById('btnSmSendCode')?.addEventListener('click', async () => {
      const email = document.getElementById('smEmail')?.value.trim() || '';
      if (!email) {
        sc.error = S().snapmakerEmailLabel || 'Email required';
        renderSettingsTab();
        return;
      }
      sc.emailDraft = email;
      sc.busy = true;
      sc.error = '';
      renderSettingsTab();
      try {
        const res = await apiJson('/api/snapmaker-cloud', {
          method: 'POST',
          body: JSON.stringify({ action: 'send_code', region: sc.region, email })
        });
        if (res.snapmakerCloud) applyBootstrap({ snapmakerCloud: res.snapmakerCloud });
        sc.codeSent = true;
        toast('Snapmaker Cloud', S().snapmakerCodeSent || 'Code sent', 'success');
      } catch (err) {
        sc.error = err.message;
      } finally {
        sc.busy = false;
        renderSettingsTab();
      }
    });

    document.getElementById('frmSmCode')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const email = document.getElementById('smEmail')?.value.trim() || '';
      const code = document.getElementById('smCode')?.value.trim() || '';
      sc.emailDraft = email;
      sc.busy = true;
      sc.error = '';
      renderSettingsTab();
      try {
        const res = await apiJson('/api/snapmaker-cloud', {
          method: 'POST',
          body: JSON.stringify({ action: 'login_code', region: sc.region, email, code })
        });
        applyBootstrap(res);
        sc.devicesLoaded = false;
        sc.codeSent = false;
        toast('Snapmaker Cloud', S().snapmakerSignedIn || 'Signed in', 'success');
        renderChrome();
      } catch (err) {
        sc.error = err.message;
      } finally {
        sc.busy = false;
        renderSettingsTab();
      }
    });

    document.getElementById('frmSmToken')?.addEventListener('submit', async (e) => {
      e.preventDefault();
      const token = document.getElementById('smWebToken')?.value.trim() || '';
      sc.busy = true;
      sc.error = '';
      renderSettingsTab();
      try {
        const res = await apiJson('/api/snapmaker-cloud', {
          method: 'POST',
          body: JSON.stringify({ action: 'login_token', region: sc.region, token })
        });
        applyBootstrap(res);
        sc.devicesLoaded = false;
        toast('Snapmaker Cloud', S().snapmakerSignedIn || 'Signed in', 'success');
        renderChrome();
      } catch (err) {
        sc.error = err.message;
      } finally {
        sc.busy = false;
        renderSettingsTab();
      }
    });

    document.getElementById('btnSmRefreshDevices')?.addEventListener('click', () => loadSnapmakerDevices(true));

    document.getElementById('btnSmLogout')?.addEventListener('click', async () => {
      sc.busy = true;
      sc.error = '';
      renderSettingsTab();
      try {
        const res = await apiJson('/api/snapmaker-cloud', {
          method: 'POST',
          body: JSON.stringify({ action: 'logout' })
        });
        applyBootstrap(res);
        sc.devices = [];
        sc.devicesLoaded = false;
        sc.codeSent = false;
        renderChrome();
      } catch (err) {
        sc.error = err.message;
      } finally {
        sc.busy = false;
        renderSettingsTab();
      }
    });

    document.querySelectorAll('[data-sm-bind]').forEach(btn => {
      btn.onclick = async () => {
        const dev = (sc.devices || [])[Number(btn.dataset.smBind)];
        if (!dev) return;
        sc.busy = true;
        sc.error = '';
        renderSettingsTab();
        try {
          const res = await apiJson('/api/snapmaker-cloud', {
            method: 'POST',
            body: JSON.stringify({
              action: 'bind_profile',
              profileId: editing?.id || appState.activeProfile?.id || '',
              sn: dev.sn,
              deviceId: dev.id || '',
              deviceName: dev.name || dev.model || 'Snapmaker U1',
              switchMode: true
            })
          });
          applyBootstrap(res);
          appState.editingProfileId = res.activeProfile?.id || null;
          appState.camMode = null;
          appState.activeCamKey = '';
          toast(S().snapmakerBoundToast || 'Profile switched to Snapmaker Cloud', dev.name || dev.sn, 'success');
          renderChrome();
        } catch (err) {
          sc.error = err.message;
        } finally {
          sc.busy = false;
          renderSettingsTab();
        }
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
        try {
          const res = await apiJson('/api/theme/reset', { method: 'POST', body: '{}' });
          applyBootstrap(res);
          toast(S().themeResetDone || 'Design obnoven na výchozí', '', 'info');
          closeModal();
          renderSettingsTab();
        } catch (err) {
          toast(S().saveError || 'Chyba resetu tématu', err.message, 'error');
        }
      };
      document.getElementById('btnTdSave').onclick = async () => {
        try {
          const res = await apiJson('/api/theme', { method: 'POST', body: JSON.stringify(draft) });
          applyBootstrap(res);
          toast(S().themeSaved || 'Design webu uložen', '', 'success');
          closeModal();
          renderSettingsTab();
        } catch (err) {
          toast(S().saveError || 'Chyba uložení tématu', err.message, 'error');
        }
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
            ${!isSnapmakerCloudActive() ? `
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
            ` : ''}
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
        const mode = it.connectionMode || p.connection_mode || (p.use_remote ? 'cf' : 'lan');
        const modeLbl = mode === 'cf' ? 'CF' : (mode === 'snapmaker' ? 'SM Cloud' : 'LAN');
        return `
          <div class="card row-between" style="cursor:pointer" data-fleet-pick="${esc(p.id)}">
            <div>
              <div class="row">
                <span class="status-dot ${it.online ? 'online' : 'offline'}"></span>
                <strong>${esc(p.name)}</strong>
                <span class="badge">${esc(modeLbl)}</span>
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
          closeModal();
          renderChrome();
          renderActiveTab(true);
        };
      });
    } catch (e) {
      document.getElementById('fleetList').innerHTML = `<div class="banner-error">${esc(e.message)}</div>`;
    }
  }

  // ---- Embedded OrcaSlicer Tab ----
  function slicerStageSize(interactive = false) {
    const stage = document.getElementById('slicerStage');
    if (!stage) return interactive ? { w: 720, h: 440 } : { w: 960, h: 560 };
    const rect = stage.getBoundingClientRect();
    const dpr = interactive ? 1 : Math.min(window.devicePixelRatio || 1, 1.5);
    let w = Math.max(320, Math.min(1600, Math.round((rect.width || 800) * dpr)));
    let h = Math.max(240, Math.min(1000, Math.round((rect.height || 500) * dpr)));
    if (interactive && appState.slicer.state?.previewShown) {
      const capScale = Math.min(1, 840 / w, 520 / h);
      if (capScale < 1) {
        w = Math.max(320, Math.round(w * capScale));
        h = Math.max(240, Math.round(h * capScale));
      }
    }
    return { w, h };
  }

  function slicerStageCoords(rect, clientX, clientY, size) {
    const rw = Math.max(1, rect.width || 1);
    const rh = Math.max(1, rect.height || 1);
    const sx = size.w / rw;
    const sy = size.h / rh;
    return {
      px: (clientX - rect.left) * sx,
      py: (clientY - rect.top) * sy,
      sx,
      sy
    };
  }

  async function applyViewportJpegResponse(res, fallbackVer = null) {
    const sl = appState.slicer;
    const blob = await res.blob();
    const url = URL.createObjectURL(blob);
    const oldUrl = sl.vpBlobUrl;
    sl.vpBlobUrl = url;
    const hdrVer = Number(res.headers.get('X-Viewport-Version') || '');
    if (Number.isFinite(hdrVer) && hdrVer > 0) sl.vpLastVer = hdrVer;
    else if (fallbackVer != null) sl.vpLastVer = fallbackVer;
    const hdrOv = res.headers.get('X-Viewport-Overlay');
    if (hdrOv) {
      try { sl.overlay = JSON.parse(decodeURIComponent(hdrOv)); } catch (_) {}
    }
    const img = document.getElementById('slicerStageImg');
    if (img) {
      img.src = url;
      img.classList.remove('hidden');
    }
    renderSlicerOverlayDom();
    if (oldUrl) {
      setTimeout(() => URL.revokeObjectURL(oldUrl), 250);
    }
  }

  async function fetchViewportFrame(interactive = false) {
    const sl = appState.slicer;
    if (!sl.state?.ready || appState.tab !== 'slicer') return;
    if (sl.vpFetching) {
      sl.vpPending = true;
      sl.vpPendingInteractive = !!sl.vpPendingInteractive && interactive;
      return;
    }
    sl.vpFetching = true;
    sl.vpPending = false;
    try {
      const { w, h } = slicerStageSize(interactive);
      const ver = sl.state.viewportVersion || 0;
      const q = interactive ? 68 : 82;
      const res = await fetch(`/api/slicer/viewport/frame?w=${w}&h=${h}&q=${q}&interactive=${interactive ? 1 : 0}&v=${ver}&t=${Date.now()}`, { cache: 'no-store' });
      if (res.ok) {
        await applyViewportJpegResponse(res, ver);
      }
    } catch (_) {
    } finally {
      sl.vpFetching = false;
      if (sl.vpPending) {
        const nextInt = !!sl.vpPendingInteractive;
        sl.vpPending = false;
        sl.vpPendingInteractive = false;
        fetchViewportFrame(nextInt);
      }
    }
  }

  function scheduleSettleFrame(delayMs = 180) {
    const sl = appState.slicer;
    if (sl.vpSettleTimer) clearTimeout(sl.vpSettleTimer);
    sl.vpSettleTimer = setTimeout(() => {
      sl.vpSettleTimer = null;
      if (appState.tab === 'slicer' && sl.state?.ready) {
        fetchViewportFrame(false);
      }
    }, delayMs);
  }

  async function sendVpFrameAction(payload, opts = {}) {
    const sl = appState.slicer;
    const interactive = opts.interactive !== false;
    const skipState = opts.skipState !== false;
    const settleMs = opts.settleMs ?? (interactive ? 180 : 0);
    const sz = (payload.w && payload.h) ? { w: payload.w, h: payload.h } : slicerStageSize(interactive);
    const body = {
      ...payload,
      w: sz.w,
      h: sz.h,
      returnFrame: true,
      interactive,
      skipState,
      q: interactive ? 68 : 82
    };
    const res = await fetch('/api/slicer/viewport/action', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body)
    });
    if (!res.ok) {
      const txt = await res.text();
      let msg = txt;
      try { msg = JSON.parse(txt).error || txt; } catch (_) {}
      throw new Error(msg || `HTTP ${res.status}`);
    }
    const ct = res.headers.get('Content-Type') || '';
    if (ct.includes('image/jpeg')) {
      await applyViewportJpegResponse(res);
      if (settleMs > 0) scheduleSettleFrame(settleMs);
      return { jpeg: true };
    }
    const data = await res.json();
    if (data?.state) sl.state = data.state;
    if (data?.overlay) sl.overlay = data.overlay;
    if (settleMs > 0) scheduleSettleFrame(settleMs);
    return data;
  }

  function renderSlicerOverlayDom() {
    const sl = appState.slicer;
    const box = document.getElementById('slStageOverlay');
    if (!box) return;
    const ov = sl.overlay || sl.state?.overlay;
    if (!ov) { box.innerHTML = ''; return; }
    const st = sl.state || {};
    const scale = Math.min(window.devicePixelRatio || 1, 1.5);
    const plates = Array.isArray(ov.plates) ? ov.plates : [];
    const curPlate = Number(ov.current ?? st.currentPlate ?? 0);
    const labels = Array.isArray(ov.labels) ? ov.labels : [];
    const measures = Array.isArray(ov.measure) ? ov.measure : [];
    const preview = !!st.previewShown;

    let html = '';
    for (let i = 0; i < plates.length; i++) {
      const p = plates[i];
      if (!p || !Array.isArray(p.number)) continue;
      const px = Math.max(8, Number(p.icon_px) || 16);
      const x = Number(p.number[0]) / scale;
      const y = (Number(p.number[1]) - px * 0.6) / scale;
      if (!Number.isFinite(x) || !Number.isFinite(y)) continue;
      const numTxt = String(i + 1).padStart(2, '0');
      const nmTxt = p.name_text ? ` · ${esc(p.name_text)}` : '';
      html += `<div class="slicer-ov-plate ${i === curPlate ? 'active' : ''}" data-ov-plate="${i}" style="left:${x.toFixed(1)}px;top:${y.toFixed(1)}px"><span>${numTxt}${nmTxt}</span><span class="sl-ov-plate-cfg" data-ov-plate-cfg="${i}" title="${esc(S().slicerPlateSettings || 'Plate Settings')}">⚙</span></div>`;
    }
    if (!preview) {
      for (let i = 0; i < labels.length; i++) {
        const l = labels[i];
        if (!l || !Array.isArray(l.at)) continue;
        const lx = Number(l.at[0]) / scale;
        const ly = Number(l.at[1]) / scale;
        if (!Number.isFinite(lx) || !Number.isFinite(ly)) continue;
        html += `<div class="slicer-ov-label ${l.selected ? 'selected' : ''}" style="left:${lx.toFixed(1)}px;top:${ly.toFixed(1)}px">${esc(l.text || '')}</div>`;
      }
      if (st.activeGizmo === 'Measure' || st.activeGizmo === 'Assemble') {
        for (let i = 0; i < measures.length; i++) {
          const m = measures[i];
          if (!m) continue;
          const mx = Number(m.x) / scale;
          const my = Number(m.y) / scale;
          if (!Number.isFinite(mx) || !Number.isFinite(my)) continue;
          html += `<div class="slicer-ov-measure ${m.editable ? 'editable' : ''}" ${m.editable ? `data-ov-meas-idx="${i}"` : ''} style="left:${mx.toFixed(1)}px;top:${my.toFixed(1)}px">${esc(m.text || '')}${m.editable ? ' ✎' : ''}</div>`;
        }
      }
    }
    box.innerHTML = html;
    box.querySelectorAll('[data-ov-plate]').forEach(el => {
      el.onclick = async (e) => {
        if (e.target.closest('.sl-ov-plate-cfg')) return;
        await slicerPost('/api/slicer/project/action', { action: 'plate_select', plate: Number(el.dataset.ovPlate) });
        renderSlicerTab(true);
      };
    });
    box.querySelectorAll('.sl-ov-plate-cfg').forEach(el => {
      el.onclick = (e) => {
        e.stopPropagation();
        openSlicerPlateDialog(Number(el.dataset.ovPlateCfg));
      };
    });
    box.querySelectorAll('[data-ov-meas-idx]').forEach(el => {
      el.onclick = (e) => {
        e.stopPropagation();
        const item = measures[Number(el.dataset.ovMeasIdx)];
        if (item) openSlicerScaleAllModal(item);
      };
    });
  }

  function scheduleViewportFrame(delayMs = 20) {
    const sl = appState.slicer;
    if (sl.frameTimer) clearTimeout(sl.frameTimer);
    sl.frameTimer = setTimeout(() => {
      sl.frameTimer = null;
      fetchViewportFrame(false);
    }, delayMs);
  }

  async function slicerPost(path, body = {}) {
    const data = await apiJson(path, { method: 'POST', body: JSON.stringify(body) });
    if (data && data.state && typeof data.state === 'object') {
      appState.slicer.state = data.state;
    } else if (data && typeof data.ready === 'boolean') {
      appState.slicer.state = data;
    }
    return data;
  }

  async function loadSlicerState(autoInit = false) {
    const langQ = `lang=${encodeURIComponent(effectiveWebLang())}`;
    try {
      const st = await apiJson(`/api/slicer/state?${langQ}`);
      appState.slicer.state = st;
      if (autoInit && st.available && !st.ready && !st.starting && !st.startupError) {
        apiJson(`/api/slicer/init?${langQ}`, { method: 'POST', body: '{}' })
          .then(res => {
            appState.slicer.state = res;
            if (appState.tab === 'slicer') renderSlicerTab(true);
          })
          .catch(() => {});
      }
    } catch (e) {
      toast(S().slicerTitle || 'OrcaSlicer', e.message, 'error');
    }
    if (appState.tab === 'slicer') renderSlicerTab(true);
  }

  async function ensureSlicerAssets() {
    const sl = appState.slicer;
    const st = sl.state;
    if (!st?.ready) return;
    const webLang = effectiveWebLang();
    const langKey = st.languageKey || webLang || 'en';
    const langQ = `lang=${encodeURIComponent(webLang)}`;
    try {
      if (!sl.schema || sl.schemaLang !== langKey) {
        sl.schema = await apiJson(`/api/slicer/schema?${langQ}`);
        sl.schemaLang = langKey;
      }
      if (!sl.layout || sl.layoutLang !== langKey) {
        sl.layout = await apiJson(`/api/slicer/layout?${langQ}`);
        sl.layoutLang = langKey;
      }
    } catch (_) {}
  }

  async function promoteFullOrcaToExpertIfNeeded(cfgObj) {
    const sl = appState.slicer;
    if (sl.mode !== 'full' || sl.userPickedMode || sl.autoPromotedExpert) return false;
    if (!cfgObj || Number(cfgObj.mode ?? 2) >= 2) return false;
    sl.autoPromotedExpert = true;
    try {
      const r = await apiJson('/api/slicer/mode', { method: 'POST', body: JSON.stringify({ mode: 'expert' }) });
      if (r.state) sl.state = r.state;
      sl.fullConfigKey = '';
      sl.quickConfig = null;
      sl.fullConfig = null;
      return true;
    } catch (_) {
      return false;
    }
  }

  async function loadSlicerConfig(type, obj = null, vol = -1, range = null) {
    const sl = appState.slicer;
    const st = sl.state;
    if (!st?.ready) return null;
    const langKey = st.languageKey || 'en';
    const rangeKey = Array.isArray(range) && range.length === 2 ? `${range[0]}:${range[1]}` : '';
    const key = `${type}|${obj ?? -1}|${vol ?? -1}|${rangeKey}|${langKey}|${st.modeVersion || 0}`;
    if (obj == null && type === 'print' && sl.quickConfig && sl.fullConfigKey === key) {
      return sl.quickConfig;
    }
    if (sl.fullConfig && sl.fullConfigKey === key) {
      return sl.fullConfig;
    }
    try {
      const q = new URLSearchParams({ type });
      if (obj != null && obj >= 0) {
        q.set('obj', String(obj));
        q.set('vol', String(vol ?? -1));
        if (rangeKey) q.set('range', JSON.stringify(range));
      }
      const cfg = await apiJson(`/api/slicer/config?${q.toString()}`);
      sl.fullConfig = cfg;
      sl.fullConfigKey = key;
      if (obj == null && type === 'print') sl.quickConfig = cfg;
      return cfg;
    } catch (_) {
      return null;
    }
  }

  async function loadPresetList(type, force = false) {
    const sl = appState.slicer;
    if (!sl.state?.ready) return [];
    if (!force && Array.isArray(sl.presetLists[type]) && sl.presetLists[type].length > 0) {
      return sl.presetLists[type];
    }
    try {
      const res = await apiJson(`/api/slicer/presets?type=${encodeURIComponent(type)}`);
      sl.presetLists[type] = res.items || [];
      return sl.presetLists[type];
    } catch (_) {
      return [];
    }
  }

  function slicerValue(cfg, key, idx = 0) {
    if (!cfg?.values) return '';
    const v = cfg.values[key];
    if (v === undefined || v === null) return '';
    if (Array.isArray(v)) {
      if (v.length === 0) return '';
      return String(v[Math.max(0, Math.min(idx, v.length - 1))] ?? '');
    }
    return String(v);
  }

  function slicerIsEnabled(cfg, key, idx = 0) {
    const en = cfg?.enabled || {};
    if (`${key}#${idx}` in en) return !!en[`${key}#${idx}`];
    if (key in en) return !!en[key];
    return true;
  }

  function slicerIsVisible(cfg, key, idx = 0) {
    const vis = cfg?.visible || {};
    if (`${key}#${idx}` in vis) return !!vis[`${key}#${idx}`];
    if (key in vis) return !!vis[key];
    return true;
  }

  function slicerIsDirty(cfg, key, idx = 0) {
    const arr = cfg?.dirty || [];
    return arr.includes(key) || arr.includes(`${key}#${idx}`);
  }

  function slicerIsSysDiff(cfg, key, idx = 0) {
    const arr = cfg?.sys_diff || [];
    return arr.includes(key) || arr.includes(`${key}#${idx}`);
  }

  function slicerPrinterSummarySig() {
    const p = appState.printer || {};
    const ace = (p.aceUnitStates || []).map(u => `${u.index}:${u.status}:${(u.slots || []).map(s => `${s.index}:${s.status}:${s.material}:${s.colorCss}`).join(',')}`).join(';');
    const heads = (p.toolheads || []).map(t => `${t.index}:${t.filamentMaterial}:${t.filamentColorCss}`).join(';');
    return `${ace}|${heads}`;
  }

  function slicerViewSig(st) {
    const sl = appState.slicer;
    const rng = sl.selectedRange ? `${sl.selectedRange[0]}:${sl.selectedRange[1]}` : '';
    return `${slicerConfigSig(st)}|${sl.mode}|${sl.widePanel ? 1 : 0}|${sl.showPrinterBar ? 1 : 0}|${sl.fullTab}|${sl.fullPageIdx.print}|${sl.fullPageIdx.filament}|${sl.fullPageIdx.printer}|${sl.fullPageIdx.object}|${sl.extruderIdx}|${sl.selectedObj?.obj ?? -1}|${sl.selectedObj?.vol ?? -1}|${sl.objectLayerMode ? 1 : 0}|${rng}|${sl.gizmoTab}|${sl.gizmoCoords}|${sl.uniformScale ? 1 : 0}|${sl.gizmoFolded ? 1 : 0}|${sl.sectionOpen ? 1 : 0}|${sl.openMenu}|${sl.singleSidedScale ? 1 : 0}|${sl.imexGhost ? 'g' : ''}|${slicerPrinterSummarySig()}`;
  }

  function slicerConfigSig(st) {
    if (!st) return 'none';
    const p = st.presets || {};
    const pr = st.project || {};
    const fils = (p.filaments || []).map(f => `${f.name}:${f.color}:${f.dirty}`).join(',');
    const sel = (pr.selection || []).map(x => `${x.obj}:${x.inst}:${x.vol}`).join(',');
    const objs = (pr.objects || []).map(o => `${o.name}:${o.extruder}:${o.printable !== false}:${(o.instances || []).length}:${(o.volumes || []).map(v => `${v.name}:${v.extruder}`).join(',')}:${(o.layer_ranges || []).length}`).join(';');
    const prev = st.preview || {};
    const prevLegendSig = (prev.legend?.sections || []).map(sec =>
      `${(sec.rows || []).map(r => `${r.visible !== false ? 1 : 0}:${(r.cols || [])[0] || ''}`).join(',')};${(sec.pairs || []).map(p2 => p2.join('=')).join(',')}`
    ).join('#');
    return [
      st.available, st.ready, st.starting, st.startupError || '',
      st.hasObjects, st.currentPlate, st.canExport, st.previewShown,
      st.slicing, st.syncBusy, st.modeVersion, st.languageKey,
      st.activeGizmo || '', st.gizmoRevision || 0, !!st.cutEditing,
      !!st.assembleView, !!st.assemblePartMode, !!st.assembleAvailable,
      p.printer?.name, p.printer?.dirty, p.process?.name, p.process?.dirty, fils,
      (pr.plates || []).length, objs, sel,
      st.sliceResult?.state || '', st.sliceResult?.time || 0, st.sliceResult?.weight || 0,
      (prev.layers || []).length, (prev.layer_range || []).join(','), prev.view_type ?? '', prevLegendSig,
      (st.sliceWarnings || []).length,
      (st.asks || []).length, JSON.stringify(st.viewOptions || {}),
      JSON.stringify(st.cloud || {}), JSON.stringify(st.cloudConflict || null)
    ].join('|');
  }

  function handleSlicerAsk(asks) {
    if (!Array.isArray(asks) || asks.length === 0) return;
    const ask = asks[0];
    if (!ask || appState.slicer.askShownId === ask.id) return;
    appState.slicer.askShownId = ask.id;
    const req = ask.request || {};
    const kind = req.kind || 'message';
    const s = S();

    const reply = async (answer) => {
      appState.slicer.askShownId = null;
      closeModal();
      try {
        await apiJson('/api/slicer/ask/reply', {
          method: 'POST',
          body: JSON.stringify({ id: ask.id, answer })
        });
      } catch (_) {}
    };

    if (kind === 'message') {
      const buttons = Array.isArray(req.buttons) ? req.buttons : [{ id: 4, label: 'OK' }];
      openModal(`
        <div class="card-header"><h3 class="card-title">${esc(req.caption || 'OrcaSlicer')}</h3></div>
        <p style="white-space:pre-wrap;line-height:1.45">${esc(req.message || '')}</p>
        <div class="row" style="justify-content:flex-end;margin-top:14px">
          ${buttons.map(b => `<button class="btn ${b.id === 4 || b.id === 2 ? 'btn-primary' : ''}" data-ask-btn="${b.id}" type="button">${esc(b.label || 'OK')}</button>`).join('')}
        </div>
      `);
      document.querySelectorAll('[data-ask-btn]').forEach(btn => {
        btn.onclick = () => reply({ id: Number(btn.dataset.askBtn), dsa: false });
      });
      return;
    }

    if (kind === 'step_mesh') {
      openModal(`
        <div class="card-header"><h3 class="card-title">STEP Import</h3></div>
        <div class="col-stack">
          <div class="field"><label>Linear Deflection (0.001–0.1)</label><input class="input" id="askStepLin" type="number" step="0.001" value="${esc(req.linear ?? 0.003)}"></div>
          <div class="field"><label>Angle Deflection (0.01–1.0)</label><input class="input" id="askStepAng" type="number" step="0.01" value="${esc(req.angle ?? 0.5)}"></div>
          <label class="row"><input type="checkbox" id="askStepSplit" ${req.split ? 'checked' : ''}><span>Split compound objects</span></label>
        </div>
        <div class="row" style="justify-content:flex-end;margin-top:14px">
          <button class="btn" id="askStepCancel" type="button">${esc(s.cancel || 'Cancel')}</button>
          <button class="btn btn-primary" id="askStepOk" type="button">OK</button>
        </div>
      `);
      document.getElementById('askStepCancel').onclick = () => reply({ ok: false });
      document.getElementById('askStepOk').onclick = () => reply({
        ok: true,
        linear: Number(document.getElementById('askStepLin').value) || 0.003,
        angle: Number(document.getElementById('askStepAng').value) || 0.5,
        split: !!document.getElementById('askStepSplit').checked,
        save_default: false,
        dsa: false
      });
      return;
    }

    if (kind === 'unsaved_changes') {
      const opts = Array.isArray(req.options) ? req.options : [];
      openModal(`
        <div class="card-header"><h3 class="card-title">${esc(req.preset || 'Unsaved changes')}</h3></div>
        <div class="col-stack" style="max-height:280px;overflow:auto">
          ${opts.map(o => `<div class="slicer-param-row"><span class="slicer-param-label">${esc(o.label || o.key)}</span><span class="subtext">${esc(o.old)} → ${esc(o.new)}</span></div>`).join('')}
        </div>
        <div class="row" style="justify-content:flex-end;margin-top:14px">
          <button class="btn" id="askUcCancel" type="button">${esc(s.cancel || 'Cancel')}</button>
          <button class="btn btn-danger" id="askUcDiscard" type="button">${esc(s.slicerDiscardChanges || 'Discard')}</button>
          ${req.can_transfer ? `<button class="btn btn-primary" id="askUcTransfer" type="button">Transfer</button>` : ''}
        </div>
      `, true);
      const keys = opts.map(o => o.key);
      document.getElementById('askUcCancel').onclick = () => reply({ action: 'cancel', selected: keys, name: req.preset || '' });
      document.getElementById('askUcDiscard').onclick = () => reply({ action: 'discard', selected: keys, name: req.preset || '' });
      const trBtn = document.getElementById('askUcTransfer');
      if (trBtn) trBtn.onclick = () => reply({ action: 'transfer', selected: keys, name: req.preset || '' });
      return;
    }

    reply({});
  }

  function openSlicerZipModal(zipData) {
    const s = S();
    const entries = zipData.entries || [];
    openModal(`
      <div class="card-header">
        <h3 class="card-title">${esc(s.slicerZipTitle || 'Select models from ZIP')}</h3>
        <button class="btn btn-sm" id="zipClose" type="button">✕</button>
      </div>
      <div class="col-stack" style="max-height:320px;overflow:auto">
        ${entries.map((e, i) => `
          <label class="row" style="padding:4px 0">
            <input type="checkbox" class="zip-entry-cb" value="${esc(e)}" ${i === 0 ? 'checked' : ''}>
            <span>${esc(e)}</span>
          </label>
        `).join('')}
      </div>
      <div class="row" style="justify-content:flex-end;margin-top:14px">
        <button class="btn" id="zipCancel" type="button">${esc(s.cancel || 'Cancel')}</button>
        <button class="btn btn-primary" id="zipImportBtn" type="button">${esc(s.slicerImportSelected || 'Import selected')}</button>
      </div>
    `);
    document.getElementById('zipClose').onclick = closeModal;
    document.getElementById('zipCancel').onclick = closeModal;
    document.getElementById('zipImportBtn').onclick = async () => {
      const picked = [...document.querySelectorAll('.zip-entry-cb:checked')].map(el => el.value);
      if (picked.length === 0) return;
      closeModal();
      try {
        await slicerPost('/api/slicer/zip/import', { path: zipData.path, entries: picked });
        renderSlicerTab(true);
      } catch (e) {
        toast(s.slicerTitle || 'OrcaSlicer', e.message, 'error');
      }
    };
  }

  function openSlicerCodeModal(title, currentVal, onSave) {
    const s = S();
    openModal(`
      <div class="card-header">
        <h3 class="card-title">${esc(title)}</h3>
        <button class="btn btn-sm" id="codeClose" type="button">✕</button>
      </div>
      <textarea class="textarea" id="slicerCodeArea" style="min-height:260px;font-family:ui-monospace,monospace;font-size:12px">${esc(currentVal || '')}</textarea>
      <div class="row" style="justify-content:flex-end;margin-top:12px">
        <button class="btn" id="codeCancel" type="button">${esc(s.cancel || 'Cancel')}</button>
        <button class="btn btn-primary" id="codeSave" type="button">${esc(s.save || 'Save')}</button>
      </div>
    `, true);
    document.getElementById('codeClose').onclick = closeModal;
    document.getElementById('codeCancel').onclick = closeModal;
    document.getElementById('codeSave').onclick = () => {
      const val = document.getElementById('slicerCodeArea').value;
      closeModal();
      onSave(val);
    };
  }

  async function uploadSlicerFiles(fileList) {
    const s = S();
    if (!fileList || fileList.length === 0) return;
    for (const file of fileList) {
      const fd = new FormData();
      fd.append('file', file, file.name);
      try {
        const res = await apiJson('/api/slicer/import', { method: 'POST', body: fd });
        if (res.zip) {
          openSlicerZipModal(res);
          return;
        }
        if (res.state) {
          appState.slicer.state = res.state;
        }
      } catch (e) {
        toast(s.slicerTitle || 'OrcaSlicer', `${file.name}: ${e.message}`, 'error');
      }
    }
    appState.slicer.fullConfigKey = '';
    renderSlicerTab(true);
  }

  async function setSlicerOption(type, key, value, index = null, obj = null, vol = -1, range = null) {
    const sl = appState.slicer;
    try {
      const payload = { type, key, value };
      if (index !== null && index >= 0) payload.index = index;
      if (obj !== null && obj >= 0) {
        payload.obj = obj;
        payload.vol = vol ?? -1;
        if (Array.isArray(range) && range.length === 2) payload.range = range;
      }
      const res = await apiJson('/api/slicer/config/set', { method: 'POST', body: JSON.stringify(payload) });
      if (res.config) {
        sl.fullConfig = res.config;
        if (obj == null && type === 'print') sl.quickConfig = res.config;
      }
      if (res.state) sl.state = res.state;
      renderSlicerTab(true);
    } catch (e) {
      toast(S().slicerTitle || 'OrcaSlicer', e.message, 'error');
    }
  }

  async function resetSlicerOption(type, key, to = 'saved', obj = null, vol = -1, range = null) {
    const sl = appState.slicer;
    try {
      const payload = { type, key, to };
      if (obj !== null && obj >= 0) {
        payload.obj = obj;
        payload.vol = vol ?? -1;
        if (Array.isArray(range) && range.length === 2) payload.range = range;
      }
      const res = await apiJson('/api/slicer/config/reset', { method: 'POST', body: JSON.stringify(payload) });
      if (res.config) {
        sl.fullConfig = res.config;
        if (obj == null && type === 'print') sl.quickConfig = res.config;
      }
      if (res.state) sl.state = res.state;
      renderSlicerTab(true);
    } catch (e) {
      toast(S().slicerTitle || 'OrcaSlicer', e.message, 'error');
    }
  }

  function extractSlicerSummaryPairs(st, s) {
    const pairs = [];
    const secs = st.preview?.legend?.sections || [];
    for (const sec of secs) {
      for (const pr of (sec.pairs || [])) {
        if (Array.isArray(pr) && pr.length >= 2 && pr[0] && pr[1]) {
          pairs.push([String(pr[0]).replace(/:$/, ''), String(pr[1])]);
        }
      }
    }
    if (pairs.length === 0 && st.sliceResult?.state === 'done') {
      const sr = st.sliceResult;
      const tSec = Number(sr.time ?? sr.print_time_total_sec ?? 0);
      const wG = Number(sr.weight ?? sr.total_weight ?? 0);
      const filM = Number(sr.filament_m ?? 0);
      const cost = Number(sr.cost ?? 0);
      if (tSec > 0) {
        pairs.push([s.slicerPrintTime || 'Print time', formatDuration(tSec)]);
      }
      if (wG > 0 || filM > 0) {
        const txt = filM > 0 && wG > 0 ? `${filM.toFixed(2)} m · ${wG.toFixed(2)} g` : wG > 0 ? `${wG.toFixed(2)} g` : `${filM.toFixed(2)} m`;
        pairs.push([s.slicerFilamentUsed || 'Filament', txt]);
      }
      if (cost > 0) {
        pairs.push([s.slicerCost || 'Cost', cost.toFixed(2)]);
      }
    }
    return pairs;
  }

  function resolveSlicerOptionDef(schema, layout, opt) {
    const customDefs = layout?.custom_defs || {};
    if (opt.custom_def && Object.keys(opt.custom_def).length > 0) {
      return { ...opt.custom_def, ...(customDefs[opt.key] || {}) };
    }
    return schema?.[opt.key] || customDefs[opt.key] || null;
  }

  function resolveSlicerIdx(opt, extruder) {
    if (opt.idx == null) return 0;
    if (opt.idx === 'extruder_idx') return extruder;
    const n = Number(opt.idx);
    return Number.isFinite(n) ? n : 0;
  }

  const SLICER_MODE_RANK = { simple: 0, advanced: 1, expert: 2, develop: 3 };
  const SLICER_MODE_NAMES = ['simple', 'advanced', 'expert', 'develop'];

  function expandLayoutLines(lines, lists) {
    const out = [];
    for (const l of (lines || [])) {
      if (l.expand && Array.isArray(l.template)) {
        const keys = lists?.[l.expand] || [];
        for (const k of keys) {
          for (const t of l.template) {
            out.push({ ...t, option: k });
          }
        }
      } else {
        out.push(l);
      }
    }
    return out;
  }

  function buildSlicerRowModel(line, cfg, schema, layout, extruder, search) {
    if (!line) return null;
    if (line.separator) {
      return search ? null : { sep: true };
    }
    const mode = cfg.mode ?? 2;
    if (line.custom) {
      const ck = line.custom;
      if (ck === 'widget:Modes' && slicerValue(cfg, 'is_imex', 0) !== '1') return null;
      const d = schema?.[ck] || layout?.custom_defs?.[ck] || null;
      if (d && (SLICER_MODE_RANK[d.mode || 'simple'] ?? 0) > mode) return null;
      if (!slicerIsVisible(cfg, ck, 0)) return null;
      const label = line.label || cfg.labels?.[ck] || d?.label || ck;
      const tooltip = line.tooltip || d?.tooltip || '';
      if (search) {
        const hay = `${label} ${ck} ${tooltip}`.toLowerCase();
        if (!hay.includes(search.toLowerCase())) return null;
      }
      return { customKey: ck, label, tooltip, customDef: d, dirty: slicerIsDirty(cfg, ck, 0) };
    }
    const shown = (o) => {
      const d = resolveSlicerOptionDef(schema, layout, o);
      if (!d) return false;
      const rank = SLICER_MODE_RANK[d.mode || 'simple'] ?? 0;
      if (rank > mode) return false;
      if (!(o.key in (cfg.values || {})) && !o.custom_def && !(o.key in (layout?.custom_defs || {}))) return false;
      return slicerIsVisible(cfg, o.key, resolveSlicerIdx(o, extruder));
    };

    let options = [];
    let label = '';
    let tooltip = '';
    let overrideFlag = false;

    if (Array.isArray(line.options)) {
      options = line.options.filter(shown);
      if (options.length === 0) return null;
      label = line.label || '';
      tooltip = line.tooltip || (line.tooltip_of && schema?.[line.tooltip_of]?.tooltip) || '';
    } else if (line.option) {
      const opt = { key: line.option, idx: line.idx ?? null, custom_def: line.custom_def || null, overrides: line };
      if (!shown(opt)) return null;
      const d = resolveSlicerOptionDef(schema, layout, opt);
      options = [opt];
      label = line.label || cfg.labels?.[opt.key] || d?.label || d?.full_label || opt.key;
      tooltip = line.tooltip || d?.tooltip || '';
      overrideFlag = !!line.override;
    } else {
      return null;
    }

    if (search) {
      const q = search.toLowerCase().trim();
      const aliases = {
        'počet stěn': 'wall_loops',
        'pocet sten': 'wall_loops',
        'stěny': 'wall_loops',
        'steny': 'wall_loops',
        'vzor výplně': 'sparse_infill_pattern',
        'vzor vypln': 'sparse_infill_pattern',
        'typ výplně': 'sparse_infill_pattern',
        'typ vypln': 'sparse_infill_pattern',
        'hustota výplně': 'sparse_infill_density',
        'vrstva': 'layer_height'
      };
      const extraKeys = Object.entries(aliases)
        .filter(([k]) => q.includes(k) || k.includes(q))
        .map(([, v]) => v);
      const hay = `${label} ${tooltip} ${options.map(o => `${o.key} ${schema?.[o.key]?.label || ''} ${schema?.[o.key]?.full_label || ''} ${schema?.[o.key]?.tooltip || ''}`).join(' ')}`.toLowerCase();
      const extraMatch = extraKeys.some(ek => options.some(o => o.key.includes(ek)));
      if (!hay.includes(q) && !extraMatch) return null;
    }
    return { options, label, tooltip, overrideFlag };
  }

  function buildSlicerVisiblePages(tabType, cfg, schema, layout, extruder, isObjectTarget) {
    if (!cfg || !layout) return [];
    const flavor = slicerValue(cfg, 'gcode_flavor', 0);
    const marlin = ['marlin', 'marlin2', 'klipper', 'reprapfirmware', 'repetier'].includes(flavor);
    const basePages = layout[tabType] || [];
    const pages = isObjectTarget
      ? [{
          title: 'Frequent',
          rawTitle: 'Frequent',
          groups: [{
            title: '',
            lines: ['layer_height', 'sparse_infill_density', 'wall_loops', 'enable_support'].map(k => ({ option: k }))
          }]
        }, ...basePages]
      : basePages;
    return pages.filter(p => {
      if (p.marlin_only && !marlin) return false;
      return (p.groups || []).some(g =>
        expandLayoutLines(g.lines, layout.lists).some(ln => {
          const r = buildSlicerRowModel(ln, cfg, schema, layout, extruder, '');
          return r && !r.sep;
        })
      );
    });
  }

  function renderSlicerParamControlHtml(opt, cfg, schema, layout, extruder, showSubLabel = false) {
    const d = resolveSlicerOptionDef(schema, layout, opt) || {};
    const idx = resolveSlicerIdx(opt, extruder);
    const raw = cfg.values?.[opt.key];
    const isVec = Array.isArray(raw);
    const setIdx = isVec ? idx : -1;
    const val = slicerValue(cfg, opt.key, idx) || (d.default ?? '');
    const isNil = val === 'nil';
    const disabled = !slicerIsEnabled(cfg, opt.key, idx) || !!d.readonly || isNil;
    const disAttr = disabled ? 'disabled' : '';
    const type = d.type || '';
    const gui = opt.overrides?.gui_type || d.gui_type || '';
    const side = opt.overrides?.sidetext || d.sidetext || '';
    const dataAttrs = `data-opt-key="${esc(opt.key)}" data-opt-idx="${setIdx}"`;
    const subLbl = showSubLabel ? (opt.overrides?.label || d.label || opt.key) : '';
    const wrap = (ctrlHtml) => showSubLabel
      ? `<div class="slicer-multi-opt"><span class="slicer-multi-opt-label">${esc(subLbl)}</span><div class="row" style="gap:4px">${ctrlHtml}</div></div>`
      : ctrlHtml;

    if (type === 'bool' || type === 'bools') {
      const checked = val === '1' || val === 'true';
      return wrap(`<input type="checkbox" class="sl-opt-bool" ${dataAttrs} ${checked ? 'checked' : ''} ${disAttr}>`);
    }

    if (type === 'enum' || type === 'enums') {
      const allVals = d.enum_values || [];
      const labels = d.enum_labels && d.enum_labels.length ? d.enum_labels : allVals;
      const allowed = cfg.enums?.[opt.key];
      const opts = allVals.map((v, i) => ({ v, l: labels[i] ?? v }))
        .filter(it => !Array.isArray(allowed) || allowed.includes(it.v));
      return wrap(`
        <select class="select sl-opt-select" ${dataAttrs} ${disAttr}>
          ${opts.map(it => `<option value="${esc(it.v)}" ${it.v === val ? 'selected' : ''}>${esc(it.l)}</option>`).join('')}
        </select>
        ${side ? `<span class="slicer-unit">${esc(side)}</span>` : ''}
      `);
    }

    if (gui === 'i_enum_open' || gui === 'f_enum_open' || gui === 'select_open') {
      const allVals = d.enum_values || [];
      const labels = d.enum_labels && d.enum_labels.length ? d.enum_labels : allVals;
      return wrap(`
        <div class="row" style="gap:4px;flex-wrap:nowrap">
          ${allVals.length > 0 ? `
            <select class="select sl-opt-open-sel" ${dataAttrs} ${disAttr} style="width:28px;min-width:28px;padding:4px 2px" title="▾">
              <option value="">▾</option>
              ${allVals.map((v, i) => `<option value="${esc(v)}" ${v === val ? 'selected' : ''}>${esc(labels[i] ?? v)}</option>`).join('')}
            </select>
          ` : ''}
          <input class="input sl-opt-input" ${dataAttrs} data-opt-vec="0" value="${esc(isNil ? 'N/A' : val)}" ${disAttr} style="max-width:118px">
          ${side ? `<span class="slicer-unit">${esc(side)}</span>` : ''}
        </div>
      `);
    }

    if (gui === 'plugin_picker') {
      const items = Array.isArray(raw) ? raw.filter(Boolean) : [];
      return wrap(`
        <div class="col-stack" style="gap:4px;width:100%">
          ${items.map((nm, pIdx) => `
            <div class="row" style="gap:4px">
              <span class="chip" style="flex:1">${esc(nm)}</span>
              <button class="btn btn-sm sl-plugin-rem" data-plugin-key="${esc(opt.key)}" data-plugin-idx="${pIdx}" ${disAttr} type="button">✕</button>
            </div>
          `).join('')}
          <button class="btn btn-sm sl-plugin-add" data-plugin-key="${esc(opt.key)}" ${disAttr} type="button">+ ${esc(S().slicerAddModel || 'Add')}</button>
        </div>
      `);
    }

    if (gui === 'plugin_config') {
      let cnt = 0;
      try { const a = JSON.parse(val || '[]'); if (Array.isArray(a)) cnt = a.length; } catch (_) {}
      return wrap(`<button class="btn btn-sm sl-plugin-cfg" ${dataAttrs} data-opt-val="${esc(val)}" ${disAttr} type="button">${esc(S().slicerConfigure || 'Configure')}${cnt ? ` (${cnt})` : '…'}</button>`);
    }

    if (gui === 'color' || opt.key.endsWith('_colour') || opt.key.endsWith('_color')) {
      const hex = /^#[0-9a-fA-F]{6}/.test(val) ? val.slice(0, 7) : '#009688';
      return wrap(`
        <label class="slicer-color-btn" style="background:${esc(hex)}">
          <input type="color" class="sl-opt-color" ${dataAttrs} value="${esc(hex)}" ${disAttr}>
        </label>
      `);
    }

    const isCode = !!(opt.overrides?.is_code || d.is_code || d.multiline || opt.overrides?.multiline);
    if (isCode) {
      const preview = String(val || '').trim();
      return wrap(`
        <div class="col-stack" style="gap:4px;width:100%">
          <div class="slicer-code-preview sl-opt-code" ${dataAttrs} data-opt-label="${esc(opt.overrides?.label || d.label || opt.key)}" data-opt-val="${esc(val)}">${esc(preview || '—')}</div>
        </div>
      `);
    }

    const dispVal = (isVec && opt.idx == null && (type === 'points' || type === 'point' || type === 'point3'))
      ? raw.join(', ')
      : (isNil ? 'N/A' : val);

    return wrap(`
      <input class="input sl-opt-input" ${dataAttrs} data-opt-vec="${isVec && opt.idx == null && (type === 'points' || type === 'point' || type === 'point3') ? '1' : '0'}" value="${esc(dispVal)}" ${disAttr}>
      ${side ? `<span class="slicer-unit">${esc(side)}</span>` : ''}
    `);
  }

  async function openSlicerPrefsModal() {
    const s = S();
    let st;
    try {
      st = await apiJson('/api/slicer/prefs');
    } catch (e) {
      toast(s.slicerPrefsBtn || 'Preferences', e.message, 'error');
      return;
    }
    let activeTab = 0;
    const render = () => {
      const tabs = st.tabs || [];
      if (activeTab >= tabs.length) activeTab = 0;
      const curTab = tabs[activeTab] || { items: [] };
      const rowsHtml = (curTab.items || []).map((it, idx) => {
        const kind = it.kind || '';
        const key = it.key || '';
        if (kind === 'title') {
          return `<div class="slicer-group-title" style="margin-top:8px">${esc(it.label || '')}</div>`;
        }
        let ctrl = '';
        if (kind === 'checkbox' || kind === 'darkmode') {
          const on = it.value === 'true' || it.value === '1' || it.value === true;
          ctrl = `<input type="checkbox" class="sl-pref-check" data-pref-idx="${idx}" ${on ? 'checked' : ''}>`;
        } else if (kind === 'combobox' || kind === 'language' || kind === 'loglevel') {
          const opts = it.options || [];
          const vals = it.values || [];
          const cur = String(it.value ?? '');
          ctrl = `<select class="select sl-pref-sel" data-pref-idx="${idx}">` + opts.map((op, i) => {
            const v = kind === 'language' ? op.value : (vals[i] ?? String(i));
            const l = kind === 'language' ? op.label : op;
            const sel = v === cur || (kind === 'loglevel' && String(i) === cur);
            return `<option value="${esc(v)}" ${sel ? 'selected' : ''}>${esc(l)}</option>`;
          }).join('') + `</select>`;
        } else if (kind === 'backup' || kind === 'auto_reslice') {
          ctrl = `
            <div class="row" style="gap:6px">
              <input type="checkbox" class="sl-pref-check" data-pref-idx="${idx}" ${it.value ? 'checked' : ''}>
              <input class="input sl-pref-interval" data-pref-idx="${idx}" value="${esc(it.interval ?? '')}" style="width:76px" ${it.value ? '' : 'disabled'}>
              ${it.side ? `<span class="slicer-unit">${esc(it.side)}</span>` : ''}
            </div>
          `;
        } else if (kind === 'button') {
          ctrl = `<button class="btn btn-sm sl-pref-btn" data-pref-idx="${idx}" type="button">${esc(it.button || 'OK')}</button>`;
        } else {
          ctrl = `<div class="row" style="gap:4px"><input class="input sl-pref-input" data-pref-idx="${idx}" value="${esc(it.value ?? '')}" style="max-width:160px">${it.side ? `<span class="slicer-unit">${esc(it.side)}</span>` : ''}</div>`;
        }
        return `
          <div class="slicer-param-row" title="${esc(it.tooltip || '')}">
            <div class="slicer-param-label">${esc(it.label || key)}</div>
            <div class="slicer-param-ctrl">${ctrl}</div>
          </div>
        `;
      }).join('');

      openModal(`
        <div class="card-header">
          <h3 class="card-title">${esc(st.title || s.slicerPrefsBtn || 'Preferences')}</h3>
          <button class="btn btn-sm" id="slPrefClose" type="button">✕</button>
        </div>
        <div class="slicer-pref-layout">
          <div class="col-stack" style="gap:4px">
            ${tabs.map((t, i) => `<button class="btn btn-sm ${i === activeTab ? 'btn-primary' : ''}" data-pref-tab="${i}" type="button" style="justify-content:flex-start">${esc(t.tab || `Tab ${i + 1}`)}</button>`).join('')}
          </div>
          <div class="col-stack" style="max-height:58vh;overflow:auto;gap:4px">${rowsHtml}</div>
        </div>
      `, true);

      document.getElementById('slPrefClose').onclick = closeModal;
      document.querySelectorAll('[data-pref-tab]').forEach(el => {
        el.onclick = () => { activeTab = Number(el.dataset.prefTab); render(); };
      });
      const sendPref = async (payload) => {
        try {
          const res = await apiJson('/api/slicer/prefs', { method: 'POST', body: JSON.stringify(payload) });
          if (res.prefs) st = res.prefs;
          if (res.state) appState.slicer.state = res.state;
          if (payload.kind === 'language') {
            invalidateSlicerTranslationCaches();
          } else {
            appState.slicer.fullConfigKey = '';
          }
          render();
          if (appState.tab === 'slicer') renderSlicerTab(true);
        } catch (e) {
          toast(s.slicerPrefsBtn || 'Preferences', e.message, 'error');
        }
      };
      document.querySelectorAll('.sl-pref-check').forEach(el => {
        el.onchange = () => {
          const it = curTab.items[Number(el.dataset.prefIdx)];
          if (!it) return;
          if (it.kind === 'darkmode') sendPref({ kind: 'darkmode', value: el.checked ? '1' : '0' });
          else if (it.kind === 'backup' || it.kind === 'auto_reslice') sendPref({ kind: it.kind, value: el.checked });
          else sendPref({ key: it.key, value: el.checked });
        };
      });
      document.querySelectorAll('.sl-pref-sel').forEach(el => {
        el.onchange = () => {
          const it = curTab.items[Number(el.dataset.prefIdx)];
          if (!it) return;
          if (it.kind === 'language' || it.kind === 'loglevel') sendPref({ kind: it.kind, value: el.value });
          else sendPref({ key: it.key, value: el.value });
        };
      });
      document.querySelectorAll('.sl-pref-input').forEach(el => {
        el.onchange = () => {
          const it = curTab.items[Number(el.dataset.prefIdx)];
          if (!it) return;
          sendPref({ key: it.key, value: el.value.replace(',', '.') });
        };
      });
      document.querySelectorAll('.sl-pref-interval').forEach(el => {
        el.onchange = () => {
          const it = curTab.items[Number(el.dataset.prefIdx)];
          if (!it) return;
          sendPref({ kind: it.kind, interval: el.value.replace(/\D+/g, '') });
        };
      });
      document.querySelectorAll('.sl-pref-btn').forEach(el => {
        el.onclick = () => {
          const it = curTab.items[Number(el.dataset.prefIdx)];
          if (!it) return;
          const payload = { kind: 'button' };
          if (it.clear) payload.clear = it.clear;
          if (it.erase) payload.erase = it.erase;
          sendPref(payload);
        };
      });
    };
    render();
  }

  async function openSlicerHostModal() {
    const s = S();
    let st;
    try {
      st = await apiJson('/api/slicer/printhost', { method: 'POST', body: JSON.stringify({ action: 'open' }) });
    } catch (e) {
      toast(s.slicerHostBtn || 'Host', e.message, 'error');
      return;
    }
    const render = () => {
      const fields = (st.fields || []).filter(f => f.shown !== false);
      const btns = st.buttons || {};
      const showTest = btns.test?.shown !== false;
      openModal(`
        <div class="card-header">
          <h3 class="card-title">${esc(st.title || s.slicerHostBtn || 'Printer Connection')}</h3>
          <button class="btn btn-sm" id="slHostCloseX" type="button">✕</button>
        </div>
        <div class="col-stack" style="max-height:60vh;overflow:auto;gap:8px">
          <div class="field">
            <label>${esc(st.name_label || 'Physical printer')}</label>
            <input class="input" id="slHostName" value="${esc(st.name || '')}">
          </div>
          ${st.valid ? `<div class="banner-warn">${esc(st.valid)}</div>` : ''}
          ${fields.map((f, i) => {
            const dis = f.enabled === false ? 'disabled' : '';
            if (f.kind === 'choice') {
              const opts = f.options || [];
              return `<div class="slicer-param-row"><span class="slicer-param-label">${esc(f.label || f.key)}</span><select class="select sl-host-fld" data-host-idx="${i}" ${dis}>${opts.map((o, oi) => `<option value="${oi}" ${oi === Number(f.value) ? 'selected' : ''}>${esc(o)}</option>`).join('')}</select></div>`;
            }
            if (f.kind === 'check') {
              return `<label class="slicer-param-row"><span class="slicer-param-label">${esc(f.label || f.key)}</span><input type="checkbox" class="sl-host-fld" data-host-idx="${i}" ${f.value ? 'checked' : ''} ${dis}></label>`;
            }
            return `<div class="slicer-param-row"><span class="slicer-param-label">${esc(f.label || f.key)}</span><input class="input sl-host-fld" data-host-idx="${i}" value="${esc(f.value ?? '')}" ${dis} style="max-width:240px"></div>`;
          }).join('')}
        </div>
        <div class="row-between" style="margin-top:12px">
          <div class="row" style="gap:6px">
            ${showTest ? `<button class="btn btn-sm" id="slHostTest" type="button">${esc(btns.test?.label || 'Test')}</button>` : ''}
          </div>
          <div class="row" style="gap:6px">
            <button class="btn" id="slHostCancel" type="button">${esc(s.cancel || 'Cancel')}</button>
            <button class="btn btn-primary" id="slHostOk" type="button" ${btns.ok?.enabled === false ? 'disabled' : ''}>${esc(btns.ok?.label || 'OK')}</button>
          </div>
        </div>
      `, true);
      const doClose = async (ok) => {
        try {
          const r = await apiJson('/api/slicer/printhost', { method: 'POST', body: JSON.stringify({ action: ok ? 'ok' : 'close' }) });
          if (r.state) appState.slicer.state = r.state;
        } catch (_) {}
        closeModal();
        if (appState.tab === 'slicer') renderSlicerTab(true);
      };
      document.getElementById('slHostCloseX').onclick = () => doClose(false);
      document.getElementById('slHostCancel').onclick = () => doClose(false);
      document.getElementById('slHostOk').onclick = () => doClose(true);
      const setField = async (key, value) => {
        try {
          st = await apiJson('/api/slicer/printhost', { method: 'POST', body: JSON.stringify({ action: 'set', key, value }) });
          render();
        } catch (e) { toast(s.slicerHostBtn || 'Host', e.message, 'error'); }
      };
      document.getElementById('slHostName').onchange = (e) => setField('name', e.target.value);
      document.querySelectorAll('.sl-host-fld').forEach(el => {
        el.onchange = () => {
          const f = fields[Number(el.dataset.hostIdx)];
          if (!f) return;
          const val = f.kind === 'check' ? el.checked : (f.kind === 'choice' ? Number(el.value) : el.value);
          setField(f.key, val);
        };
      });
      const testBtn = document.getElementById('slHostTest');
      if (testBtn) {
        testBtn.onclick = async () => {
          try {
            await apiJson('/api/slicer/printhost', { method: 'POST', body: JSON.stringify({ action: 'test' }) });
            toast(s.slicerHostBtn || 'Host', 'OK', 'success');
          } catch (e) { toast(s.slicerHostBtn || 'Host', e.message, 'error'); }
        };
      }
    };
    render();
  }

  async function openSlicerCalibModal(kind) {
    const s = S();
    let form;
    const values = {};
    let enabledMap = {};
    try {
      form = await apiJson('/api/slicer/calib', { method: 'POST', body: JSON.stringify({ action: 'dialog', kind }) });
      for (const f of (form.fields || [])) {
        if (f.key !== undefined) values[f.key] = f.value;
      }
      if (kind === 'pa') {
        const up = await apiJson('/api/slicer/calib', { method: 'POST', body: JSON.stringify({ action: 'update', kind, values }) });
        Object.assign(values, up.values || {});
        enabledMap = up.enabled || {};
      }
    } catch (e) {
      toast(s.slicerCalibBtn || 'Calibration', e.message, 'error');
      return;
    }
    const render = () => {
      openModal(`
        <div class="card-header">
          <h3 class="card-title">${esc(form.title || s.slicerCalibBtn || 'Calibration')}</h3>
          <button class="btn btn-sm" id="slCalibClose" type="button">✕</button>
        </div>
        <div class="col-stack" style="max-height:60vh;overflow:auto;gap:8px">
          ${(form.fields || []).map((f, idx) => {
            const k = f.key;
            const dis = (k && enabledMap[k] === false) ? 'disabled' : '';
            if (f.kind === 'note') return `<div class="subtext">${esc(f.label || '')}</div>`;
            if (f.kind === 'check') {
              return `<label class="slicer-param-row"><span class="slicer-param-label">${esc(f.label || k)}</span><input type="checkbox" class="sl-cal-fld" data-cal-idx="${idx}" ${values[k] ? 'checked' : ''} ${dis}></label>`;
            }
            if (f.kind === 'radio') {
              const opts = f.options || [];
              return `<div class="col-stack" style="gap:4px"><strong>${esc(f.label || k)}</strong><div class="row" style="flex-wrap:wrap;gap:10px">${opts.map((o, oi) => `<label class="row" style="gap:4px"><input type="radio" name="cal_${esc(k)}" class="sl-cal-rad" data-cal-key="${esc(k)}" value="${oi}" ${Number(values[k]) === oi ? 'checked' : ''}><span>${esc(o)}</span></label>`).join('')}</div></div>`;
            }
            return `<div class="slicer-param-row"><span class="slicer-param-label">${esc(f.label || k)}</span><div class="row" style="gap:4px"><input class="input sl-cal-fld" data-cal-idx="${idx}" value="${esc(values[k] ?? '')}" ${dis} style="max-width:140px">${f.unit ? `<span class="slicer-unit">${esc(f.unit)}</span>` : ''}</div></div>`;
          }).join('')}
        </div>
        <div class="row-between" style="margin-top:12px">
          ${form.wiki ? `<a class="btn btn-sm" href="${esc(form.wiki)}" target="_blank" rel="noopener">${esc(form.wiki_label || 'Wiki')} ↗</a>` : '<span></span>'}
          <div class="row" style="gap:6px">
            <button class="btn" id="slCalibCancel" type="button">${esc(s.cancel || 'Cancel')}</button>
            <button class="btn btn-primary" id="slCalibRun" type="button">${esc(form.ok || 'OK')}</button>
          </div>
        </div>
      `, true);
      document.getElementById('slCalibClose').onclick = closeModal;
      document.getElementById('slCalibCancel').onclick = closeModal;
      document.querySelectorAll('.sl-cal-fld').forEach(el => {
        el.onchange = () => {
          const f = form.fields[Number(el.dataset.calIdx)];
          if (!f) return;
          values[f.key] = f.kind === 'check' ? el.checked : el.value;
        };
      });
      document.querySelectorAll('.sl-cal-rad').forEach(el => {
        el.onchange = async () => {
          const k = el.dataset.calKey;
          values[k] = Number(el.value);
          if ((kind === 'pa' && (k === 'method' || k === 'extruder_type')) || (kind === 'temp' && k === 'filament_type')) {
            try {
              const up = await apiJson('/api/slicer/calib', { method: 'POST', body: JSON.stringify({ action: 'update', kind, values }) });
              Object.assign(values, up.values || {});
              enabledMap = up.enabled || {};
              render();
            } catch (_) {}
          }
        };
      });
      document.getElementById('slCalibRun').onclick = async () => {
        try {
          const r = await apiJson('/api/slicer/calib', { method: 'POST', body: JSON.stringify({ action: 'run', kind, values }) });
          if (r.state) appState.slicer.state = r.state;
          closeModal();
          renderSlicerTab(true);
        } catch (e) { toast(s.slicerCalibBtn || 'Calibration', e.message, 'error'); }
      };
    };
    render();
  }

  async function openSlicerCloudModal() {
    const s = S();
    const sl = appState.slicer;
    let cloudState = sl.state?.cloud || {};
    let conflict = sl.state?.cloudConflict || null;
    let loginData = null;
    let busy = false;
    let errText = '';
    let infoText = '';
    let emailVal = '';
    let passVal = '';
    let mfaStep = false;
    let mfaCode = '';
    let cbVal = '';

    try {
      const stRes = await apiJson('/api/slicer/cloud');
      if (stRes.state) sl.state = stRes.state;
      cloudState = stRes.cloud || stRes.state?.cloud || {};
      conflict = stRes.cloudConflict || stRes.state?.cloudConflict || null;
      if (!cloudState.logged_in) {
        loginData = await apiJson('/api/slicer/cloud', { method: 'POST', body: JSON.stringify({ action: 'login_start' }) });
        if (loginData.state) sl.state = loginData.state;
      }
    } catch (e) {
      toast(s.slicerCloudTitle || 'Orca Cloud', e.message, 'error');
      return;
    }

    const cancelPendingLogin = async () => {
      if (!cloudState.logged_in) {
        try { await apiJson('/api/slicer/cloud', { method: 'POST', body: JSON.stringify({ action: 'login_cancel' }) }); } catch (_) {}
      }
      closeModal();
    };

    const syncLocalPresetsAfterCloud = (res) => {
      if (res?.state) sl.state = res.state;
      cloudState = res?.cloud || res?.state?.cloud || cloudState;
      conflict = res?.cloudConflict ?? res?.state?.cloudConflict ?? null;
      sl.presetLists = {};
      sl.fullConfigKey = '';
    };

    const render = () => {
      const loggedIn = !!cloudState.logged_in;
      const oauthUrls = loginData?.oauthUrls || {};
      const providers = [
        ['google', 'Google'],
        ['github', 'GitHub'],
        ['apple', 'Apple'],
        ['facebook', 'Facebook']
      ].filter(([k]) => !!oauthUrls[k]);

      openModal(`
        <div class="card-header">
          <h3 class="card-title">☁ ${esc(s.slicerCloudTitle || 'Orca Cloud — Profile Sync')}</h3>
          <button class="btn btn-sm" id="slCloudModalClose" type="button" ${busy ? 'disabled' : ''}>✕</button>
        </div>
        <div class="col-stack" style="gap:10px">
          <div class="subtext">${esc(s.slicerCloudScopeNote || '')}</div>
          ${errText ? `<div class="banner-error">${esc(errText)}</div>` : ''}
          ${infoText ? `<div class="banner-info">${esc(infoText)}</div>` : ''}
          ${conflict ? `
            <div class="banner-warn col-stack" style="gap:8px">
              <strong>${esc(s.slicerCloudConflictTitle || 'Orca Cloud Sync Conflict')}</strong>
              <div>${esc(conflict.text || '')}</div>
              <div class="row" style="gap:6px;flex-wrap:wrap">
                <button class="btn btn-sm btn-primary" id="slCloudModalPull" type="button" ${busy ? 'disabled' : ''}>${esc(s.slicerCloudPull || 'Pull from cloud')}</button>
                <button class="btn btn-sm btn-danger" id="slCloudModalPush" type="button" ${busy ? 'disabled' : ''}>${esc(s.slicerCloudPush || 'Force push local')}</button>
              </div>
            </div>
          ` : ''}

          ${loggedIn ? `
            <div class="card-inset row-between" style="gap:10px;flex-wrap:wrap">
              <div class="row" style="gap:10px">
                ${cloudState.avatar && /^https?:\/\//i.test(cloudState.avatar) ? `<img src="${esc(cloudState.avatar)}" alt="" style="width:36px;height:36px;border-radius:50%;object-fit:cover">` : ''}
                <div class="col-stack" style="gap:2px">
                  <strong>${esc(cloudState.name || cloudState.user_id || 'Orca Cloud')}</strong>
                  <span class="subtext">${esc(s.slicerCloudConnected || 'Signed in')}${cloudState.user_id ? ` • ${esc(cloudState.user_id)}` : ''}</span>
                </div>
              </div>
              <span class="chip chip-success">${esc(s.slicerCloudConnected || 'Signed in')}</span>
            </div>

            <label class="row" style="gap:8px;cursor:pointer">
              <input type="checkbox" id="slCloudAutoSyncChk" ${cloudState.sync ? 'checked' : ''} ${busy ? 'disabled' : ''}>
              <span>${esc(s.slicerCloudAutoSync || 'Auto-sync user presets')}</span>
            </label>

            <div class="row-between" style="gap:8px;flex-wrap:wrap;margin-top:4px">
              <button class="btn btn-danger" id="slCloudLogoutBtn" type="button" ${busy ? 'disabled' : ''}>${esc(s.slicerCloudLogout || 'Sign out')}</button>
              <button class="btn btn-primary" id="slCloudSyncNowBtn" type="button" ${busy ? 'disabled' : ''}>${busy ? (s.loading || '...') : (s.slicerCloudSyncNow || 'Sync now')}</button>
            </div>
          ` : `
            ${mfaStep ? `
              <div class="card-inset col-stack" style="gap:8px">
                <div class="field">
                  <label>${esc(s.slicerCloudMfaCode || '2FA Code (TOTP)')}</label>
                  <input class="input" id="slCloudMfaInput" type="text" inputmode="numeric" autocomplete="one-time-code" value="${esc(mfaCode)}" placeholder="123456" ${busy ? 'disabled' : ''}>
                </div>
                <div class="row-between" style="gap:8px">
                  <button class="btn" id="slCloudMfaBackBtn" type="button" ${busy ? 'disabled' : ''}>${esc(s.slicerBack || 'Back')}</button>
                  <button class="btn btn-primary" id="slCloudMfaSubmitBtn" type="button" ${busy ? 'disabled' : ''}>${esc(s.slicerCloudMfaVerify || 'Verify 2FA Code')}</button>
                </div>
              </div>
            ` : `
              <form id="slCloudEmailForm" class="card-inset col-stack" style="gap:8px">
                <div class="field">
                  <label>${esc(s.slicerCloudEmail || 'Email')}</label>
                  <input class="input" id="slCloudEmailInput" type="email" autocomplete="username" value="${esc(emailVal)}" ${busy ? 'disabled' : ''}>
                </div>
                <div class="field">
                  <label>${esc(s.slicerCloudPassword || 'Password')}</label>
                  <input class="input" id="slCloudPassInput" type="password" autocomplete="current-password" value="${esc(passVal)}" ${busy ? 'disabled' : ''}>
                </div>
                <div class="row" style="justify-content:flex-end">
                  <button class="btn btn-primary" id="slCloudEmailBtn" type="submit" ${busy ? 'disabled' : ''}>${busy ? (s.loading || '...') : (s.slicerCloudSignInEmail || 'Sign in with Email')}</button>
                </div>
              </form>

              ${providers.length ? `
                <div class="card-inset col-stack" style="gap:8px">
                  <strong>${esc(s.slicerCloudOAuthTitle || 'Or sign in via browser (OAuth)')}</strong>
                  <div class="subtext">${esc(s.slicerCloudOAuthStep1 || '')}</div>
                  <div class="row" style="gap:6px;flex-wrap:wrap">
                    ${providers.map(([k, lbl]) => `<button class="btn btn-sm sl-cloud-oauth-btn" data-oauth-url="${esc(oauthUrls[k])}" type="button" ${busy ? 'disabled' : ''}>${esc(lbl)} ↗</button>`).join('')}
                  </div>
                  <div class="subtext">${esc(s.slicerCloudOAuthStep2 || '')}</div>
                  <div class="row" style="gap:6px">
                    <input class="input" id="slCloudCbInput" type="text" style="flex:1" value="${esc(cbVal)}" placeholder="${esc(s.slicerCloudCallbackPlaceholder || 'http://localhost:.../callback?code=...')}" ${busy ? 'disabled' : ''}>
                    <button class="btn btn-sm btn-primary" id="slCloudCbBtn" type="button" ${busy ? 'disabled' : ''}>${esc(s.slicerCloudCompleteLogin || 'Complete sign-in')}</button>
                  </div>
                </div>
              ` : ''}
            `}
          `}
        </div>
      `, true);

      document.getElementById('slCloudModalClose').onclick = cancelPendingLogin;

      if (conflict) {
        const resolveModalConflict = async (mode) => {
          busy = true; errText = ''; render();
          try {
            const res = await apiJson('/api/slicer/cloud', { method: 'POST', body: JSON.stringify({ action: 'conflict', id: conflict.id, mode }) });
            syncLocalPresetsAfterCloud(res);
            busy = false; render(); renderSlicerTab(true);
          } catch (e) { busy = false; errText = e.message; render(); }
        };
        const pullBtn = document.getElementById('slCloudModalPull');
        const pushBtn = document.getElementById('slCloudModalPush');
        if (pullBtn) pullBtn.onclick = () => resolveModalConflict(0);
        if (pushBtn) pushBtn.onclick = () => resolveModalConflict(1);
      }

      if (loggedIn) {
        document.getElementById('slCloudAutoSyncChk').onchange = async (ev) => {
          busy = true; errText = ''; render();
          try {
            const res = await apiJson('/api/slicer/cloud', { method: 'POST', body: JSON.stringify({ action: 'set_auto_sync', enabled: !!ev.target.checked }) });
            syncLocalPresetsAfterCloud(res);
            busy = false; render(); renderSlicerTab(true);
          } catch (e) { busy = false; errText = e.message; render(); }
        };
        document.getElementById('slCloudSyncNowBtn').onclick = async () => {
          busy = true; errText = ''; infoText = ''; render();
          try {
            const res = await apiJson('/api/slicer/cloud', { method: 'POST', body: JSON.stringify({ action: 'sync' }) });
            syncLocalPresetsAfterCloud(res);
            infoText = 'OK';
            busy = false; render(); renderSlicerTab(true);
          } catch (e) { busy = false; errText = e.message; render(); }
        };
        document.getElementById('slCloudLogoutBtn').onclick = async () => {
          busy = true; errText = ''; infoText = ''; render();
          try {
            const res = await apiJson('/api/slicer/cloud', { method: 'POST', body: JSON.stringify({ action: 'logout' }) });
            syncLocalPresetsAfterCloud(res);
            loginData = await apiJson('/api/slicer/cloud', { method: 'POST', body: JSON.stringify({ action: 'login_start' }) });
            busy = false; render(); renderSlicerTab(true);
          } catch (e) { busy = false; errText = e.message; render(); }
        };
      } else if (mfaStep) {
        const mfaIn = document.getElementById('slCloudMfaInput');
        mfaIn.oninput = () => { mfaCode = mfaIn.value; };
        document.getElementById('slCloudMfaBackBtn').onclick = () => { mfaStep = false; mfaCode = ''; errText = ''; render(); };
        document.getElementById('slCloudMfaSubmitBtn').onclick = async () => {
          mfaCode = mfaIn.value.trim();
          busy = true; errText = ''; render();
          try {
            const res = await apiJson('/api/slicer/cloud', { method: 'POST', body: JSON.stringify({ action: 'login_mfa', code: mfaCode }) });
            syncLocalPresetsAfterCloud(res);
            if (!cloudState.logged_in) throw new Error('Přihlášení nebylo dokončeno');
            mfaStep = false; busy = false;
            toast('Orca Cloud', cloudState.name || s.slicerCloudConnected || 'OK', 'success');
            render(); renderSlicerTab(true);
          } catch (e) { busy = false; errText = e.message; render(); }
        };
      } else {
        const emailEl = document.getElementById('slCloudEmailInput');
        const passEl = document.getElementById('slCloudPassInput');
        const cbEl = document.getElementById('slCloudCbInput');
        if (emailEl) emailEl.oninput = () => { emailVal = emailEl.value; };
        if (passEl) passEl.oninput = () => { passVal = passEl.value; };
        if (cbEl) cbEl.oninput = () => { cbVal = cbEl.value; };

        const formEl = document.getElementById('slCloudEmailForm');
        if (formEl) {
          formEl.onsubmit = async (ev) => {
            ev.preventDefault();
            emailVal = (emailEl?.value || '').trim();
            passVal = passEl?.value || '';
            busy = true; errText = ''; infoText = ''; render();
            try {
              const res = await apiJson('/api/slicer/cloud', {
                method: 'POST',
                body: JSON.stringify({ action: 'login_password', email: emailVal, password: passVal })
              });
              if (res.mfaRequired) {
                mfaStep = true;
                busy = false;
                render();
                return;
              }
              syncLocalPresetsAfterCloud(res);
              if (!cloudState.logged_in) throw new Error('Přihlášení do Orca Cloud nebylo potvrzeno');
              passVal = '';
              busy = false;
              toast('Orca Cloud', cloudState.name || s.slicerCloudConnected || 'OK', 'success');
              render(); renderSlicerTab(true);
            } catch (e) {
              busy = false; errText = e.message; render();
            }
          };
        }

        document.querySelectorAll('.sl-cloud-oauth-btn').forEach(btn => {
          btn.onclick = () => {
            const url = btn.dataset.oauthUrl;
            if (url) window.open(url, '_blank', 'noopener');
          };
        });

        const cbBtn = document.getElementById('slCloudCbBtn');
        if (cbBtn) {
          cbBtn.onclick = async () => {
            cbVal = (cbEl?.value || '').trim();
            if (!cbVal) return;
            busy = true; errText = ''; infoText = ''; render();
            try {
              const res = await apiJson('/api/slicer/cloud', {
                method: 'POST',
                body: JSON.stringify({ action: 'login_callback', callbackUrl: cbVal })
              });
              syncLocalPresetsAfterCloud(res);
              if (!cloudState.logged_in) {
                throw new Error(res.httpStatus ? `OAuth callback HTTP ${res.httpStatus}` : 'OAuth přihlášení se nepodařilo dokončit');
              }
              cbVal = '';
              busy = false;
              toast('Orca Cloud', cloudState.name || s.slicerCloudConnected || 'OK', 'success');
              render(); renderSlicerTab(true);
            } catch (e) {
              busy = false; errText = e.message; render();
            }
          };
        }
      }
    };
    render();
  }

  async function openSlicerWizardModal() {
    const s = S();
    const sl = appState.slicer;
    let prof = null;
    try {
      const r = await apiJson('/api/slicer/wizard', { method: 'POST', body: JSON.stringify({ action: 'open_models' }) });
      prof = r.profile || {};
    } catch (e) {
      toast(s.slicerWizardTitle || 'Printer Profiles', e.message, 'error');
      return;
    }

    const selected = new Set();
    const seedSelection = (models) => {
      for (const m of (models || [])) {
        if (String(m.nozzle_selected || '').trim() !== '' && m.model) {
          selected.add(m.model);
        }
      }
    };
    seedSelection(prof.model);

    let activeVendor = 'ALL';
    let searchQ = '';
    let busy = false;
    let noticeMsg = '';

    const cancelWizard = async () => {
      closeModal();
      try {
        const r = await apiJson('/api/slicer/wizard', { method: 'POST', body: JSON.stringify({ action: 'cancel' }) });
        if (r.state) sl.state = r.state;
      } catch (_) {}
    };

    const render = () => {
      const allModels = Array.isArray(prof?.model) ? prof.model : [];
      const vendorsMap = new Map();
      for (const m of allModels) {
        const v = m.vendor || 'Other';
        if (!vendorsMap.has(v)) vendorsMap.set(v, []);
        vendorsMap.get(v).push(m);
      }
      const vendors = Array.from(vendorsMap.keys()).sort((a, b) => a.localeCompare(b));
      const q = searchQ.trim().toLowerCase();
      const filtered = allModels.filter(m => {
        if (activeVendor !== 'ALL' && (m.vendor || 'Other') !== activeVendor) return false;
        if (!q) return true;
        return `${m.vendor || ''} ${m.name || ''} ${m.model || ''}`.toLowerCase().includes(q);
      });

      openModal(`
        <div class="card-header">
          <h3 class="card-title">${esc(s.slicerWizardTitle || 'Install & Download Printer Profiles')}</h3>
          <button class="btn btn-sm" id="slWizClose" type="button">✕</button>
        </div>
        <div class="col-stack" style="gap:10px">
          ${noticeMsg ? `<div class="banner-info">${esc(noticeMsg)}</div>` : ''}
          <div class="row" style="gap:8px;flex-wrap:wrap">
            <input class="input" id="slWizSearch" style="flex:1;min-width:180px" placeholder="${esc(s.slicerSearchSettings || 'Search...')}" value="${esc(searchQ)}">
            <select class="select" id="slWizVendorSel" style="max-width:220px">
              <option value="ALL" ${activeVendor === 'ALL' ? 'selected' : ''}>${esc(s.filterAll || 'All')} (${vendors.length})</option>
              ${vendors.map(v => `<option value="${esc(v)}" ${activeVendor === v ? 'selected' : ''}>${esc(v)} (${vendorsMap.get(v).length})</option>`).join('')}
            </select>
            <button class="btn btn-sm" id="slWizCheckBtn" type="button" ${busy ? 'disabled' : ''}>${esc(s.slicerCheckNewPrinters || 'Download / Check new printers')}</button>
          </div>
          <div class="col-stack" style="max-height:52vh;overflow:auto;gap:4px;border:1px solid var(--border);border-radius:10px;padding:8px">
            ${filtered.length === 0 ? `<span class="subtext">${esc(s.slicerNoMatchingSettings || 'No matching printers')}</span>` : filtered.map((m, idx) => {
              const checked = selected.has(m.model);
              return `
                <label class="slicer-filament-row" style="cursor:pointer;${checked ? 'border-color:var(--primary);background:var(--primary-bg)' : ''}">
                  <input type="checkbox" class="sl-wiz-cb" data-wiz-idx="${idx}" ${checked ? 'checked' : ''} ${busy ? 'disabled' : ''}>
                  <div style="flex:1;min-width:0">
                    <div style="font-weight:600">${esc(m.name || m.model)}</div>
                    <div class="subtext">${esc(m.vendor || '')}${m.nozzle_selected ? ` • ${esc(m.nozzle_selected)} mm` : ''}</div>
                  </div>
                </label>
              `;
            }).join('')}
          </div>
        </div>
        <div class="row-between" style="margin-top:12px">
          <span class="subtext">${esc(s.slicerWizardSelectedCount || 'Selected')}: <strong>${selected.size}</strong></span>
          <div class="row" style="gap:6px">
            <button class="btn" id="slWizCancel" type="button" ${busy ? 'disabled' : ''}>${esc(s.cancel || 'Cancel')}</button>
            <button class="btn btn-primary" id="slWizInstallBtn" type="button" ${busy || selected.size === 0 ? 'disabled' : ''}>${esc(s.slicerWizardInstall || 'Install selected')} (${selected.size})</button>
          </div>
        </div>
      `, true);

      document.getElementById('slWizClose').onclick = cancelWizard;
      document.getElementById('slWizCancel').onclick = cancelWizard;
      const sInp = document.getElementById('slWizSearch');
      if (sInp) {
        sInp.oninput = (e) => {
          searchQ = e.target.value;
          render();
          const el = document.getElementById('slWizSearch');
          if (el) { el.focus(); el.setSelectionRange(searchQ.length, searchQ.length); }
        };
      }
      const vSel = document.getElementById('slWizVendorSel');
      if (vSel) {
        vSel.onchange = (e) => { activeVendor = e.target.value; render(); };
      }
      document.querySelectorAll('.sl-wiz-cb').forEach(el => {
        el.onchange = () => {
          const item = filtered[Number(el.dataset.wizIdx)];
          if (!item?.model) return;
          if (el.checked) selected.add(item.model);
          else selected.delete(item.model);
          const cntEl = document.getElementById('slWizInstallBtn');
          if (cntEl) {
            cntEl.disabled = busy || selected.size === 0;
            cntEl.textContent = `${s.slicerWizardInstall || 'Install selected'} (${selected.size})`;
          }
          const parent = el.closest('.slicer-filament-row');
          if (parent) {
            parent.style.borderColor = el.checked ? 'var(--primary)' : '';
            parent.style.background = el.checked ? 'var(--primary-bg)' : '';
          }
        };
      });
      document.getElementById('slWizCheckBtn').onclick = async () => {
        busy = true;
        noticeMsg = s.loading || 'Checking...';
        render();
        try {
          const r = await apiJson('/api/slicer/wizard', { method: 'POST', body: JSON.stringify({ action: 'check_new_printers' }) });
          if (r.profile) {
            prof = r.profile;
            seedSelection(prof.model);
          }
          const nt = r.notice || {};
          if (nt.error) noticeMsg = nt.error;
          else if (Array.isArray(nt.vendors) && nt.vendors.length > 0) noticeMsg = `OK: ${nt.vendors.join(', ')}`;
          else noticeMsg = 'OK';
        } catch (err) {
          noticeMsg = err.message;
        } finally {
          busy = false;
          render();
        }
      };
      document.getElementById('slWizInstallBtn').onclick = async () => {
        if (selected.size === 0) return;
        busy = true;
        render();
        try {
          const r = await apiJson('/api/slicer/wizard', {
            method: 'POST',
            body: JSON.stringify({ action: 'save_models', models: Array.from(selected), finishImmediately: true })
          });
          if (r.state) sl.state = r.state;
          sl.presetLists = {};
          sl.fullConfigKey = '';
          closeModal();
          toast(s.slicerWizardTitle || 'OrcaSlicer', `${selected.size} OK`, 'success');
          renderSlicerTab(true);
        } catch (err) {
          busy = false;
          noticeMsg = err.message;
          render();
        }
      };
    };
    render();
  }

  async function openSlicerCreatePrinterModal() {
    const s = S();
    const sl = appState.slicer;
    let initData;
    try {
      initData = await apiJson('/api/slicer/create-printer', { method: 'POST', body: JSON.stringify({ action: 'open' }) });
    } catch (e) {
      toast(s.slicerCreatePrinterTitle || 'Create Printer', e.message, 'error');
      return;
    }

    const kd = initData.klipperDefaults || {};
    const printers = initData.printers || [];
    const vendors = initData.vendors || [];
    const modelsMap = initData.models || {};
    const nozzles = initData.nozzles || ['0.4'];

    let page = 1;
    let busy = false;
    let errText = '';
    let newPrinter = true;
    let vendor = vendors[0] || '';
    let model = (modelsMap[vendor] || [])[0] || '';
    let customPrinter = false;
    let customVendor = 'Klipper';
    let customModel = kd.name || 'Klipper Printer';
    let existingPrinter = printers[0] || '';
    const kdNozzle = parseFloat(kd.nozzle || '0.4') || 0.4;
    const matchNozzle = nozzles.find(n => Math.abs((parseFloat(n) || 0) - kdNozzle) < 0.02);
    let nozzle = matchNozzle || nozzles[0] || '0.4';
    let customNozzle = !matchNozzle;
    let nozzleValue = String(kd.nozzle || '0.4');
    let bedX = String(kd.bedX || 220);
    let bedY = String(kd.bedY || 220);
    let originX = String(kd.originX ?? 0);
    let originY = String(kd.originY ?? 0);
    let height = String(kd.height || 250);

    let p2 = null;
    const chosenFils = new Set();
    const chosenProcs = new Set();

    const closeAll = async () => {
      closeModal();
      try { await apiJson('/api/slicer/create-printer', { method: 'POST', body: JSON.stringify({ action: 'close' }) }); } catch (_) {}
    };

    const updateP2 = (res) => {
      p2 = res;
      const validF = new Set((res.filaments || []).map(x => x.name));
      const validP = new Set((res.processes || []).map(x => x.name));
      for (const f of Array.from(chosenFils)) if (!validF.has(f)) chosenFils.delete(f);
      for (const p of Array.from(chosenProcs)) if (!validP.has(p)) chosenProcs.delete(p);
    };

    const render = () => {
      const vendorModels = modelsMap[vendor] || [];
      openModal(`
        <div class="card-header">
          <h3 class="card-title">${esc(s.slicerCreatePrinterTitle || 'Create Printer / Nozzle')}</h3>
          <button class="btn btn-sm" id="slCpClose" type="button">✕</button>
        </div>
        <div class="col-stack" style="max-height:62vh;overflow:auto;gap:10px">
          ${errText ? `<div class="banner-error">${esc(errText)}</div>` : ''}
          ${page === 1 ? `
            ${kd.name ? `
              <div class="row-between card-inset">
                <span class="subtext">Klipper: <strong>${esc(kd.name)}</strong> (${esc(kd.bedX)}×${esc(kd.bedY)}×${esc(kd.height)} mm)</span>
                <button class="btn btn-sm" id="slCpFillKlipper" type="button">${esc(s.slicerCreateKlipperPrinter || 'From Klipper')}</button>
              </div>
            ` : ''}
            <div class="row" style="gap:14px">
              <label class="row" style="gap:6px"><input type="radio" name="slCpType" value="printer" ${newPrinter ? 'checked' : ''}><span>${esc(s.slicerCreatePrinterTitle || 'New Printer')}</span></label>
              <label class="row" style="gap:6px"><input type="radio" name="slCpType" value="nozzle" ${!newPrinter ? 'checked' : ''}><span>${esc(s.slicerNozzle || 'Nozzle')}</span></label>
            </div>
            ${!newPrinter ? `
              <div class="field">
                <label>${esc(s.slicerPrinter || 'Printer')}</label>
                <select class="select" id="slCpExisting">${printers.map(p => `<option value="${esc(p)}" ${p === existingPrinter ? 'selected' : ''}>${esc(p)}</option>`).join('')}</select>
              </div>
            ` : `
              ${customPrinter ? `
                <div class="row" style="gap:8px">
                  <div class="field" style="flex:1"><label>${esc(s.slicerCustomVendor || 'Custom vendor')}</label><input class="input" id="slCpCustVendor" value="${esc(customVendor)}"></div>
                  <div class="field" style="flex:1"><label>${esc(s.slicerCustomModel || 'Custom model')}</label><input class="input" id="slCpCustModel" value="${esc(customModel)}"></div>
                </div>
              ` : `
                <div class="row" style="gap:8px">
                  <div class="field" style="flex:1"><label>${esc(s.slicerSelectVendor || 'Vendor')}</label><select class="select" id="slCpVendor">${vendors.map(v => `<option value="${esc(v)}" ${v === vendor ? 'selected' : ''}>${esc(v)}</option>`).join('')}</select></div>
                  <div class="field" style="flex:1"><label>${esc(s.slicerSelectModel || 'Model')}</label><select class="select" id="slCpModel">${vendorModels.map(m => `<option value="${esc(m)}" ${m === model ? 'selected' : ''}>${esc(m)}</option>`).join('')}</select></div>
                </div>
              `}
              <label class="row" style="gap:6px"><input type="checkbox" id="slCpCustCheck" ${customPrinter ? 'checked' : ''}><span>${esc(s.slicerCustomPrinterCheck || "Can't find my printer model (custom)")}</span></label>
            `}
            <div class="row" style="gap:8px;align-items:flex-end">
              ${customNozzle ? `
                <div class="field" style="flex:1"><label>${esc(s.slicerNozzle || 'Nozzle')} (mm)</label><input class="input" id="slCpNozVal" value="${esc(nozzleValue)}"></div>
              ` : `
                <div class="field" style="flex:1"><label>${esc(s.slicerNozzle || 'Nozzle')}</label><select class="select" id="slCpNozSel">${nozzles.map(n => `<option value="${esc(n)}" ${n === nozzle ? 'selected' : ''}>${esc(n)} mm</option>`).join('')}</select></div>
              `}
              <label class="row" style="gap:6px;padding-bottom:8px"><input type="checkbox" id="slCpCustNoz" ${customNozzle ? 'checked' : ''}><span>${esc(s.slicerShapeCustom || 'Custom')}</span></label>
            </div>
            ${newPrinter ? `
              <div class="grid-3">
                <div class="field"><label>${esc(s.slicerSizeX || 'Bed X')} (mm)</label><input class="input" id="slCpBedX" value="${esc(bedX)}"></div>
                <div class="field"><label>${esc(s.slicerSizeY || 'Bed Y')} (mm)</label><input class="input" id="slCpBedY" value="${esc(bedY)}"></div>
                <div class="field"><label>Max Z (mm)</label><input class="input" id="slCpHeight" value="${esc(height)}"></div>
                <div class="field"><label>${esc(s.slicerOriginX || 'Origin X')} (mm)</label><input class="input" id="slCpOrgX" value="${esc(originX)}"></div>
                <div class="field"><label>${esc(s.slicerOriginY || 'Origin Y')} (mm)</label><input class="input" id="slCpOrgY" value="${esc(originY)}"></div>
              </div>
            ` : ''}
          ` : `
            <div class="row" style="gap:8px">
              <div class="field" style="flex:1">
                <label>${esc(s.slicerCloneFrom || 'Clone presets from')}</label>
                <select class="select" id="slCpP2Vendor" ${busy ? 'disabled' : ''}>${(p2?.preset_vendors || []).map(v => `<option value="${esc(v)}" ${v === p2?.preset_vendor ? 'selected' : ''}>${esc(v)}</option>`).join('')}</select>
              </div>
              <div class="field" style="flex:1">
                <label>${esc(s.slicerSelectModel || 'Model')}</label>
                <select class="select" id="slCpP2Model" ${busy ? 'disabled' : ''}>${(p2?.preset_models || []).map(m => `<option value="${esc(m)}" ${m === p2?.preset_model ? 'selected' : ''}>${esc(m)}</option>`).join('')}</select>
              </div>
            </div>
            <label class="row" style="gap:6px"><input type="checkbox" id="slCpFromTpl" ${p2?.from_template ? 'checked' : ''} ${!p2?.template_enabled || busy ? 'disabled' : ''}><span>Template</span></label>
            <div class="col-stack" style="gap:6px">
              <div class="row-between">
                <strong>${esc(s.slicerFilaments || 'Filaments')} (${(p2?.filaments || []).length})</strong>
                <div class="row" style="gap:6px">
                  <button class="btn btn-sm" id="slCpFilAll" type="button">${esc(s.slicerSelectAll || 'All')}</button>
                  <button class="btn btn-sm" id="slCpFilNone" type="button">${esc(s.slicerDeselectAll || 'None')}</button>
                </div>
              </div>
              <div class="col-stack" style="max-height:150px;overflow:auto;gap:3px;border:1px solid var(--border);border-radius:8px;padding:6px">
                ${(p2?.filaments || []).map(f => `<label class="row" style="gap:6px"><input type="checkbox" class="sl-cp-fil" value="${esc(f.name)}" ${chosenFils.has(f.name) ? 'checked' : ''}><span>${esc(f.name)}</span></label>`).join('')}
              </div>
            </div>
            <div class="col-stack" style="gap:6px">
              <div class="row-between">
                <strong>${esc(s.slicerProcessProfile || 'Processes')} (${(p2?.processes || []).length})</strong>
                <div class="row" style="gap:6px">
                  <button class="btn btn-sm" id="slCpProcAll" type="button">${esc(s.slicerSelectAll || 'All')}</button>
                  <button class="btn btn-sm" id="slCpProcNone" type="button">${esc(s.slicerDeselectAll || 'None')}</button>
                </div>
              </div>
              <div class="col-stack" style="max-height:150px;overflow:auto;gap:3px;border:1px solid var(--border);border-radius:8px;padding:6px">
                ${(p2?.processes || []).map(p => `<label class="row" style="gap:6px"><input type="checkbox" class="sl-cp-proc" value="${esc(p.name)}" ${chosenProcs.has(p.name) ? 'checked' : ''}><span>${esc(p.name)}</span></label>`).join('')}
              </div>
            </div>
          `}
        </div>
        <div class="row-between" style="margin-top:12px">
          <div>${page === 2 ? `<button class="btn" id="slCpBack" type="button" ${busy ? 'disabled' : ''}>${esc(s.slicerBack || 'Back')}</button>` : ''}</div>
          <div class="row" style="gap:6px">
            <button class="btn" id="slCpCancel" type="button" ${busy ? 'disabled' : ''}>${esc(s.cancel || 'Cancel')}</button>
            <button class="btn btn-primary" id="slCpOk" type="button" ${busy ? 'disabled' : ''}>${esc(page === 1 ? (s.slicerNext || 'Next') : (s.save || 'Create'))}</button>
          </div>
        </div>
      `, true);

      document.getElementById('slCpClose').onclick = closeAll;
      document.getElementById('slCpCancel').onclick = closeAll;

      if (page === 1) {
        const readP1 = () => {
          customVendor = document.getElementById('slCpCustVendor')?.value ?? customVendor;
          customModel = document.getElementById('slCpCustModel')?.value ?? customModel;
          nozzleValue = document.getElementById('slCpNozVal')?.value ?? nozzleValue;
          bedX = document.getElementById('slCpBedX')?.value ?? bedX;
          bedY = document.getElementById('slCpBedY')?.value ?? bedY;
          originX = document.getElementById('slCpOrgX')?.value ?? originX;
          originY = document.getElementById('slCpOrgY')?.value ?? originY;
          height = document.getElementById('slCpHeight')?.value ?? height;
        };
        document.getElementById('slCpFillKlipper')?.addEventListener('click', () => {
          newPrinter = true;
          customPrinter = true;
          customVendor = 'Klipper';
          customModel = kd.name || 'Klipper Printer';
          bedX = String(kd.bedX || 220);
          bedY = String(kd.bedY || 220);
          originX = String(kd.originX ?? 0);
          originY = String(kd.originY ?? 0);
          height = String(kd.height || 250);
          render();
        });
        document.querySelectorAll('input[name="slCpType"]').forEach(r => {
          r.onchange = () => { readP1(); newPrinter = r.value === 'printer'; render(); };
        });
        document.getElementById('slCpExisting')?.addEventListener('change', (e) => { existingPrinter = e.target.value; });
        document.getElementById('slCpVendor')?.addEventListener('change', (e) => {
          vendor = e.target.value;
          model = (modelsMap[vendor] || [])[0] || '';
          render();
        });
        document.getElementById('slCpModel')?.addEventListener('change', (e) => { model = e.target.value; });
        document.getElementById('slCpCustCheck')?.addEventListener('change', (e) => { readP1(); customPrinter = e.target.checked; render(); });
        document.getElementById('slCpNozSel')?.addEventListener('change', (e) => { nozzle = e.target.value; });
        document.getElementById('slCpCustNoz')?.addEventListener('change', (e) => { readP1(); customNozzle = e.target.checked; render(); });
        document.getElementById('slCpOk').onclick = async () => {
          readP1();
          errText = '';
          busy = true;
          render();
          try {
            const r = await apiJson('/api/slicer/create-printer', {
              method: 'POST',
              body: JSON.stringify({
                action: 'page1',
                type: newPrinter ? 'printer' : 'nozzle',
                vendor, model,
                custom_printer: customPrinter,
                custom_vendor: customVendor,
                custom_model: customModel,
                printer: existingPrinter,
                nozzle,
                custom_nozzle: customNozzle,
                nozzle_value: nozzleValue,
                bed_x: bedX, bed_y: bedY,
                origin_x: originX, origin_y: originY,
                height,
                bed_model: '', bed_texture: ''
              })
            });
            busy = false;
            if (r.closed) {
              if (r.state) sl.state = r.state;
              sl.presetLists = {};
              sl.fullConfigKey = '';
              closeModal();
              renderSlicerTab(true);
            } else if (r.ok) {
              updateP2(r);
              page = 2;
              render();
            } else {
              errText = r.error || 'Error';
              render();
            }
          } catch (err) {
            busy = false;
            errText = err.message;
            render();
          }
        };
      } else {
        const callP2 = async (extra) => {
          busy = true;
          errText = '';
          render();
          try {
            const r = await apiJson('/api/slicer/create-printer', { method: 'POST', body: JSON.stringify({ action: 'page2', ...extra }) });
            updateP2(r);
          } catch (err) {
            errText = err.message;
          } finally {
            busy = false;
            render();
          }
        };
        document.getElementById('slCpBack').onclick = () => { page = 1; errText = ''; render(); };
        document.getElementById('slCpP2Vendor')?.addEventListener('change', (e) => callP2({ vendor: e.target.value }));
        document.getElementById('slCpP2Model')?.addEventListener('change', (e) => callP2({ model: e.target.value }));
        document.getElementById('slCpFromTpl')?.addEventListener('change', (e) => callP2({ from_template: e.target.checked }));
        document.querySelectorAll('.sl-cp-fil').forEach(el => {
          el.onchange = () => { if (el.checked) chosenFils.add(el.value); else chosenFils.delete(el.value); };
        });
        document.querySelectorAll('.sl-cp-proc').forEach(el => {
          el.onchange = () => { if (el.checked) chosenProcs.add(el.value); else chosenProcs.delete(el.value); };
        });
        document.getElementById('slCpFilAll').onclick = () => { (p2?.filaments || []).forEach(f => chosenFils.add(f.name)); render(); };
        document.getElementById('slCpFilNone').onclick = () => { chosenFils.clear(); render(); };
        document.getElementById('slCpProcAll').onclick = () => { (p2?.processes || []).forEach(p => chosenProcs.add(p.name)); render(); };
        document.getElementById('slCpProcNone').onclick = () => { chosenProcs.clear(); render(); };
        document.getElementById('slCpOk').onclick = async () => {
          busy = true;
          errText = '';
          render();
          try {
            const r = await apiJson('/api/slicer/create-printer', {
              method: 'POST',
              body: JSON.stringify({ action: 'create', filaments: Array.from(chosenFils), processes: Array.from(chosenProcs) })
            });
            busy = false;
            if (r.ok) {
              if (r.state) sl.state = r.state;
              sl.presetLists = {};
              sl.fullConfigKey = '';
              closeModal();
              renderSlicerTab(true);
            } else if (r.page1) {
              page = 1;
              errText = r.error || 'Error';
              render();
            } else {
              errText = r.error || 'Error';
              render();
            }
          } catch (err) {
            busy = false;
            errText = err.message;
            render();
          }
        };
      }
    };
    render();
  }

  async function openSlicerBedShapeModal(cfg, onSave) {
    const s = S();
    let bsStrings = {};
    try { bsStrings = await apiJson('/api/slicer/custom/bedshape'); } catch (_) {}
    const pts = (Array.isArray(cfg.values?.printable_area) ? cfg.values.printable_area : []).map(p => {
      const sp = String(p).split('x');
      return sp.length === 2 ? [Number(sp[0]), Number(sp[1])] : null;
    }).filter(p => p && Number.isFinite(p[0]) && Number.isFinite(p[1]));
    const minX = pts.length ? Math.min(...pts.map(p => p[0])) : 0;
    const maxX = pts.length ? Math.max(...pts.map(p => p[0])) : 220;
    const minY = pts.length ? Math.min(...pts.map(p => p[1])) : 0;
    const maxY = pts.length ? Math.max(...pts.map(p => p[1])) : 220;
    const isRect = pts.length === 4 && pts.every((p, idx) => {
      const nxt = pts[(idx + 1) % 4];
      return Math.abs(p[0] - nxt[0]) < 1e-3 || Math.abs(p[1] - nxt[1]) < 1e-3;
    });
    const radii = pts.map(p => Math.hypot(p[0], p[1]));
    const isCircle = !isRect && pts.length > 4 && radii.every(r => Math.abs(r - radii[0]) < 1e-2 * Math.max(1, radii[0]));
    let shape = isRect ? 0 : isCircle ? 1 : 2;
    let sx = +(maxX - minX).toFixed(3), sy = +(maxY - minY).toFixed(3);
    let ox = +(-minX).toFixed(3), oy = +(-minY).toFixed(3);
    let dia = +(maxX - minX).toFixed(3);
    let customTxt = pts.map(p => `${p[0]}x${p[1]}`).join(', ');
    const fmt = (n) => Number.isFinite(n) ? String(Number(n.toFixed(3))) : '0';
    const outline = () => {
      if (shape === 0) {
        const x0 = -(Number(ox) || 0), y0 = -(Number(oy) || 0), w = Number(sx) || 0, h = Number(sy) || 0;
        return [[x0, y0], [x0 + w, y0], [x0 + w, y0 + h], [x0, y0 + h]];
      }
      if (shape === 1) {
        const r = (Number(dia) || 0) / 2;
        return Array.from({ length: 64 }, (_, k) => {
          const a = (2 * Math.PI * k) / 64;
          return [r * Math.cos(a), r * Math.sin(a)];
        });
      }
      return customTxt.split(',').map(t => t.trim().split('x')).map(xy => [Number(xy[0]), Number(xy[1])]).filter(xy => Number.isFinite(xy[0]) && Number.isFinite(xy[1]));
    };
    const render = () => {
      const o = outline();
      let svg = '';
      if (o.length >= 3) {
        const bx0 = Math.min(0, ...o.map(p => p[0])), bx1 = Math.max(0, ...o.map(p => p[0]));
        const by0 = Math.min(0, ...o.map(p => p[1])), by1 = Math.max(0, ...o.map(p => p[1]));
        const k = Math.min(220 / Math.max(1, bx1 - bx0), 220 / Math.max(1, by1 - by0));
        const mx = (x) => 130 + (x - (bx0 + bx1) / 2) * k;
        const my = (y) => 130 - (y - (by0 + by1) / 2) * k;
        const poly = o.map(p => `${mx(p[0]).toFixed(1)},${my(p[1]).toFixed(1)}`).join(' ');
        const oxp = mx(0).toFixed(1), oyp = my(0).toFixed(1);
        svg = `<svg viewBox="0 0 260 260" style="width:100%;max-width:250px;height:230px;background:var(--canvas-bg);border:1px solid var(--border);border-radius:8px">
          <polygon points="${poly}" fill="color-mix(in srgb,var(--primary) 18%,transparent)" stroke="var(--primary)" stroke-width="2"/>
          <line x1="${oxp}" y1="${oyp}" x2="${Number(oxp) + 24}" y2="${oyp}" stroke="#ef4444" stroke-width="2"/>
          <line x1="${oxp}" y1="${oyp}" x2="${oxp}" y2="${Number(oyp) - 24}" stroke="#22c55e" stroke-width="2"/>
        </svg>`;
      }
      openModal(`
        <div class="card-header"><h3 class="card-title">${esc(bsStrings.title || s.slicerBedShape || 'Bed Shape')}</h3><button class="btn btn-sm" id="slBsClose" type="button">✕</button></div>
        <div class="row" style="align-items:flex-start;gap:14px;flex-wrap:wrap">
          <div class="col-stack" style="flex:1;min-width:210px;gap:8px">
            <div class="slicer-chips-row">
              <button class="btn btn-sm ${shape === 0 ? 'btn-primary' : ''}" data-bs-shape="0" type="button">${esc(bsStrings.rectangle || s.slicerShapeRect || 'Rectangle')}</button>
              <button class="btn btn-sm ${shape === 1 ? 'btn-primary' : ''}" data-bs-shape="1" type="button">${esc(bsStrings.circle || s.slicerShapeCircle || 'Circle')}</button>
              <button class="btn btn-sm ${shape === 2 ? 'btn-primary' : ''}" data-bs-shape="2" type="button">${esc(bsStrings.custom || s.slicerShapeCustom || 'Custom')}</button>
            </div>
            ${shape === 0 ? `
              <div class="slicer-param-row"><span class="slicer-param-label">${esc(s.slicerSizeX || 'Size X')} (mm)</span><input class="input" id="bsSx" value="${esc(sx)}" style="max-width:110px"></div>
              <div class="slicer-param-row"><span class="slicer-param-label">${esc(s.slicerSizeY || 'Size Y')} (mm)</span><input class="input" id="bsSy" value="${esc(sy)}" style="max-width:110px"></div>
              <div class="slicer-param-row"><span class="slicer-param-label">${esc(s.slicerOriginX || 'Origin X')} (mm)</span><input class="input" id="bsOx" value="${esc(ox)}" style="max-width:110px"></div>
              <div class="slicer-param-row"><span class="slicer-param-label">${esc(s.slicerOriginY || 'Origin Y')} (mm)</span><input class="input" id="bsOy" value="${esc(oy)}" style="max-width:110px"></div>
            ` : shape === 1 ? `
              <div class="slicer-param-row"><span class="slicer-param-label">${esc(s.slicerDiameter || 'Diameter')} (mm)</span><input class="input" id="bsDia" value="${esc(dia)}" style="max-width:110px"></div>
            ` : `
              <textarea class="textarea" id="bsCustom" style="min-height:110px;font-family:ui-monospace,monospace;font-size:12px">${esc(customTxt)}</textarea>
            `}
          </div>
          <div style="flex:0 0 auto">${svg}</div>
        </div>
        <div class="row" style="justify-content:flex-end;margin-top:12px;gap:6px">
          <button class="btn" id="slBsCancel" type="button">${esc(s.cancel || 'Cancel')}</button>
          <button class="btn btn-primary" id="slBsOk" type="button">OK</button>
        </div>
      `, true);
      document.getElementById('slBsClose').onclick = closeModal;
      document.getElementById('slBsCancel').onclick = closeModal;
      document.querySelectorAll('[data-bs-shape]').forEach(el => {
        el.onclick = () => { shape = Number(el.dataset.bsShape); render(); };
      });
      const bindVal = (id, fn) => { const el = document.getElementById(id); if (el) el.onchange = (e) => { fn(e.target.value); render(); }; };
      bindVal('bsSx', v => { sx = Number(v) || 0; });
      bindVal('bsSy', v => { sy = Number(v) || 0; });
      bindVal('bsOx', v => { ox = Number(v) || 0; });
      bindVal('bsOy', v => { oy = Number(v) || 0; });
      bindVal('bsDia', v => { dia = Number(v) || 0; });
      bindVal('bsCustom', v => { customTxt = v; });
      document.getElementById('slBsOk').onclick = () => {
        const finalPts = outline();
        if (finalPts.length >= 3) {
          onSave(finalPts.map(p => `${fmt(p[0])}x${fmt(p[1])}`));
        }
        closeModal();
      };
    };
    render();
  }

  async function openSlicerCompatibleModal(key, cfg, onSave) {
    const s = S();
    const pType = key === 'compatible_printers' ? 'printer' : 'print';
    let names = [];
    try {
      const res = await apiJson(`/api/slicer/presets?type=${encodeURIComponent(pType)}&all=true`);
      names = (res.items || []).filter(it => !it.default).map(it => it.name);
    } catch (_) {}
    const cur = new Set(Array.isArray(cfg.values?.[key]) ? cfg.values[key] : []);
    let all = cur.size === 0;
    let q = '';
    const render = () => {
      const shown = names.filter(n => !q || n.toLowerCase().includes(q.toLowerCase()));
      openModal(`
        <div class="card-header"><h3 class="card-title">${esc(key === 'compatible_printers' ? (s.slicerPrinter || 'Compatible printers') : (s.slicerProcessProfile || 'Compatible profiles'))}</h3><button class="btn btn-sm" id="slCompClose" type="button">✕</button></div>
        <label class="row" style="margin-bottom:8px"><input type="checkbox" id="slCompAll" ${all ? 'checked' : ''}><span>${esc(s.slicerCompatibleAll || 'All')}</span></label>
        <input class="input" id="slCompSearch" placeholder="${esc(s.slicerSearchSettings || 'Search...')}" value="${esc(q)}" style="margin-bottom:8px">
        <div class="col-stack" style="max-height:46vh;overflow:auto;gap:4px">
          ${shown.map(n => `<label class="row" style="padding:3px 0"><input type="checkbox" class="sl-comp-cb" value="${esc(n)}" ${cur.has(n) ? 'checked' : ''} ${all ? 'disabled' : ''}><span>${esc(n)}</span></label>`).join('')}
        </div>
        <div class="row" style="justify-content:flex-end;margin-top:12px;gap:6px">
          <button class="btn" id="slCompCancel" type="button">${esc(s.cancel || 'Cancel')}</button>
          <button class="btn btn-primary" id="slCompOk" type="button">OK</button>
        </div>
      `, true);
      document.getElementById('slCompClose').onclick = closeModal;
      document.getElementById('slCompCancel').onclick = closeModal;
      document.getElementById('slCompAll').onchange = (e) => { all = e.target.checked; render(); };
      document.getElementById('slCompSearch').oninput = (e) => {
        q = e.target.value;
        render();
        const el = document.getElementById('slCompSearch');
        if (el) { el.focus(); el.setSelectionRange(q.length, q.length); }
      };
      document.querySelectorAll('.sl-comp-cb').forEach(el => {
        el.onchange = () => { if (el.checked) cur.add(el.value); else cur.delete(el.value); };
      });
      document.getElementById('slCompOk').onclick = () => {
        closeModal();
        onSave(all ? [] : Array.from(cur));
      };
    };
    render();
  }

  function openSlicerRammingModal(rawVal, onSave) {
    const s = S();
    const parts = String(rawVal || '').split('|');
    const head = (parts[0] || '').trim().split(/\s+/).map(Number).filter(Number.isFinite);
    let width = Math.max(10, Math.min(300, Math.round(head[0] || 100)));
    let spacing = Math.max(10, Math.min(300, Math.round(head[1] || 100)));
    let timeSec = Math.max(0, head.length - 2) * 0.25;
    const rawPts = (parts[1] || '').trim().split(/\s+/).map(Number).filter(Number.isFinite);
    const handles = [];
    for (let i = 0; i + 1 < rawPts.length; i += 2) handles.push([rawPts[i], rawPts[i + 1]]);
    if (handles.length === 0) handles.push([0, 0], [Math.max(0.5, timeSec || 2), 10]);

    const evalSpline = (x) => {
      const pts = handles.filter((p, idx) => idx === 0 || p[0] <= timeSec).sort((a, b) => a[0] - b[0]);
      if (pts.length < 2) return 0;
      if (x <= pts[0][0]) return Math.max(0, Math.min(60, pts[0][1]));
      if (x >= pts[pts.length - 1][0]) return Math.max(0, Math.min(60, pts[pts.length - 1][1]));
      let i = 0;
      while (i + 1 < pts.length && pts[i + 1][0] < x) i++;
      const dx = Math.max(1e-4, pts[i + 1][0] - pts[i][0]);
      const t = (x - pts[i][0]) / dx;
      return Math.max(0, Math.min(60, pts[i][1] + (pts[i + 1][1] - pts[i][1]) * t));
    };
    const render = () => {
      const steps = Math.max(0, Math.round(timeSec / 0.25));
      const speeds = Array.from({ length: steps }, (_, j) => +((evalSpline(j * 0.25) + evalSpline((j + 1) * 0.25)) / 2).toFixed(2));
      const vol = timeSec <= 0 ? 0 : Math.round(speeds.reduce((a, b) => a + b * 0.25, 0));
      openModal(`
        <div class="card-header"><h3 class="card-title">${esc(s.slicerRammingTitle || 'Ramming Customization')}</h3><button class="btn btn-sm" id="slRamClose" type="button">✕</button></div>
        <div class="col-stack" style="gap:10px">
          <canvas id="slRamCanvas" width="460" height="190" style="width:100%;height:190px;background:var(--surface-2);border:1px solid var(--border);border-radius:8px"></canvas>
          <div class="grid-3">
            <div class="field"><label>${esc(s.slicerRammingTime || 'Time (ms)')}</label><input class="input" id="slRamTime" type="number" step="250" min="0" max="5000" value="${Math.round(timeSec * 1000)}"></div>
            <div class="field"><label>${esc(s.slicerRammingVolume || 'Volume')} (mm³)</label><input class="input" value="${vol}" disabled></div>
            <div class="field"><label>${esc(s.slicerRammingWidth || 'Width (%)')}</label><input class="input" id="slRamW" type="number" min="10" max="300" value="${width}"></div>
            <div class="field"><label>${esc(s.slicerRammingSpacing || 'Spacing (%)')}</label><input class="input" id="slRamS" type="number" min="10" max="300" value="${spacing}"></div>
          </div>
          <div class="row" style="gap:6px;flex-wrap:wrap">
            ${handles.map((h, i) => `<div class="row" style="gap:3px;background:var(--surface-2);padding:4px 6px;border-radius:6px"><span class="subtext">${h[0].toFixed(2)}s</span><input class="input sl-ram-hy" data-hy="${i}" type="number" step="0.5" min="0" max="60" value="${h[1].toFixed(1)}" style="width:66px"></div>`).join('')}
          </div>
        </div>
        <div class="row" style="justify-content:flex-end;margin-top:12px;gap:6px">
          <button class="btn" id="slRamCancel" type="button">${esc(s.cancel || 'Cancel')}</button>
          <button class="btn btn-primary" id="slRamOk" type="button">OK</button>
        </div>
      `, true);
      const cv = document.getElementById('slRamCanvas');
      if (cv) {
        const ctx = cv.getContext('2d');
        ctx.clearRect(0, 0, cv.width, cv.height);
        if (timeSec >= 0.499) {
          ctx.beginPath();
          for (let px = 0; px <= cv.width; px += 2) {
            const yVal = evalSpline((px / cv.width) * timeSec);
            const py = cv.height - (yVal / 60) * (cv.height - 20) - 10;
            if (px === 0) ctx.moveTo(px, py); else ctx.lineTo(px, py);
          }
          ctx.strokeStyle = '#009688';
          ctx.lineWidth = 2.5;
          ctx.stroke();
        }
      }
      document.getElementById('slRamClose').onclick = closeModal;
      document.getElementById('slRamCancel').onclick = closeModal;
      document.getElementById('slRamTime').onchange = (e) => { timeSec = Math.max(0, Math.min(5, Math.floor((Number(e.target.value) || 0) / 250) * 0.25)); render(); };
      document.getElementById('slRamW').onchange = (e) => { width = Math.max(10, Math.min(300, Number(e.target.value) || 100)); };
      document.getElementById('slRamS').onchange = (e) => { spacing = Math.max(10, Math.min(300, Number(e.target.value) || 100)); };
      document.querySelectorAll('.sl-ram-hy').forEach(el => {
        el.onchange = () => { handles[Number(el.dataset.hy)][1] = Math.max(0, Math.min(60, Number(el.value) || 0)); render(); };
      });
      document.getElementById('slRamOk').onclick = () => {
        const outSteps = Math.max(0, Math.round(timeSec / 0.25));
        const outSpeeds = Array.from({ length: outSteps }, (_, j) => +((evalSpline(j * 0.25) + evalSpline((j + 1) * 0.25)) / 2).toFixed(3));
        const hStr = handles.map(h => `${Number(h[0].toFixed(3))} ${Number(h[1].toFixed(3))}`).join(' ');
        closeModal();
        onSave(`${width} ${spacing}${outSpeeds.length ? ' ' + outSpeeds.join(' ') : ''}| ${hStr}`.trim());
      };
    };
    render();
  }

  function openSlicerPluginConfigModal(key, rawVal, onSave) {
    let pretty = rawVal || '[]';
    try { pretty = JSON.stringify(JSON.parse(rawVal || '[]'), null, 2); } catch (_) {}
    openSlicerCodeModal(`${S().slicerConfigure || 'Configure'}: ${key}`, pretty, (nextVal) => {
      try {
        const parsed = JSON.parse(nextVal.trim() || '[]');
        onSave(JSON.stringify(parsed));
      } catch (e) {
        toast(S().slicerConfigure || 'Configure', e.message, 'error');
      }
    });
  }

  async function openSlicerPurgeModeModal() {
    const s = S();
    let p;
    try { p = await apiJson('/api/slicer/presets/purge-mode'); } catch (e) { toast(s.slicerPurgeMode || 'Purge mode', e.message, 'error'); return; }
    let sel = Number(p.mode || 0);
    const render = () => {
      openModal(`
        <div class="card-header"><h3 class="card-title">${esc(p.title || s.slicerPurgeMode || 'Purge mode')}</h3><button class="btn btn-sm" id="slPurgeClose" type="button">✕</button></div>
        <div class="col-stack" style="gap:8px">
          ${(p.options || []).map(o => `
            <div class="card-inset" data-purge-opt="${o.mode}" style="cursor:pointer;border:2px solid ${Number(o.mode) === sel ? 'var(--primary)' : 'var(--border)'}">
              <strong>${esc(o.title || '')}</strong>
              <div class="subtext" style="margin-top:4px">${esc(o.text || '')}</div>
            </div>
          `).join('')}
        </div>
        <div class="row" style="justify-content:flex-end;margin-top:12px;gap:6px">
          <button class="btn" id="slPurgeCancel" type="button">${esc(p.cancel || s.cancel || 'Cancel')}</button>
          <button class="btn btn-primary" id="slPurgeOk" type="button">${esc(p.confirm || 'OK')}</button>
        </div>
      `);
      document.getElementById('slPurgeClose').onclick = closeModal;
      document.getElementById('slPurgeCancel').onclick = closeModal;
      document.querySelectorAll('[data-purge-opt]').forEach(el => {
        el.onclick = () => { sel = Number(el.dataset.purgeOpt); render(); };
      });
      document.getElementById('slPurgeOk').onclick = async () => {
        closeModal();
        await slicerPost('/api/slicer/presets/purge-mode', { mode: sel });
        renderSlicerTab(true);
      };
    };
    render();
  }

  async function slicerRunObjectMenu(id, extra = {}) {
    const s = S();
    const sl = appState.slicer;
    try {
      const r = await apiJson('/api/slicer/objects/menu', { method: 'POST', body: JSON.stringify({ id, ...extra }) });
      if (r.state) sl.state = r.state;
      if (r.notice) toast(s.slicerTitle || 'OrcaSlicer', r.notice, 'info');
      const ui = r.ui || '';
      if (ui === 'rename' && sl.selectedObj) {
        const obj = (sl.state?.project?.objects || [])[sl.selectedObj.obj];
        const cur = sl.selectedObj.vol >= 0 ? obj?.volumes?.[sl.selectedObj.vol]?.name : obj?.name;
        const nextName = prompt(s.newPathLabel || 'New name:', cur || '');
        if (nextName && nextName.trim()) {
          await slicerPost('/api/slicer/gizmo', { action: 'rename', obj: sl.selectedObj.obj, vol: sl.selectedObj.vol ?? -1, name: nextName.trim() });
        }
      } else if ((ui === 'number' || ui === 'clone')) {
        const valStr = prompt(r.label || r.title || 'Value:', String(r.value ?? 1));
        const val = parseInt(valStr || '', 10);
        if (Number.isFinite(val) && val > 0) {
          await slicerRunObjectMenu(r.id || id, { value: val, arrange: true });
          return;
        }
      } else if (ui === 'confirm') {
        if (confirm(r.text || 'Confirm?')) {
          await slicerRunObjectMenu(r.id || id, { confirmed: true });
          return;
        }
      } else if (ui === 'layers') {
        sl.objectLayerMode = true;
        sl.selectedRange = null;
      } else if (ui === 'gizmo' && r.gizmo) {
        const g = String(r.gizmo);
        const low = g.toLowerCase();
        if (low === 'move' || low === 'rotate' || low === 'scale') sl.gizmoTab = low;
        await slicerGizmoCall('set', { name: g }, false);
      } else if (ui === 'imex_mode') {
        openSlicerImexModeModal(r);
      }
      sl.gizmoInfoKey = '';
      sl.gizmoDataKey = '';
      sl.layersObjKey = '';
      sl.fullConfigKey = '';
      renderSlicerTab(true);
    } catch (e) {
      toast(s.slicerObjects || 'Objects', e.message, 'error');
    }
  }

  function hideSlicerContextMenu() {
    const old = document.getElementById('slCtxMenu');
    if (old) old.remove();
  }

  function showSlicerContextMenu(clientX, clientY, items) {
    hideSlicerContextMenu();
    if (!Array.isArray(items) || items.length === 0) return;
    const menu = document.createElement('div');
    menu.id = 'slCtxMenu';
    menu.className = 'slicer-ctx-menu';
    const renderItems = (list) => list.map(it => {
      if (it.separator) return '<hr class="slicer-sep">';
      const dis = it.enabled === false ? 'disabled' : '';
      if (Array.isArray(it.children) && it.children.length > 0) {
        return `<div class="slicer-menu-hdr">${esc(it.label || '')}</div>` +
          it.children.filter(c => !c.separator).map(c => `<button type="button" class="slicer-menu-item sl-ctx-item" data-menu-id="${esc(c.id)}" ${c.enabled === false ? 'disabled' : ''}><span>${c.checked ? '✓ ' : ''}${esc(c.label || '')}</span></button>`).join('');
      }
      return `<button type="button" class="slicer-menu-item sl-ctx-item" data-menu-id="${esc(it.id)}" ${dis}><span>${it.checked ? '✓ ' : ''}${esc(it.label || '')}</span></button>`;
    }).join('');
    menu.innerHTML = renderItems(items);
    document.body.appendChild(menu);
    const mw = menu.offsetWidth || 220;
    const mh = menu.offsetHeight || 260;
    const x = Math.max(8, Math.min(window.innerWidth - mw - 8, clientX));
    const y = Math.max(8, Math.min(window.innerHeight - mh - 8, clientY));
    menu.style.left = `${x}px`;
    menu.style.top = `${y}px`;
    menu.querySelectorAll('.sl-ctx-item').forEach(btn => {
      btn.onclick = () => {
        const id = btn.dataset.menuId;
        hideSlicerContextMenu();
        if (id) slicerRunObjectMenu(id);
      };
    });
    const onDocDown = (ev) => {
      if (!menu.contains(ev.target)) {
        hideSlicerContextMenu();
        document.removeEventListener('pointerdown', onDocDown, true);
      }
    };
    setTimeout(() => document.addEventListener('pointerdown', onDocDown, true), 0);
  }

  async function slicerGizmoCall(action, payload = {}, rerender = true) {
    const sl = appState.slicer;
    const s = S();
    const res = await apiJson('/api/slicer/gizmo', { method: 'POST', body: JSON.stringify({ action, ...payload }) });
    if (res.state) sl.state = res.state;
    if (res.error) toast(s.slicerTitle || 'OrcaSlicer', res.error, 'error');
    if (res.warning) toast(s.slicerTitle || 'OrcaSlicer', res.warning, 'warning');
    if (res.notice) toast(s.slicerTitle || 'OrcaSlicer', res.notice, 'info');
    sl.gizmoDataKey = '';
    sl.gizmoInfoKey = '';
    const gName = sl.state?.activeGizmo || '';
    if (action === 'cut_info' || action === 'cut_set' || action === 'cut_groove' || action === 'cut_connectors_edit' || action === 'cut_connector_params' || action === 'cut_connectors_clear') {
      sl.gizmoData.cut = res;
    } else if (action === 'paint_state' || action === 'paint_set' || action === 'paint_gap_fill' || action === 'paint_erase_all') {
      sl.gizmoData.paint = res;
    } else if (action === 'brim_state' || action === 'brim_set' || action === 'brim_action') {
      sl.gizmoData.brim = res;
    } else if (action === 'boolean_state' || action === 'boolean_set' || action === 'boolean_apply') {
      sl.gizmoData.boolean = res.boolean || res;
    } else if (action === 'text_state' || action === 'text_set' || action === 'text_style') {
      sl.gizmoData.text = res;
    } else if (action === 'measure_state' || action === 'measure_command') {
      sl.gizmoData.measure = res;
    } else if (action === 'simplify_state' || action === 'simplify_set' || action === 'simplify_apply') {
      sl.gizmoData.simplify = res;
    } else if (action === 'vlh_state' || action === 'vlh_command') {
      sl.gizmoData.vlh = res;
    } else if (action === 'align_state' || action === 'align_run') {
      sl.gizmoData.align = res;
    } else if (action === 'info' || action === 'input') {
      sl.gizmoInfo = res;
    }
    if (gName === 'Simplify') {
      const sp = sl.gizmoData.simplify || {};
      if (sp.running || sp.cancelling || (!sp.ready && !sp.error)) {
        if (sl.simplifyTimer) clearTimeout(sl.simplifyTimer);
        sl.simplifyTimer = setTimeout(async () => {
          sl.simplifyTimer = null;
          if (appState.tab === 'slicer' && sl.state?.activeGizmo === 'Simplify') {
            try { await slicerGizmoCall('simplify_state', {}, true); } catch (_) {}
          }
        }, 250);
      }
    }
    if (rerender) renderSlicerTab(true);
    else scheduleViewportFrame(10);
    return res;
  }

  async function slicerSectionCall(action, payload = {}, rerender = true) {
    const sl = appState.slicer;
    const res = await apiJson('/api/slicer/section', { method: 'POST', body: JSON.stringify({ action, ...payload }) });
    sl.sectionState = res;
    if (res.state) sl.state = res.state;
    if (rerender) renderSlicerTab(true);
    else scheduleViewportFrame(10);
    return res;
  }

  async function ensureActiveGizmoData(st) {
    const sl = appState.slicer;
    if (sl.mode !== 'full' || st.previewShown) return;
    const g = st.activeGizmo || '';
    if (!g) return;
    const key = `${g}|${st.gizmoRevision || 0}|${st.modeVersion || 0}|${sl.gizmoCoords}|${JSON.stringify(st.project?.selection || [])}`;
    if (sl.gizmoDataKey === key) return;
    sl.gizmoDataKey = key;
    try {
      if (g === 'Move' || g === 'Rotate' || g === 'Scale') {
        const coords = (g === 'Rotate' || (st.project?.selection || []).length > 1) ? 'world' : sl.gizmoCoords;
        sl.gizmoInfo = await apiJson('/api/slicer/gizmo', { method: 'POST', body: JSON.stringify({ action: 'info', coords }) });
        if (g === 'Move') {
          sl.gizmoData.align = await apiJson('/api/slicer/gizmo', { method: 'POST', body: JSON.stringify({ action: 'align_state', parent: !!sl.gizmoData.alignParent }) });
        }
      } else if (SLICER_PAINT_GIZMOS.has(g)) {
        sl.gizmoData.paint = await apiJson('/api/slicer/gizmo', { method: 'POST', body: JSON.stringify({ action: 'paint_state' }) });
      } else if (g === 'Cut') {
        sl.gizmoData.cut = await apiJson('/api/slicer/gizmo', { method: 'POST', body: JSON.stringify({ action: 'cut_info' }) });
      } else if (g === 'Brim ears') {
        sl.gizmoData.brim = await apiJson('/api/slicer/gizmo', { method: 'POST', body: JSON.stringify({ action: 'brim_state' }) });
      } else if (g === 'Mesh boolean') {
        sl.gizmoData.boolean = await apiJson('/api/slicer/gizmo', { method: 'POST', body: JSON.stringify({ action: 'boolean_state' }) });
      } else if (g === 'Text shape') {
        sl.gizmoData.text = await apiJson('/api/slicer/gizmo', { method: 'POST', body: JSON.stringify({ action: 'text_state' }) });
      } else if (g === 'Measure' || g === 'Assemble') {
        sl.gizmoData.measure = await apiJson('/api/slicer/gizmo', { method: 'POST', body: JSON.stringify({ action: 'measure_state' }) });
      } else if (g === 'Simplify') {
        const sp = await apiJson('/api/slicer/gizmo', { method: 'POST', body: JSON.stringify({ action: 'simplify_state' }) });
        sl.gizmoData.simplify = sp;
        if (sp.running || sp.cancelling || (!sp.ready && !sp.error)) {
          if (sl.simplifyTimer) clearTimeout(sl.simplifyTimer);
          sl.simplifyTimer = setTimeout(async () => {
            sl.simplifyTimer = null;
            if (appState.tab === 'slicer' && sl.state?.activeGizmo === 'Simplify') {
              try { await slicerGizmoCall('simplify_state', {}, true); } catch (_) {}
            }
          }, 250);
        }
      } else if (g === 'Variable layer height') {
        sl.gizmoData.vlh = await apiJson('/api/slicer/gizmo', { method: 'POST', body: JSON.stringify({ action: 'vlh_state' }) });
      }
    } catch (_) {}
  }

  function openSlicerImexModeModal(data) {
    const s = S();
    const plate = Number(data.plate ?? appState.slicer.state?.currentPlate ?? 0);
    const items = Array.isArray(data.items) ? data.items : [];
    openModal(`
      <div class="card-header"><h3 class="card-title">${esc(s.slicerImexMode || 'IMEX Mode')}</h3><button class="btn btn-sm" id="slImexModClose" type="button">✕</button></div>
      ${data.warning ? `<div class="banner-warn" style="margin-bottom:8px">${esc(data.warning)}</div>` : ''}
      <div class="col-stack" style="gap:6px">
        ${items.map(it => `<button type="button" class="btn ${it.checked ? 'btn-primary' : ''}" data-imex-mod="${it.index}" ${it.enabled === false ? 'disabled' : ''}>${it.checked ? '✓ ' : ''}${esc(it.label || '')}</button>`).join('')}
      </div>
    `);
    document.getElementById('slImexModClose').onclick = closeModal;
    document.querySelectorAll('[data-imex-mod]').forEach(el => {
      el.onclick = async () => {
        closeModal();
        await slicerPost('/api/slicer/project/action', { action: 'plate_imex_mode', plate, mode: Number(el.dataset.imexMod) });
        renderSlicerTab(true);
      };
    });
  }

  async function openSlicerPlateDialog(plateIdx) {
    const s = S();
    let d;
    try {
      d = await slicerPost('/api/slicer/project/action', { action: 'plate_dialog', plate: plateIdx });
    } catch (e) { toast(s.slicerPlateSettings || 'Plate Settings', e.message, 'error'); return; }
    let name = d.name || '';
    let bedType = Number(d.bed_type ?? 0);
    let seqMode = Number(d.first_layer_seq_choice ?? d.print_seq ?? 0);
    const bedTypes = d.bed_types || [];
    const seqChoices = d.first_layer_seq_choices || d.seq_choices || [];
    const render = () => {
      openModal(`
        <div class="card-header"><h3 class="card-title">${esc(d.title || s.slicerPlateSettings || 'Plate Settings')} #${plateIdx + 1}</h3><button class="btn btn-sm" id="slPdClose" type="button">✕</button></div>
        <div class="col-stack" style="gap:10px">
          <div class="field"><label>${esc(d.name_label || 'Name')}</label><input class="input" id="slPdName" value="${esc(name)}"></div>
          ${bedTypes.length ? `<div class="field"><label>${esc(d.bed_type_label || s.slicerBedType || 'Bed Type')}</label><select class="select" id="slPdBed">${bedTypes.map(bt => `<option value="${bt.value}" ${Number(bt.value) === bedType ? 'selected' : ''}>${esc(bt.label || '')}</option>`).join('')}</select></div>` : ''}
          ${seqChoices.length ? `<div class="field"><label>${esc(d.seq_label || 'First layer filament sequence')}</label><select class="select" id="slPdSeq">${seqChoices.map((c, ci) => `<option value="${ci}" ${ci === seqMode ? 'selected' : ''}>${esc(typeof c === 'string' ? c : (c.label || ''))}</option>`).join('')}</select></div>` : ''}
        </div>
        <div class="row" style="justify-content:flex-end;margin-top:14px;gap:6px">
          <button class="btn" id="slPdCancel" type="button">${esc(s.cancel || 'Cancel')}</button>
          <button class="btn btn-primary" id="slPdOk" type="button">OK</button>
        </div>
      `);
      document.getElementById('slPdClose').onclick = closeModal;
      document.getElementById('slPdCancel').onclick = closeModal;
      document.getElementById('slPdOk').onclick = async () => {
        const nextName = document.getElementById('slPdName')?.value ?? name;
        const nextBed = document.getElementById('slPdBed') ? Number(document.getElementById('slPdBed').value) : bedType;
        const nextSeq = document.getElementById('slPdSeq') ? Number(document.getElementById('slPdSeq').value) : seqMode;
        closeModal();
        await slicerPost('/api/slicer/project/action', {
          action: 'plate_dialog_apply',
          plate: plateIdx,
          name: nextName,
          bed_type: nextBed,
          first_layer_seq_choice: nextSeq
        });
        renderSlicerTab(true);
      };
    };
    render();
  }

  function openSlicerScaleAllModal(item) {
    const s = S();
    const oldVal = Number(item.value || 0);
    openModal(`
      <div class="card-header"><h3 class="card-title">${esc(s.slicerScaleAllTitle || 'Scale All')}</h3><button class="btn btn-sm" id="slScClose" type="button">✕</button></div>
      <div class="field"><label>${esc(item.text || '')}</label><input class="input" id="slScVal" type="number" step="0.01" value="${oldVal.toFixed(2)}"></div>
      <div class="row" style="justify-content:flex-end;margin-top:14px;gap:6px">
        <button class="btn" id="slScCancel" type="button">${esc(s.cancel || 'Cancel')}</button>
        <button class="btn btn-primary" id="slScOk" type="button">OK</button>
      </div>
    `);
    document.getElementById('slScClose').onclick = closeModal;
    document.getElementById('slScCancel').onclick = closeModal;
    document.getElementById('slScOk').onclick = async () => {
      const next = Number(String(document.getElementById('slScVal').value).replace(',', '.'));
      closeModal();
      if (Number.isFinite(next) && next > 0) {
        await slicerGizmoCall('measure_command', { what: 'scale', value: next, old: oldVal });
      }
    };
  }

  async function openSlicerFontPicker(currentFont, onPick) {
    const s = S();
    let fonts = appState.slicer.gizmoData.textFonts;
    if (!Array.isArray(fonts)) {
      try {
        const res = await apiJson('/api/slicer/gizmo', { method: 'POST', body: JSON.stringify({ action: 'text_fonts' }) });
        fonts = (res.fonts || []).map(f => typeof f === 'string' ? f : (f.name || '')).filter(Boolean);
        appState.slicer.gizmoData.textFonts = fonts;
      } catch (_) { fonts = []; }
    }
    let filter = '';
    const render = () => {
      const shown = fonts.filter(f => !filter || f.toLowerCase().includes(filter.toLowerCase()));
      openModal(`
        <div class="card-header"><h3 class="card-title">Font</h3><button class="btn btn-sm" id="slFpClose" type="button">✕</button></div>
        <input class="input" id="slFpSearch" placeholder="${esc(s.slicerSearchSettings || 'Search...')}" value="${esc(filter)}" style="margin-bottom:8px">
        <div class="col-stack" style="max-height:50vh;overflow:auto;gap:3px">
          ${shown.map(f => `<button type="button" class="btn btn-sm ${f === currentFont ? 'btn-primary' : ''}" data-fp-font="${esc(f)}" style="justify-content:flex-start">${esc(f)}</button>`).join('')}
        </div>
      `);
      document.getElementById('slFpClose').onclick = closeModal;
      document.getElementById('slFpSearch').oninput = (e) => {
        filter = e.target.value;
        render();
        const el = document.getElementById('slFpSearch');
        if (el) { el.focus(); el.setSelectionRange(filter.length, filter.length); }
      };
      document.querySelectorAll('[data-fp-font]').forEach(el => {
        el.onclick = () => { closeModal(); onPick(el.dataset.fpFont); };
      });
    };
    render();
  }

  async function openSlicerObjectMenuModal() {
    const s = S();
    let menu;
    try { menu = await apiJson('/api/slicer/objects/menu'); } catch (e) { toast(s.slicerObjects || 'Actions', e.message, 'error'); return; }
    const renderItems = (items) => (items || []).map(it => {
      if (it.separator) return '<hr class="slicer-sep">';
      const dis = it.enabled === false ? 'disabled' : '';
      if (Array.isArray(it.children) && it.children.length > 0) {
        return `<div class="col-stack" style="gap:3px;padding:4px 0"><div class="subtext" style="font-weight:700">${esc(it.label || '')}</div><div class="slicer-chips-row">${it.children.filter(c => !c.separator).map(c => `<button class="btn btn-sm sl-objmenu-run" data-menu-id="${esc(c.id)}" ${c.enabled === false ? 'disabled' : ''} type="button">${esc(c.label || '')}</button>`).join('')}</div></div>`;
      }
      return `<button class="btn btn-sm sl-objmenu-run" data-menu-id="${esc(it.id)}" ${dis} type="button" style="justify-content:flex-start">${it.checked ? '✓ ' : ''}${esc(it.label || '')}</button>`;
    }).join('');
    openModal(`
      <div class="card-header"><h3 class="card-title">${esc(s.slicerTransformTitle || 'Object Actions')}</h3><button class="btn btn-sm" id="slObjMenuClose" type="button">✕</button></div>
      <div class="col-stack" style="max-height:60vh;overflow:auto;gap:4px">${renderItems(menu.items)}</div>
    `);
    document.getElementById('slObjMenuClose').onclick = closeModal;
    document.querySelectorAll('.sl-objmenu-run').forEach(el => {
      el.onclick = () => {
        const id = el.dataset.menuId;
        closeModal();
        if (id) slicerRunObjectMenu(id);
      };
    });
  }

  async function renderSlicerTab(forceReload = false) {
    const main = document.getElementById('mainContent');
    const s = S();
    const sl = appState.slicer;

    if (!sl.state) {
      main.innerHTML = `<div class="card row"><div class="spinner"></div><span>${esc(s.loading || 'Loading...')}</span></div>`;
      await loadSlicerState(true);
      return;
    }

    const st = sl.state;

    if (Array.isArray(st.asks) && st.asks.length > 0) {
      handleSlicerAsk(st.asks);
    }

    if (!st.available) {
      main.innerHTML = `
        <div class="card col-stack">
          <div class="card-header"><h3 class="card-title">${esc(s.slicerUnavailableTitle || 'OrcaSlicer native core unavailable')}</h3></div>
          <p class="subtext">${esc(s.slicerUnavailableDesc || 'Requires liborcacore.so inside the Linux Docker container.')}</p>
          ${st.loadError ? `<div class="banner-error">${esc(st.loadError)} (${esc(st.arch || '')})</div>` : ''}
        </div>
      `;
      return;
    }

    if (!st.ready) {
      main.innerHTML = `
        <div class="card col-stack" style="max-width:560px;margin:24px auto;text-align:center;align-items:center">
          <h3 class="card-title">${esc(s.slicerStartupTitle || 'OrcaSlicer Engine')}</h3>
          ${st.starting ? `<div class="spinner"></div><div class="subtext">${esc(st.startupStep || s.slicerStarting || 'Starting...')}</div>` : ''}
          ${st.startupError ? `<div class="banner-error" style="width:100%">${esc(st.startupError)}</div>` : ''}
          ${!st.starting ? `<button class="btn btn-primary" id="btnSlicerInit" type="button">${esc(s.slicerInitBtn || 'Start OrcaSlicer')}</button>` : ''}
        </div>
      `;
      const btnInit = document.getElementById('btnSlicerInit');
      if (btnInit) {
        btnInit.onclick = async () => {
          btnInit.disabled = true;
          try {
            await slicerPost('/api/slicer/init');
          } catch (e) {
            toast(s.slicerTitle || 'OrcaSlicer', e.message, 'error');
          }
          renderSlicerTab(true);
        };
      }
      return;
    }

    await ensureSlicerAssets();
    await ensureActiveGizmoData(st);

    const sig = slicerViewSig(st);
    if (!forceReload && sl.renderSig === sig && document.getElementById('slicerStage')) {
      if (!sl.vpBlobUrl || sl.vpLastVer !== (st.viewportVersion || 0)) {
        scheduleViewportFrame(10);
      }
      return;
    }
    sl.renderSig = sig;

    const presets = st.presets || {};
    const project = st.project || {};
    const printer = presets.printer || {};
    const process = presets.process || {};
    const filaments = presets.filaments || [];
    const area = presets.filament_area || {};
    const physical = Array.isArray(area.physical) ? area.physical : filaments.map((_, i) => i);
    const semm = !!area.semm;
    const objects = project.objects || [];
    const plates = project.plates || [];
    const selection = project.selection || [];
    if (sl.selectedObj && !objects[sl.selectedObj.obj]) {
      sl.selectedObj = null;
      sl.objectLayerMode = false;
      sl.selectedRange = null;
    }
    if (!sl.selectedObj && selection.length === 1 && objects[selection[0].obj]) {
      sl.selectedObj = { obj: selection[0].obj, vol: selection[0].vol ?? -1 };
    }
    const curPlate = st.currentPlate || 0;
    const preview = st.preview || {};
    const layers = preview.layers || [];
    const lr = preview.layer_range || [0, Math.max(0, layers.length - 1)];
    const viewTypes = preview.legend?.view_types || preview.view_types || [];
    const curViewType = preview.view_type;
    const summaryPairs = extractSlicerSummaryPairs(st, s);
    const hasKlipper = !!(appState.activeProfile && appState.activeProfile.name);
    const printerToolheads = (appState.printer?.toolheads || []).slice().sort((a, b) => (a.index ?? 0) - (b.index ?? 0));
    const hasMultiHeads = printerToolheads.length > 1;
    const multiAceState = appState.printer?.multiAce || {};
    const headFeederMap = multiAceState.headFeederMap || {};
    const headManualSet = new Set(multiAceState.headManualList || []);
    const hasFeederMeta = Object.keys(headFeederMap).length > 0 || printerToolheads.some(th => !!th.feeder);
    const aceSlots = (appState.printer?.aceUnitStates || []).flatMap((u, uIdx) =>
      (u.slots || []).map((slot, sIdx) => ({ ...slot, unitIndex: uIdx, slotIndex: sIdx }))
    );
    const hasRealAce = aceSlots.some(hasRealAceSlot);
    const externalLoadedHeads = hasRealAce ? printerToolheads.filter(th => {
      const loadedOrMat = th.filamentLoaded === true || !!String(th.filamentMaterial || '').trim();
      if (!loadedOrMat || th.aceIndex != null) return false;
      const isManual = !!th.manual || headManualSet.has(th.index);
      if (isManual) return true;
      if (hasFeederMeta) {
        const f = headFeederMap[String(th.index)];
        return f !== undefined ? !!f : !!th.feeder;
      }
      return th.aceSlot == null && String(multiAceState.mode || '').toLowerCase() !== 'multi';
    }) : [];
    const syncFilamentsLabel = (aceSlots.length > 0 && hasMultiHeads)
      ? (s.slicerSyncAceHeads || 'Sync ACE + hlavy')
      : (aceSlots.length > 0 ? (s.slicerSyncAce || 'Sync ACE') : (s.slicerSyncHeads || 'Sync Heads'));

    const cfgType = sl.mode === 'quick' ? 'print' : (sl.fullTab === 'filament' ? 'filament' : sl.fullTab === 'printer' ? 'printer' : 'print');
    const objTarget = (sl.mode === 'full' && sl.fullTab === 'objects') ? sl.selectedObj : null;
    const activeRange = (objTarget && !sl.objectLayerMode && sl.selectedRange) ? sl.selectedRange : null;
    const cfg = (sl.mode === 'quick' || ['process', 'filament', 'printer'].includes(sl.fullTab) || (objTarget && !sl.objectLayerMode))
      ? await loadSlicerConfig(cfgType, objTarget ? objTarget.obj : null, objTarget ? (objTarget.vol ?? -1) : -1, activeRange)
      : null;

    if (sl.mode === 'full' && cfg && Number(cfg.mode ?? 2) < 2 && !sl.userPickedMode && !sl.autoPromotedExpert) {
      if (await promoteFullOrcaToExpertIfNeeded(cfg)) {
        renderSlicerTab(true);
        return;
      }
    }

    const [printerList, filamentList, processList] = await Promise.all([
      loadPresetList('printer'),
      loadPresetList('filament'),
      loadPresetList('print')
    ]);

    if (sl.mode === 'full' && sl.fullTab === 'printer' && slicerValue(cfg, 'is_imex', 0) === '1' && !sl.imexState) {
      try { sl.imexState = await apiJson('/api/slicer/custom/imex'); } catch (_) {}
    }
    if (sl.mode === 'full' && sl.fullTab === 'printer' && sl.appConfigs.imex_pre_slice_warnings === undefined) {
      try {
        const ac = await apiJson('/api/slicer/app-config?key=imex_pre_slice_warnings');
        sl.appConfigs.imex_pre_slice_warnings = ac.value !== 'false';
      } catch (_) {}
    }
    if (sl.mode === 'full' && sl.fullTab === 'objects' && selection.length > 0) {
      const gKey = `${sig}`;
      if (sl.gizmoInfoKey !== gKey) {
        try {
          sl.gizmoInfo = await apiJson('/api/slicer/gizmo', { method: 'POST', body: JSON.stringify({ action: 'info', coords: sl.gizmoCoords }) });
          sl.gizmoInfoKey = gKey;
        } catch (_) {}
      }
    }
    if (sl.mode === 'full' && sl.fullTab === 'objects' && sl.objectLayerMode && objTarget) {
      const lKey = `${objTarget.obj}|${st.modeVersion}|${objects.length}`;
      if (sl.layersObjKey !== lKey) {
        try {
          const lrRes = await apiJson('/api/slicer/objects/layers', { method: 'POST', body: JSON.stringify({ action: 'state', obj: objTarget.obj }) });
          sl.layersState = lrRes.layers || lrRes;
          sl.layersObjKey = lKey;
        } catch (_) {}
      }
    }

    const layerVal = slicerValue(cfg, 'layer_height', 0) || '0.20';
    const infillRaw = slicerValue(cfg, 'sparse_infill_density', 0) || '15%';
    const infillPct = Math.round(parseFloat(infillRaw) || 15);
    const infillUsesPct = infillRaw.includes('%');
    const wallLoops = parseInt(slicerValue(cfg, 'wall_loops', 0) || '2', 10) || 2;
    const supVal = slicerValue(cfg, 'enable_support', 0);
    const supportOn = supVal === '1' || supVal === 'true';
    const curSupType = slicerValue(cfg, 'support_type', 0) || 'normal(auto)';
    const curBrim = slicerValue(cfg, 'brim_type', 0) || 'auto_brim';

    const buildPresetSelectHtml = (list, selectedName, idAttr) => {
      const effectiveList = (selectedName && !list.some(it => it.name === selectedName))
        ? [{ name: selectedName, label: selectedName, compatible: false, system: true }, ...list]
        : list;
      const groups = { project: [], user: [], system: [] };
      for (const item of effectiveList) {
        if (item.project) groups.project.push(item);
        else if (item.user) groups.user.push(item);
        else groups.system.push(item);
      }
      const mkOpts = (arr) => arr.map(it =>
        `<option value="${esc(it.name)}" ${it.name === selectedName ? 'selected' : ''}>${esc(it.label || it.name)}${it.compatible === false ? ' (!)' : ''}</option>`
      ).join('');
      return `
        <select class="select" id="${idAttr}">
          ${groups.project.length ? `<optgroup label="Project">${mkOpts(groups.project)}</optgroup>` : ''}
          ${groups.user.length ? `<optgroup label="User">${mkOpts(groups.user)}</optgroup>` : ''}
          <optgroup label="System">${mkOpts(groups.system)}</optgroup>
        </select>
      `;
    };

    const buildImexHtml = () => {
      const im = sl.imexState;
      if (!im) return `<span class="subtext">${esc(s.loading || 'Loading...')}</span>`;
      const str = im.strings || {};
      const cols = Math.max(1, Number(im.cols) || 1);
      const rows = im.rows || [];
      return `
        <div class="col-stack" style="gap:6px">
          <div class="row-between">
            <button class="btn btn-sm btn-primary" id="slImexAddBtn" type="button">${esc(str.add || s.slicerImexAddMode || '+ Add Mode')}</button>
            <div class="row" style="gap:6px">${(im.legend || []).map(l => `<span class="chip" title="${esc(l.hint || '')}"><span class="slicer-legend-swatch" style="background:${esc(l.color)}"></span>${esc(l.label || '')}</span>`).join('')}</div>
          </div>
          ${rows.map((r, ri) => `
            <div class="slicer-imex-row">
              <div class="row-between" style="gap:6px">
                ${r.primary ? `<strong>${esc(r.name)}</strong>` : `<input class="input sl-imex-name" data-imex-row="${ri}" value="${esc(r.name || '')}" placeholder="${esc(str.name_hint || '')}" style="max-width:165px">`}
                <div class="row" style="gap:4px">
                  ${!r.primary ? `<button class="btn btn-sm btn-danger sl-imex-rem" data-imex-row="${ri}" type="button">✕</button>` : ''}
                  ${r.reset === 'undo' ? `<button class="btn btn-sm sl-imex-reset" data-imex-row="${ri}" type="button">↺</button>` : ''}
                </div>
              </div>
              <div class="row" style="gap:8px;align-items:flex-start">
                <div class="slicer-imex-tiles" style="grid-template-columns:repeat(${cols},minmax(34px,auto))">
                  ${(r.tiles || []).map((t, ti) => `<button type="button" class="slicer-imex-tile sl-imex-tile" data-imex-row="${ri}" data-imex-tile="${ti}" style="background:${esc(t.bg)};color:${esc(t.fg)}" ${t.enabled === false ? 'disabled' : ''}>${esc(t.label || '')}</button>`).join('')}
                </div>
                <textarea class="textarea sl-imex-gcode" data-imex-row="${ri}" style="flex:1;min-height:54px;font-family:ui-monospace,monospace;font-size:11px">${esc(r.gcode || '')}</textarea>
              </div>
            </div>
          `).join('')}
        </div>
      `;
    };

    const buildFullSettingsHtml = () => {
      if (!cfg || !sl.layout || !sl.schema) {
        return `<div class="row"><div class="spinner"></div><span class="subtext">${esc(s.loading || 'Loading...')}</span></div>`;
      }
      const tabKey = objTarget ? 'object' : ((sl.fullTab === 'objects' || sl.fullTab === 'process') ? 'print' : sl.fullTab);
      const layoutTab = (sl.fullTab === 'objects' || sl.fullTab === 'process') ? 'print' : sl.fullTab;
      const pages = buildSlicerVisiblePages(layoutTab, cfg, sl.schema, sl.layout, sl.extruderIdx, !!objTarget);
      let pageIdx = sl.fullPageIdx[tabKey] || 0;
      if (pageIdx >= pages.length) pageIdx = 0;
      const curPage = pages[pageIdx];
      const shownPages = sl.search.trim() ? pages : (curPage ? [curPage] : []);
      const showExtruder = !sl.search.trim() && layoutTab === 'printer' && (cfg.extruders || 1) > 1 && (
        curPage?.rawTitle === 'Extruder' ||
        (curPage?.groups || []).some(g => (g.lines || []).some(l => l.idx === 'extruder_idx' || l.expand))
      );
      const dirtyArr = cfg.dirty || [];
      const activePresetObj = layoutTab === 'printer' ? printer : layoutTab === 'filament' ? (filaments[0] || {}) : process;
      const presetListForTab = layoutTab === 'printer' ? printerList : layoutTab === 'filament' ? filamentList : processList;

      let groupsHtml = '';
      for (const pg of shownPages) {
        for (const grp of (pg.groups || [])) {
          const lines = expandLayoutLines(grp.lines, sl.layout.lists);
          const rows = lines.map(ln => buildSlicerRowModel(ln, cfg, sl.schema, sl.layout, sl.extruderIdx, sl.search.trim())).filter(Boolean);
          const nonSepCount = rows.filter(r => !r.sep).length;
          if (nonSepCount === 0) continue;
          const groupTitle = sl.search.trim() ? `${pg.title || ''} › ${grp.title || ''}` : (grp.title || pg.title || '');
          let bodyRows = [];
          for (let ri = 0; ri < rows.length; ri++) {
            const r = rows[ri];
            if (r.sep) {
              if (bodyRows.length > 0 && bodyRows[bodyRows.length - 1] !== '<hr class="slicer-sep">') {
                bodyRows.push('<hr class="slicer-sep">');
              }
              continue;
            }
            if (r.customKey) {
              if (r.customKey === 'widget:Modes') {
                bodyRows.push(`<div class="col-stack" style="gap:4px"><div class="slicer-param-label">${esc(r.label)}</div>${buildImexHtml()}</div>`);
              } else if (r.customDef?.type === 'app_bool' && r.customDef.app_config) {
                const appKey = r.customDef.app_config;
                const on = sl.appConfigs[appKey] !== false;
                bodyRows.push(`
                  <div class="slicer-param-row" title="${esc(r.tooltip || '')}">
                    <div class="slicer-param-label">${esc(r.label)}</div>
                    <div class="slicer-param-ctrl"><input type="checkbox" class="sl-app-bool" data-app-key="${esc(appKey)}" ${on ? 'checked' : ''}></div>
                  </div>
                `);
              } else {
                bodyRows.push(`
                  <div class="slicer-param-row" title="${esc(r.tooltip || '')}">
                    <div class="slicer-param-label ${r.dirty ? 'dirty' : ''}">${esc(r.label)}</div>
                    <div class="slicer-param-ctrl"><button class="btn btn-sm sl-custom-btn" data-custom-key="${esc(r.customKey)}" type="button">${esc(s.slicerSetCustom || 'Set…')}</button></div>
                  </div>
                `);
              }
              continue;
            }
            const firstOpt = r.options[0];
            const firstIdx = resolveSlicerIdx(firstOpt, sl.extruderIdx);
            const firstDef = resolveSlicerOptionDef(sl.schema, sl.layout, firstOpt) || {};
            const dirty = r.options.some(o => slicerIsDirty(cfg, o.key, resolveSlicerIdx(o, sl.extruderIdx)));
            const sysDiff = r.options.some(o => slicerIsSysDiff(cfg, o.key, resolveSlicerIdx(o, sl.extruderIdx)));
            const resetKey = (Array.isArray(cfg.values?.[firstOpt.key]) && firstOpt.idx != null) ? `${firstOpt.key}#${firstIdx}` : firstOpt.key;
            const firstVal = slicerValue(cfg, firstOpt.key, firstIdx);
            const isOverridden = firstVal !== '' && firstVal !== 'nil';
            const ovDefault = String(firstDef.default || '').split(',')[0] || '0';
            const fullW = !!(firstOpt.overrides?.full_width ?? firstDef.full_width) || !!(firstOpt.overrides?.is_code ?? firstDef.is_code) || !!firstDef.multiline;
            bodyRows.push(`
              <div class="slicer-param-row ${fullW ? 'full-width' : ''}" title="${esc(r.tooltip || '')}">
                <div class="slicer-param-label ${dirty ? 'dirty' : ''}">
                  ${dirty ? `<button class="btn btn-sm sl-opt-reset" data-reset-key="${esc(resetKey)}" data-reset-to="saved" title="${esc(s.slicerResetDefault || 'Reset')}" type="button" style="padding:1px 5px">↺</button>`
                    : (sysDiff && cfg.has_parent ? `<button class="btn btn-sm sl-opt-reset" data-reset-key="${esc(resetKey)}" data-reset-to="system" title="${esc(s.slicerResetSystem || 'Reset to system')}" type="button" style="padding:1px 5px">🔓</button>` : '')}
                  ${r.overrideFlag ? `<input type="checkbox" class="sl-opt-override" data-opt-key="${esc(firstOpt.key)}" data-opt-idx="${Array.isArray(cfg.values?.[firstOpt.key]) ? firstIdx : -1}" data-ov-default="${esc(ovDefault === 'nil' ? '0' : ovDefault)}" title="${esc(s.slicerOverrideHint || 'Override')}" ${isOverridden ? 'checked' : ''}>` : ''}
                  <span>${esc(r.label)}</span>
                </div>
                <div class="slicer-param-ctrl">
                  ${r.options.map(o => renderSlicerParamControlHtml(o, cfg, sl.schema, sl.layout, sl.extruderIdx, r.options.length > 1)).join('')}
                </div>
              </div>
            `);
          }
          if (bodyRows.length && bodyRows[bodyRows.length - 1] === '<hr class="slicer-sep">') bodyRows.pop();
          groupsHtml += `
            <div class="slicer-group">
              ${groupTitle ? `<div class="slicer-group-title">${esc(groupTitle)}</div>` : ''}
              ${bodyRows.join('')}
            </div>
          `;
        }
      }

      return `
        ${!objTarget ? `
          <div class="row" style="gap:6px">
            <div style="flex:1;min-width:140px">${buildPresetSelectHtml(presetListForTab, cfg.preset || activePresetObj.name || '', 'slFullPresetSel')}</div>
            <button class="btn btn-sm" id="slSavePresetBtn" type="button" title="${esc(s.slicerSavePreset || 'Save')}">💾</button>
            ${cfg.is_user ? `<button class="btn btn-sm btn-danger" id="slDelPresetBtn" type="button" title="${esc(s.slicerDeletePreset || 'Delete')}">🗑</button>` : ''}
            ${dirtyArr.length > 0 ? `<button class="btn btn-sm" id="slDiscardPresetBtn" type="button" title="${esc(s.slicerDiscardChanges || 'Discard')}">↺</button>` : ''}
          </div>
        ` : ''}
        <input class="input" id="slParamSearch" placeholder="${esc(s.slicerSearchSettings || 'Search settings...')}" value="${esc(sl.search)}">
        ${showExtruder ? `
          <div class="slicer-chips-row">
            ${Array.from({ length: cfg.extruders || 1 }, (_, i) => `
              <button class="btn btn-sm ${sl.extruderIdx === i ? 'btn-primary' : ''}" data-sl-ext="${i}" type="button">Extruder ${i + 1}</button>
            `).join('')}
          </div>
        ` : ''}
        ${!sl.search.trim() ? `
          <div class="slicer-pages-strip">
            ${pages.map((p, idx) => `
              <button class="btn btn-sm ${idx === pageIdx ? 'btn-primary' : ''}" data-sl-page="${idx}" type="button">${esc(p.title || `Page ${idx + 1}`)}</button>
            `).join('')}
          </div>
        ` : ''}
        <div class="slicer-settings-scroll">${groupsHtml || `<span class="subtext">${esc(s.slicerNoMatchingSettings || 'No matching settings')}</span>`}</div>
      `;
    };

    const buildTransformHtml = () => {
      if (selection.length === 0 || !sl.gizmoInfo || sl.gizmoInfo.empty) return '';
      const gi = sl.gizmoInfo;
      const single = !!gi.single;
      const coords = sl.gizmoTab === 'rotate' ? 'world' : sl.gizmoCoords;
      const numArr = (arr, d = 2) => [0, 1, 2].map(i => Number(arr?.[i] ?? 0).toFixed(d));
      const xyzInputs = (field, arr, unit) => {
        const vals = numArr(arr);
        return `
          <div class="slicer-transform-grid">
            <span class="subtext">${esc(field)}</span>
            ${vals.map((v, ax) => `<input class="input sl-gizmo-inp" data-gz-field="${esc(field)}" data-gz-axis="${ax}" data-gz-prev="${esc(v)}" value="${esc(v)}" style="min-width:0;padding:4px 6px">`).join('')}
            <span class="slicer-unit">${esc(unit)}</span>
          </div>
        `;
      };
      return `
        <div class="slicer-group" style="gap:8px">
          <div class="row-between">
            <div class="slicer-chips-row">
              <button class="btn btn-sm ${sl.gizmoTab === 'move' ? 'btn-primary' : ''}" data-gz-tab="move" type="button">${esc(s.slicerMove || 'Move')}</button>
              <button class="btn btn-sm ${sl.gizmoTab === 'rotate' ? 'btn-primary' : ''}" data-gz-tab="rotate" type="button">${esc(s.slicerRotate || 'Rotate')}</button>
              <button class="btn btn-sm ${sl.gizmoTab === 'scale' ? 'btn-primary' : ''}" data-gz-tab="scale" type="button">${esc(s.slicerScale || 'Scale')}</button>
            </div>
            ${single && sl.gizmoTab !== 'rotate' ? `
              <select class="select" id="slGizmoCoords" style="max-width:104px;padding:3px 6px;font-size:11px">
                <option value="world" ${coords === 'world' ? 'selected' : ''}>World</option>
                <option value="object" ${coords === 'object' ? 'selected' : ''}>Object</option>
              </select>
            ` : ''}
          </div>
          <div class="slicer-transform-grid"><span></span><strong style="color:#ff3c5b;text-align:center">X</strong><strong style="color:#64c818;text-align:center">Y</strong><strong style="color:#2f88e9;text-align:center">Z</strong><span></span></div>
          ${sl.gizmoTab === 'move' ? `
            ${xyzInputs('position', gi.position, 'mm')}
            <div class="row" style="gap:6px"><button class="btn btn-sm" id="slGizmoDrop" type="button">${esc(s.slicerDrop || 'Drop to bed')}</button></div>
          ` : sl.gizmoTab === 'rotate' ? `
            ${xyzInputs('rotation', gi.rotation, '°')}
            ${single ? xyzInputs('absolute_rotation', gi.absolute_rotation, '°') : ''}
            ${single ? `<div class="row"><button class="btn btn-sm" id="slGizmoResetRot" type="button">${esc(s.resetDefault || 'Reset')}</button></div>` : ''}
          ` : `
            ${xyzInputs('scale', gi.scale, '%')}
            ${xyzInputs('size', gi.size, 'mm')}
            <div class="row-between">
              <label class="row" style="gap:4px"><input type="checkbox" id="slGizmoUniform" ${sl.uniformScale ? 'checked' : ''}><span class="subtext">${esc(s.slicerUniformScale || 'Uniform')}</span></label>
              ${single ? `<button class="btn btn-sm" id="slGizmoResetScale" type="button">${esc(s.resetDefault || 'Reset')}</button>` : ''}
            </div>
          `}
        </div>
      `;
    };

    const buildObjectLayersHtml = () => {
      if (!objTarget || !sl.objectLayerMode) return '';
      const ls = sl.layersState || {};
      const lbl = ls.labels || {};
      const rngs = ls.ranges || [];
      return `
        <div class="slicer-group" style="gap:6px">
          <div class="row-between">
            <strong>${esc(lbl.title || s.slicerHeightRanges || 'Height Ranges')}</strong>
            <button class="btn btn-sm" id="slLayerModeClose" type="button">✕</button>
          </div>
          ${rngs.length === 0 ? `<span class="subtext">${esc(s.slicerNoObjects || 'No height ranges')}</span>` : rngs.map((rg, ri) => `
            <div class="row" style="gap:4px;flex-wrap:nowrap">
              <input class="input sl-layer-inp" data-l-idx="${ri}" data-l-field="min" value="${Number(rg.min).toFixed(2)}" style="min-width:56px;padding:4px 6px">
              <span class="subtext">–</span>
              <input class="input sl-layer-inp" data-l-idx="${ri}" data-l-field="max" value="${Number(rg.max).toFixed(2)}" style="min-width:56px;padding:4px 6px">
              <span class="subtext">H:</span>
              <input class="input sl-layer-inp" data-l-idx="${ri}" data-l-field="layer_height" value="${Number(rg.layer_height).toFixed(2)}" style="min-width:56px;padding:4px 6px">
              <button class="btn btn-sm sl-layer-add" data-l-idx="${ri}" type="button">+</button>
              <button class="btn btn-sm btn-danger sl-layer-del" data-l-idx="${ri}" type="button">✕</button>
            </div>
          `).join('')}
        </div>
      `;
    };

    const buildObjectsHtml = () => {
      const formatFilamentOpt = (fl, fi) => {
        const raw = String(fl?.name || '').trim();
        const shortName = raw ? raw.split('@')[0].trim() : '';
        return shortName ? `T${fi + 1} · ${shortName}` : `T${fi + 1}`;
      };
      const filamentColor = (idx1) => {
        const fl = filaments[Math.max(0, idx1 - 1)];
        const c = String(fl?.color || '').trim();
        return /^#[0-9a-fA-F]{6}/.test(c) ? c.slice(0, 7) : '#64748b';
      };
      const filamentContrast = (hex) => {
        const h = String(hex || '').replace('#', '');
        if (!/^[0-9a-fA-F]{6}$/.test(h)) return '#ffffff';
        const r = parseInt(h.slice(0, 2), 16);
        const g = parseInt(h.slice(2, 4), 16);
        const b = parseInt(h.slice(4, 6), 16);
        return (0.299 * r + 0.587 * g + 0.114 * b) > 152 ? '#111827' : '#ffffff';
      };
      const buildExtOptionsHtml = (selectedExt, includeDefault = false) => {
        const defOpt = includeDefault
          ? `<option value="0" ${!selectedExt ? 'selected' : ''} style="background:#1e293b;color:#f8fafc">-</option>`
          : '';
        if (filaments.length === 0) {
          const c = '#64748b';
          return `${defOpt}<option value="1" selected style="background:${c};color:#ffffff">T1</option>`;
        }
        return defOpt + filaments.map((f, fi) => {
          const col = filamentColor(fi + 1);
          const fg = filamentContrast(col);
          return `<option value="${fi + 1}" ${selectedExt === fi + 1 ? 'selected' : ''} style="background:${esc(col)};color:${esc(fg)}">${esc(formatFilamentOpt(f, fi))}</option>`;
        }).join('');
      };
      const extSelectStyle = (extIdx1) => {
        if (!extIdx1 || extIdx1 < 1) return 'max-width:146px;padding:3px 6px;font-size:11px;font-weight:700';
        const col = filamentColor(extIdx1);
        const fg = filamentContrast(col);
        return `max-width:146px;padding:3px 6px;font-size:11px;font-weight:700;background:${col};color:${fg};border-color:rgba(255,255,255,0.28)`;
      };
      return `
        <div class="col-stack" style="gap:8px">
          <div class="row-between">
            <strong>${esc(s.slicerPlates || 'Plates')} (${plates.length})</strong>
            <div class="row" style="gap:4px">
              <button class="btn btn-sm" id="slPlateAdd" type="button">${esc(s.slicerAddPlate || '+ Plate')}</button>
              <button class="btn btn-sm" id="slPlateDup" type="button">${esc(s.slicerDuplicatePlate || 'Duplicate')}</button>
              ${plates.length > 1 ? `<button class="btn btn-sm btn-danger" id="slPlateDel" type="button">${esc(s.slicerDeletePlate || 'Delete')}</button>` : ''}
            </div>
          </div>
          <div class="slicer-chips-row">
            ${plates.map((pl, idx) => `
              <button class="btn btn-sm ${idx === curPlate ? 'btn-primary' : ''}" data-sl-plate="${idx}" type="button">${esc(s.slicerPlateLabel || 'Plate')} ${idx + 1}${pl.name ? ` (${esc(pl.name)})` : ''}</button>
            `).join('')}
          </div>
          <div class="row-between" style="margin-top:2px">
            <strong>${esc(s.slicerObjects || 'Objects')} (${objects.length})</strong>
            <div class="row" style="gap:4px">
              <button class="btn btn-sm" id="slSelAll" type="button" ${objects.length ? '' : 'disabled'}>${esc(s.slicerSelectAll || 'All')}</button>
              <button class="btn btn-sm" id="slSelNone" type="button" ${selection.length ? '' : 'disabled'}>${esc(s.slicerDeselect || 'None')}</button>
              <button class="btn btn-sm" id="slInstAdd" type="button" ${selection.length ? '' : 'disabled'}>${esc(s.slicerAddInstance || '+ Copy')}</button>
              <button class="btn btn-sm" id="slInstRem" type="button" ${selection.length ? '' : 'disabled'}>${esc(s.slicerRemoveInstance || '− Copy')}</button>
              <button class="btn btn-sm" id="slObjMenuBtn" type="button" ${selection.length ? '' : 'disabled'}>⋯</button>
              <button class="btn btn-sm btn-danger" id="slSelDel" type="button" ${selection.length ? '' : 'disabled'}>🗑</button>
            </div>
          </div>
          <div class="col-stack slicer-objects-list" style="gap:4px;max-height:220px;overflow:auto">
            ${objects.length === 0 ? `<span class="subtext">${esc(s.slicerNoObjects || 'No objects on plate')}</span>` : objects.map((obj, idx) => {
              const isSel = selection.some(x => x.obj === idx && (x.vol == null || x.vol < 0));
              const insts = obj.instances || [];
              const vols = obj.volumes || [];
              const rngs = obj.layer_ranges || [];
              const printable = obj.printable !== false && insts.every(in1 => in1.printable !== false);
              const ext = Math.max(1, Number(obj.extruder) || 1);
              const hasSub = vols.length > 1 || (vols.length === 1 && vols[0].type !== 'part') || rngs.length > 0;
              const exp = sl.expandedObjs[idx] !== false;
              let subHtml = '';
              if (hasSub && exp) {
                if (vols.length > 1 || (vols.length === 1 && vols[0].type !== 'part')) {
                  subHtml += vols.map((v, vi) => {
                    const vSel = selection.some(x => x.obj === idx && x.vol === vi);
                    const allowExt = v.type === 'part' || v.type === 'modifier';
                    const vExt = Number(v.extruder) || 0;
                    return `
                      <div class="slicer-filament-row sl-vol-row" data-sl-obj="${idx}" data-sl-vol="${vi}" style="margin-left:18px;padding:4px 6px;cursor:pointer;${vSel ? 'border-color:var(--primary);background:var(--primary-bg)' : ''}">
                        <span style="flex:1;font-size:12px">${esc(v.name || `Part ${vi + 1}`)} <span class="subtext">(${esc(v.type || 'part')})</span></span>
                        ${allowExt && filaments.length > 0 ? `<span class="sl-ext-wrap" title="${esc((vExt > 0 ? filaments[vExt - 1]?.name : '') || '')}"><select class="select sl-ext-select sl-vol-ext" data-sl-obj="${idx}" data-sl-vol="${vi}" style="${esc(extSelectStyle(vExt))}">${buildExtOptionsHtml(vExt, v.type === 'modifier')}</select></span>` : ''}
                      </div>
                    `;
                  }).join('');
                }
                if (rngs.length > 0) {
                  subHtml += `<div class="slicer-filament-row sl-ranges-root" data-sl-obj="${idx}" style="margin-left:18px;padding:4px 6px;cursor:pointer;${sl.objectLayerMode && objTarget?.obj === idx ? 'border-color:var(--primary);background:var(--primary-bg)' : ''}"><span style="flex:1;font-size:12px">📏 ${esc(s.slicerHeightRanges || 'Height Ranges')} (${rngs.length})</span></div>`;
                  subHtml += rngs.map(rg => {
                    const isRSel = sl.selectedRange && sl.selectedRange[0] === rg[0] && sl.selectedRange[1] === rg[1] && objTarget?.obj === idx;
                    return `<div class="slicer-filament-row sl-range-pick" data-sl-obj="${idx}" data-r-min="${rg[0]}" data-r-max="${rg[1]}" style="margin-left:32px;padding:3px 6px;cursor:pointer;${isRSel ? 'border-color:var(--primary);background:var(--primary-bg)' : ''}"><span style="flex:1;font-size:11px">${Number(rg[0]).toFixed(2)}–${Number(rg[1]).toFixed(2)} mm</span></div>`;
                  }).join('');
                }
              }
              return `
                <div class="slicer-filament-row" style="cursor:pointer;${isSel ? 'border-color:var(--primary);background:var(--primary-bg)' : ''}" data-sl-obj="${idx}">
                  ${hasSub ? `<button class="btn btn-sm sl-obj-exp" data-sl-obj="${idx}" type="button" style="padding:1px 5px">${exp ? '▾' : '▸'}</button>` : ''}
                  <input type="checkbox" class="sl-obj-printable" data-sl-obj="${idx}" ${printable ? 'checked' : ''} title="${esc(s.slicerPrintable || 'Printable')}">
                  <span style="flex:1;font-weight:${isSel ? '700' : '500'};min-width:80px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">${esc(obj.name || `Object ${idx + 1}`)}${insts.length > 1 ? ` (×${insts.length})` : ''}</span>
                  <span class="sl-ext-wrap" title="${esc((filaments[ext - 1]?.name) || `T${ext}`)}">
                    <select class="select sl-ext-select sl-obj-ext" data-sl-obj="${idx}" style="${esc(extSelectStyle(ext))}">
                      ${buildExtOptionsHtml(ext, false)}
                    </select>
                  </span>
                  <button class="btn btn-sm sl-obj-layers" data-sl-obj="${idx}" type="button" title="${esc(s.slicerHeightRanges || 'Height Ranges')}">📏</button>
                  <button class="btn btn-sm sl-obj-rename" data-sl-obj="${idx}" type="button" title="${esc(s.edit || 'Rename')}">✎</button>
                </div>
                ${subHtml}
              `;
            }).join('')}
          </div>
          ${buildTransformHtml()}
          ${sl.objectLayerMode && objTarget ? buildObjectLayersHtml() : (objTarget ? `<div class="divider"></div><strong>${esc(s.slicerSelectedObjectOverrides || 'Object Overrides')}${activeRange ? ` (${Number(activeRange[0]).toFixed(2)}–${Number(activeRange[1]).toFixed(2)} mm)` : objTarget.vol >= 0 ? ` — ${esc(objects[objTarget.obj]?.volumes?.[objTarget.vol]?.name || 'Part')}` : ''}</strong>${buildFullSettingsHtml()}` : '')}
        </div>
      `;
    };

    const buildViewOptionsHtml = () => {
      const vo = st.viewOptions || {};
      const keys = [
        ['show_axes', 'Axes'],
        ['show_plate_gridlines', 'Gridlines'],
        ['use_perspective_camera', 'Perspective'],
        ['opengl_realistic_mode', 'Realistic View'],
        ['wireframe', 'Wireframe'],
        ['xray', 'X-Ray'],
        ['overhang', 'Overhangs'],
        ['show_outline', 'Outline'],
        ['labels', 'Labels'],
        ['show_center_of_mass', 'Center of mass'],
        ['focus_mode', 'Focus mode'],
        ['show_3d_navigator', '3D Navigator']
      ];
      return `
        <div class="col-stack" style="gap:6px">
          ${keys.map(([k, lbl]) => `
            <label class="slicer-param-row" style="cursor:pointer">
              <span class="slicer-param-label">${esc(lbl)}</span>
              <input type="checkbox" class="sl-view-opt" data-view-key="${k}" ${vo[k] ? 'checked' : ''}>
            </label>
          `).join('')}
        </div>
      `;
    };

    const buildFullOrcaMenubarHtml = () => {
      const vo = st.viewOptions || {};
      const selCount = selection.length;
      const viewChecks = [
        ['show_axes', 'Axes'],
        ['show_plate_gridlines', 'Gridlines'],
        ['use_perspective_camera', 'Perspective'],
        ['opengl_realistic_mode', 'Realistic View'],
        ['wireframe', 'Wireframe'],
        ['xray', 'X-Ray'],
        ['overhang', 'Overhangs'],
        ['show_outline', 'Outline'],
        ['labels', 'Labels'],
        ['show_center_of_mass', 'Center of mass'],
        ['focus_mode', 'Focus mode'],
        ['show_3d_navigator', '3D Navigator']
      ];
      const menuDrop = (id, label, bodyHtml) => `
        <div class="slicer-menu-wrap">
          <button type="button" class="btn btn-sm ${sl.openMenu === id ? 'btn-primary' : ''}" data-sl-menu="${id}">${esc(label)} ▾</button>
          ${sl.openMenu === id ? `<div class="slicer-menu-dropdown">${bodyHtml}</div>` : ''}
        </div>
      `;
      return `
        <div class="slicer-menubar">
          ${menuDrop('file', s.slicerMenuFile || 'File', `
            <button type="button" class="slicer-menu-item" data-menu-act="new">${esc(s.slicerNewProject || 'New Project')}</button>
            <button type="button" class="slicer-menu-item" data-menu-act="import">${esc(s.slicerAddModel || 'Open / Import...')}</button>
            <hr class="slicer-sep">
            <button type="button" class="slicer-menu-item" data-menu-act="save_3mf">${esc(s.slicerExport3mf || 'Save 3MF')}</button>
            <button type="button" class="slicer-menu-item" data-menu-act="export_gcode" ${st.canExport ? '' : 'disabled'}>${esc(s.slicerExportGcode || 'Export G-code')}</button>
            <button type="button" class="slicer-menu-item" data-menu-act="export_sliced_3mf" ${st.canExport ? '' : 'disabled'}>${esc(s.slicerExportSliced3mf || 'Export Sliced 3MF')}</button>
            <button type="button" class="slicer-menu-item" data-menu-act="export_sliced_all" ${st.canExport ? '' : 'disabled'}>${esc(s.slicerExportSliced3mf || 'Sliced 3MF')} (${esc(s.slicerPlateAll || 'All')})</button>
            <button type="button" class="slicer-menu-item" data-menu-act="export_generic_3mf" ${st.hasObjects ? '' : 'disabled'}>${esc(s.slicerExportGeneric3mf || 'Export Generic 3MF')}</button>
            <button type="button" class="slicer-menu-item" data-menu-act="export_stl" ${st.hasObjects ? '' : 'disabled'}>${esc(s.slicerExportStl || 'Export STL')}</button>
            <button type="button" class="slicer-menu-item" data-menu-act="export_drc" ${st.hasObjects ? '' : 'disabled'}>${esc(s.slicerExportDrc || 'Export DRC')}</button>
          `)}
          ${menuDrop('edit', s.slicerMenuEdit || 'Edit', `
            <button type="button" class="slicer-menu-item" data-menu-act="undo">${esc(s.slicerUndo || 'Undo')}</button>
            <button type="button" class="slicer-menu-item" data-menu-act="redo">${esc(s.slicerRedo || 'Redo')}</button>
            <hr class="slicer-sep">
            <button type="button" class="slicer-menu-item" data-menu-act="cut" ${selCount ? '' : 'disabled'}>${esc(s.slicerCutCmd || 'Cut')}</button>
            <button type="button" class="slicer-menu-item" data-menu-act="copy" ${selCount ? '' : 'disabled'}>${esc(s.slicerCopyCmd || 'Copy')}</button>
            <button type="button" class="slicer-menu-item" data-menu-act="paste">${esc(s.slicerPasteCmd || 'Paste')}</button>
            <button type="button" class="slicer-menu-item" data-menu-act="clone" ${selCount ? '' : 'disabled'}>${esc(s.slicerClone || 'Clone')}</button>
            <hr class="slicer-sep">
            <button type="button" class="slicer-menu-item" data-menu-act="select_all" ${objects.length ? '' : 'disabled'}>${esc(s.slicerSelectAll || 'Select All')}</button>
            <button type="button" class="slicer-menu-item" data-menu-act="deselect" ${selCount ? '' : 'disabled'}>${esc(s.slicerDeselect || 'Deselect')}</button>
            <button type="button" class="slicer-menu-item" data-menu-act="delete_selected" ${selCount ? '' : 'disabled'}>${esc(s.slicerDeleteSelected || 'Delete Selected')}</button>
            <button type="button" class="slicer-menu-item" data-menu-act="clear" ${st.hasObjects ? '' : 'disabled'}>${esc(s.slicerClearPlate || 'Delete All')}</button>
          `)}
          ${menuDrop('add', s.slicerMenuAdd || 'Add', `
            <button type="button" class="slicer-menu-item" data-menu-act="import">${esc(s.slicerAddModel || 'Upload Model / SVG...')}</button>
            <hr class="slicer-sep">
            <button type="button" class="slicer-menu-item" data-prim="cube">${esc(s.slicerPrimitiveCube || 'Cube')}</button>
            <button type="button" class="slicer-menu-item" data-prim="cylinder">${esc(s.slicerPrimitiveCylinder || 'Cylinder')}</button>
            <button type="button" class="slicer-menu-item" data-prim="sphere">${esc(s.slicerPrimitiveSphere || 'Sphere')}</button>
            <button type="button" class="slicer-menu-item" data-prim="cone">${esc(s.slicerPrimitiveCone || 'Cone')}</button>
            <button type="button" class="slicer-menu-item" data-prim="disc">${esc(s.slicerPrimitiveDisc || 'Disc')}</button>
            <button type="button" class="slicer-menu-item" data-prim="torus">${esc(s.slicerPrimitiveTorus || 'Torus')}</button>
          `)}
          ${menuDrop('view', s.slicerMenuView || 'View', `
            <div class="slicer-menu-hdr">Camera</div>
            ${['iso', 'top', 'bottom', 'front', 'rear', 'left', 'right'].map(v => `<button type="button" class="slicer-menu-item" data-vp-view="${v}">${v.toUpperCase()}</button>`).join('')}
            <hr class="slicer-sep">
            <button type="button" class="slicer-menu-item" data-menu-act="section_toggle">${sl.sectionOpen ? '✓ ' : ''}${esc(s.slicerSectionView || 'Section View')}</button>
            ${st.assembleAvailable ? `<button type="button" class="slicer-menu-item" data-menu-act="assemble_toggle">${st.assembleView ? '✓ ' : ''}${esc(s.slicerAssembleView || 'Assembly View')}</button>` : ''}
            <hr class="slicer-sep">
            ${viewChecks.map(([k, lbl]) => `<button type="button" class="slicer-menu-item" data-view-toggle="${k}">${vo[k] ? '✓ ' : ''}${esc(lbl)}</button>`).join('')}
          `)}
        </div>
      `;
    };

    const buildStageGizmoRailHtml = () => {
      if (sl.mode !== 'full' || st.previewShown) return '';
      const hasSel = selection.length > 0;
      const ag = st.activeGizmo || '';
      if (st.assembleView) {
        return `
          <div class="slicer-gizmo-rail">
            <button type="button" class="slicer-gizmo-btn active" id="slExitAssembleBtn" title="${esc(s.slicerBack || 'Return')}">↩</button>
            <button type="button" class="slicer-gizmo-btn ${st.assemblePartMode ? 'active' : ''}" id="slAssemblePartBtn" title="${esc(s.slicerAssemblePartMode || 'Part mode')}">🧩</button>
            ${[
              ['Move', '✥', s.slicerGizmoMove || 'Move', hasSel],
              ['Rotate', '⟳', s.slicerGizmoRotate || 'Rotate', hasSel],
              ['Measure', '📏', s.slicerGizmoMeasure || 'Measure', true],
              ['Assemble', '🧱', s.slicerGizmoAssemble || 'Assemble', true],
              ['Color painting', '🎨', s.slicerGizmoColor || 'Color painting', hasSel]
            ].map(([g, ico, ttl, en]) => `<button type="button" class="slicer-gizmo-btn ${ag === g ? 'active' : ''}" data-stage-gizmo="${esc(g)}" title="${esc(ttl)}" ${en ? '' : 'disabled'}>${ico}</button>`).join('')}
          </div>
        `;
      }
      const tools = [
        ['Move', '✥', s.slicerGizmoMove || 'Move', hasSel],
        ['Rotate', '⟳', s.slicerGizmoRotate || 'Rotate', hasSel],
        ['Scale', '⤢', s.slicerGizmoScale || 'Scale', hasSel],
        ['Lay on face', '⏷', s.slicerGizmoLay || 'Lay on face', hasSel],
        ['Cut', '✂', s.slicerGizmoCut || 'Cut', hasSel],
        ['Mesh boolean', '⊕', s.slicerGizmoBoolean || 'Mesh boolean', hasSel],
        ['Support painting', '🛡', s.slicerGizmoSupport || 'Support painting', hasSel],
        ['Seam painting', '〰', s.slicerGizmoSeam || 'Seam painting', hasSel],
        ['Color painting', '🎨', s.slicerGizmoColor || 'Color painting', hasSel],
        ['Fuzzy skin painting', '░', s.slicerGizmoFuzzy || 'Fuzzy skin painting', hasSel],
        ['Text shape', 'T', s.slicerGizmoText || 'Text shape', true],
        ['Measure', '📏', s.slicerGizmoMeasure || 'Measure', true],
        ['Assemble', '🧱', s.slicerGizmoAssemble || 'Assemble', hasSel],
        ['Brim ears', '◎', s.slicerGizmoBrim || 'Brim ears', hasSel],
        ['Simplify', '△', s.slicerGizmoSimplify || 'Simplify', hasSel],
        ['Variable layer height', '⫼', s.slicerGizmoVlh || 'Variable layer height', hasSel]
      ];
      return `
        <div class="slicer-gizmo-rail">
          ${tools.map(([g, ico, ttl, en]) => `<button type="button" class="slicer-gizmo-btn ${ag === g ? 'active' : ''}" data-stage-gizmo="${esc(g)}" title="${esc(ttl)}" ${en ? '' : 'disabled'}>${ico}</button>`).join('')}
          <hr class="slicer-sep">
          <button type="button" class="slicer-gizmo-btn" id="slRailSplitObj" title="${esc(s.slicerSplitObjects || 'Split to objects')}" ${hasSel ? '' : 'disabled'}>⊞</button>
          <button type="button" class="slicer-gizmo-btn" id="slRailSplitPart" title="${esc(s.slicerSplitParts || 'Split to parts')}" ${hasSel ? '' : 'disabled'}>⊟</button>
          <button type="button" class="slicer-gizmo-btn ${sl.sectionOpen ? 'active' : ''}" id="slRailSectionBtn" title="${esc(s.slicerSectionView || 'Section View')}">◫</button>
          ${st.assembleAvailable ? `<button type="button" class="slicer-gizmo-btn" id="slEnterAssembleBtn" title="${esc(s.slicerAssembleView || 'Assembly View')}">⚙</button>` : ''}
        </div>
      `;
    };

    const buildStageGizmoPanelHtml = () => {
      if (sl.mode !== 'full' || st.previewShown) return '';
      const g = st.activeGizmo || '';
      const panelGizmos = new Set(['Move', 'Rotate', 'Scale', 'Cut', 'Simplify', 'Mesh boolean', 'Brim ears', 'Text shape', 'Measure', 'Assemble', 'Variable layer height', ...SLICER_PAINT_GIZMOS]);
      if (!panelGizmos.has(g)) return '';
      if (sl.gizmoFolded) {
        return `<div class="slicer-gizmo-pill"><button type="button" class="btn btn-sm btn-primary" id="slGizmoFoldBtn">▼ ${esc(g)}</button></div>`;
      }
      const header = (title) => `
        <div class="row-between">
          <strong>${esc(title)}</strong>
          <div class="row" style="gap:4px">
            <button type="button" class="btn btn-sm" id="slGizmoFoldBtn" title="${esc(s.slicerHidePanel || 'Hide')}">▲</button>
            <button type="button" class="btn btn-sm btn-primary" id="slGizmoDoneBtn">${esc(s.slicerDone || 'Done')}</button>
          </div>
        </div>
      `;
      let inner = '';

      if (g === 'Move' || g === 'Rotate' || g === 'Scale') {
        const gi = sl.gizmoInfo || {};
        if (gi.empty) return '';
        const single = !!gi.single;
        const coords = (g === 'Rotate' || !single) ? 'world' : sl.gizmoCoords;
        const numArr = (arr, d = 2) => [0, 1, 2].map(i => Number(arr?.[i] ?? 0).toFixed(d));
        const xyz = (field, lbl, arr, unit) => `
          <div class="slicer-transform-grid">
            <span class="subtext">${esc(lbl)}</span>
            ${numArr(arr).map((v, ax) => `<input class="input sl-st-gz-inp" data-gz-field="${esc(field)}" data-gz-axis="${ax}" data-gz-prev="${esc(v)}" data-gz-coords="${coords}" value="${esc(v)}" style="min-width:0;padding:4px 6px">`).join('')}
            <span class="slicer-unit">${esc(unit)}</span>
          </div>
        `;
        inner = `${header(g)}`;
        if (single && g !== 'Rotate') {
          inner += `<div class="row-between"><span class="subtext">Coords</span><select class="select" id="slStGizmoCoords" style="max-width:110px;padding:3px 6px;font-size:11px"><option value="world" ${coords === 'world' ? 'selected' : ''}>World</option><option value="object" ${coords === 'object' ? 'selected' : ''}>Object</option></select></div>`;
        }
        inner += `<div class="slicer-transform-grid"><span></span><strong style="color:#ff3c5b;text-align:center">X</strong><strong style="color:#64c818;text-align:center">Y</strong><strong style="color:#2f88e9;text-align:center">Z</strong><span></span></div>`;
        if (g === 'Move') {
          inner += xyz('position', 'Pos', gi.position, 'mm');
          inner += `<div class="row"><button type="button" class="btn btn-sm sl-st-gz-cmd" data-gz-field="drop" data-gz-coords="${coords}">${esc(s.slicerDrop || 'Drop')}</button></div>`;
          const al = sl.gizmoData.align || {};
          const btns = al.buttons || {};
          const toParent = !!al.parent;
          const alBtn = (t, lbl) => `<button type="button" class="btn btn-sm sl-align-btn" data-align-t="${t}" data-align-p="${toParent ? 1 : 0}" ${btns[String(t)]?.enabled ? '' : `title="${esc(btns[String(t)]?.why || '')}" style="opacity:0.4"`}>${esc(lbl)}</button>`;
          if (btns && Object.keys(btns).length > 0 && !gi.wipe_tower) {
            inner += `
              <hr class="slicer-sep">
              <div class="row-between"><span class="subtext">${esc(s.slicerAlign || 'Align')}</span>${(al.modes || []).length > 1 ? `<select class="select" id="slAlignParentSel" style="max-width:115px;padding:2px 6px;font-size:11px">${(al.modes || []).map((m, mi) => `<option value="${mi}" ${(mi === (al.modes.length - 1)) === toParent ? 'selected' : ''}>${esc(m)}</option>`).join('')}</select>` : ''}</div>
              <div class="slicer-align-grid">${alBtn(6, 'X min')}${alBtn(0, 'X ctr')}${alBtn(5, 'X max')}${alBtn(4, 'Y min')}${alBtn(1, 'Y ctr')}${alBtn(3, 'Y max')}${alBtn(8, 'Z min')}${alBtn(2, 'Z ctr')}${alBtn(7, 'Z max')}</div>
              ${!toParent ? `<div class="slicer-align-grid">${alBtn(9, 'Dist X')}${alBtn(10, 'Dist Y')}${alBtn(11, 'Dist Z')}</div>` : ''}
            `;
          }
        } else if (g === 'Rotate') {
          inner += xyz('rotation', 'Rel', gi.rotation, '°');
          if (single) inner += xyz('absolute_rotation', 'Abs', gi.absolute_rotation, '°') + `<div class="row"><button type="button" class="btn btn-sm sl-st-gz-cmd" data-gz-field="reset_rotation" data-gz-coords="world">${esc(s.resetDefault || 'Reset')}</button></div>`;
        } else {
          inner += xyz('scale', 'Scale', gi.scale, '%');
          inner += xyz('size', 'Size', gi.size, 'mm');
          inner += `
            <label class="row" style="gap:6px"><input type="checkbox" id="slStUniform" ${sl.uniformScale ? 'checked' : ''}><span class="subtext">${esc(s.slicerUniformScale || 'Uniform')}</span></label>
            <label class="row" style="gap:6px"><input type="checkbox" id="slStSingleSided" ${sl.singleSidedScale ? 'checked' : ''}><span class="subtext">${esc(s.slicerSingleSidedScale || 'Single-sided scaling')}</span></label>
            ${single ? `<div class="row"><button type="button" class="btn btn-sm sl-st-gz-cmd" data-gz-field="reset_scale" data-gz-coords="${coords}">${esc(s.resetDefault || 'Reset')}</button></div>` : ''}
          `;
        }
      } else if (SLICER_PAINT_GIZMOS.has(g)) {
        const pt = sl.gizmoData.paint || {};
        const kind = g === 'Support painting' ? 'support' : g === 'Seam painting' ? 'seam' : g === 'Color painting' ? 'mmu' : 'fuzzy';
        const modes = kind === 'support' ? ['Enforce', 'Block', 'Erase'] : kind === 'seam' ? ['Enforce', 'Block', 'Erase'] : kind === 'fuzzy' ? ['Add', 'Remove'] : ['Paint', 'Erase'];
        const tools = kind === 'support' ? [['circle', '● Circle'], ['sphere', '◉ Sphere'], ['fill', '◩ Fill']]
          : kind === 'seam' ? [['circle', '● Circle'], ['sphere', '◉ Sphere']]
          : kind === 'mmu' ? [['circle', '●'], ['sphere', '◉'], ['pointer', '△'], ['height_range', '⫼'], ['fill', '◩'], ['gap_fill', '▦']]
          : [['circle', '●'], ['sphere', '◉'], ['pointer', '△'], ['smart_fill', '◩']];
        const tool = pt.tool || 'circle';
        inner = `${header(g)}`;
        if (Number(pt.object ?? -1) < 0) {
          inner += `<span class="subtext">${esc(s.slicerNoObjects || 'Select an object first')}</span>`;
        } else {
          inner += `<div class="slicer-chips-row">${modes.map((lbl, i) => {
            const m = (kind === 'mmu' && i === 1) ? 2 : i;
            return `<button type="button" class="btn btn-sm ${Number(pt.mode) === m ? 'btn-primary' : ''} sl-paint-set" data-pk="mode" data-pv="${m}">${esc(lbl)}</button>`;
          }).join('')}</div>`;
          if (kind === 'mmu') {
            const cols = pt.colors || [];
            inner += `<div class="slicer-swatch-grid">${cols.map((col, i) => `<button type="button" class="slicer-swatch-chip ${Number(pt.extruder) === i ? 'active' : ''} sl-paint-set" data-pk="extruder" data-pv="${i}" style="background:${esc(col)}">${i + 1}</button>`).join('')}</div>`;
          }
          inner += `<div class="slicer-chips-row">${tools.map(([tk, tl]) => `<button type="button" class="btn btn-sm ${tool === tk ? 'btn-primary' : ''} sl-paint-set" data-pk="tool" data-pv="${esc(tk)}">${esc(tl)}</button>`).join('')}</div>`;
          const slRow = (lbl, key, min, max, step, unit) => {
            const val = Number(pt[key] ?? min);
            return `<div><div class="row-between"><span class="subtext">${esc(lbl)}</span><strong>${val.toFixed(1)}${unit}</strong></div><input type="range" class="sl-paint-range" data-pk="${key}" min="${min}" max="${max}" step="${step}" value="${val}" style="width:100%"></div>`;
          };
          if (tool === 'circle' || tool === 'sphere') inner += slRow('Brush size', 'radius', 0.4, 8, 0.2, '');
          if (tool === 'fill' || tool === 'smart_fill') inner += slRow('Smart fill angle', 'smart_fill_angle', 0, 90, 1, '°');
          if (tool === 'height_range') inner += slRow('Height range', 'height', 0.1, 8, 0.1, ' mm');
          if (tool === 'gap_fill') inner += slRow('Gap area', 'gap_area', 0, 5, 0.1, '') + `<button type="button" class="btn btn-sm btn-primary" id="slPaintGapFill">${esc(s.slicerApply || 'Apply')}</button>`;
          if (tool === 'circle' || tool === 'sphere') {
            inner += `<div class="row" style="gap:10px"><label class="row" style="gap:4px"><input type="checkbox" class="sl-paint-cb" data-pk="vertical_only" ${pt.vertical_only ? 'checked' : ''}><span class="subtext">Vertical</span></label><label class="row" style="gap:4px"><input type="checkbox" class="sl-paint-cb" data-pk="horizontal_only" ${pt.horizontal_only ? 'checked' : ''}><span class="subtext">Horizontal</span></label></div>`;
          }
          if (kind === 'support') {
            inner += slRow('Highlight overhangs', 'highlight_angle', 0, 90, 1, '°');
            inner += `<label class="row" style="gap:4px"><input type="checkbox" class="sl-paint-cb" data-pk="overhangs_only" ${pt.overhangs_only ? 'checked' : ''} ${Number(pt.highlight_angle) > 0 ? '' : 'disabled'}><span class="subtext">Overhangs only</span></label>`;
          }
          inner += `<hr class="slicer-sep"><button type="button" class="btn btn-sm btn-danger" id="slPaintEraseAll">${esc(s.slicerEraseAll || 'Erase all')}</button>`;
        }
      } else if (g === 'Cut') {
        const ci = sl.gizmoData.cut || {};
        if (ci.editing) {
          const p = ci.params || {};
          inner = `
            ${header(s.slicerConnectors || 'Connectors')}
            <div class="slicer-chips-row">${['Plug', 'Dowel', 'Snap'].map((l, i) => `<button type="button" class="btn btn-sm ${Number(p.type) === i ? 'btn-primary' : ''} sl-conn-p" data-ck="type" data-cv="${i}">${l}</button>`).join('')}</div>
            <div class="row" style="gap:6px">
              <select class="select sl-conn-sel" data-ck="style" ${Number(p.type) === 0 ? '' : 'disabled'}>${['Prism', 'Frustum'].map((l, i) => `<option value="${i}" ${Number(p.style) === i ? 'selected' : ''}>${l}</option>`).join('')}</select>
              <select class="select sl-conn-sel" data-ck="shape" ${Number(p.type) !== 2 ? '' : 'disabled'}>${['Triangle', 'Square', 'Hexagon', 'Circle'].map((l, i) => `<option value="${i}" ${Number(p.shape) === i ? 'selected' : ''}>${l}</option>`).join('')}</select>
            </div>
            <div class="grid-3">
              <div class="field"><label>Depth</label><input class="input sl-conn-num" data-ck="depth" value="${Number(p.depth || 3).toFixed(2)}"></div>
              <div class="field"><label>Size</label><input class="input sl-conn-num" data-ck="size" value="${Number(p.size || 6).toFixed(2)}"></div>
              <div class="field"><label>Angle °</label><input class="input sl-conn-num" data-ck="angle" value="${Number(p.angle || 0).toFixed(1)}"></div>
            </div>
            ${Number(p.type) === 2 ? `<div class="row" style="gap:6px"><div class="field" style="flex:1"><label>Bulge %</label><input class="input sl-conn-num" data-ck="bulge" data-scale="0.01" value="${(Number(p.bulge || 0) * 100).toFixed(1)}"></div><div class="field" style="flex:1"><label>Space %</label><input class="input sl-conn-num" data-ck="space" data-scale="0.01" value="${(Number(p.space || 0) * 100).toFixed(1)}"></div></div>` : ''}
            <div class="row-between">
              <button type="button" class="btn btn-sm btn-danger" id="slConnClear" ${Number(ci.connectors) > 0 ? '' : 'disabled'}>${esc(s.slicerEraseAll || 'Clear')}</button>
              <div class="row" style="gap:4px">
                <button type="button" class="btn btn-sm" id="slConnCancel">${esc(s.cancel || 'Cancel')}</button>
                <button type="button" class="btn btn-sm btn-primary" id="slConnConfirm">OK</button>
              </div>
            </div>
          `;
        } else {
          const gr = ci.groove || {};
          const isGr = Number(gr.mode) === 1;
          const ck = sl.cutKeep;
          inner = `
            ${header(g)}
            <div class="slicer-chips-row">
              <button type="button" class="btn btn-sm ${!isGr ? 'btn-primary' : ''} sl-cut-mode" data-cm="0" ${Number(ci.connectors) > 0 ? 'disabled' : ''}>Planar</button>
              <button type="button" class="btn btn-sm ${isGr ? 'btn-primary' : ''} sl-cut-mode" data-cm="1" ${Number(ci.connectors) > 0 ? 'disabled' : ''}>Dovetail</button>
            </div>
            <div class="row" style="gap:6px">
              <span class="subtext">Z (mm)</span>
              <input class="input" id="slCutZ" value="${Number(ci.z || 0).toFixed(2)}" style="flex:1">
              <button type="button" class="btn btn-sm" id="slCutReset">↺</button>
            </div>
            <label class="row" style="gap:6px"><input type="checkbox" id="slCutLine" ${ci.cut_line ? 'checked' : ''}><span class="subtext">${esc(ci.cut_line_label || 'Cut by line')}</span></label>
            ${isGr ? `
              <div class="grid-3">
                <div class="field"><label>Depth</label><input class="input sl-groove-num" data-gk="depth" value="${Number(gr.depth || 0).toFixed(2)}"></div>
                <div class="field"><label>Width</label><input class="input sl-groove-num" data-gk="width" value="${Number(gr.width || 0).toFixed(2)}"></div>
                <div class="field"><label>Angle °</label><input class="input sl-groove-num" data-gk="angle" value="${Number(gr.angle || 0).toFixed(1)}"></div>
                <div class="field"><label>Flap °</label><input class="input sl-groove-num" data-gk="flaps_angle" value="${Number(gr.flaps_angle || 0).toFixed(1)}"></div>
                <div class="field"><label>Count</label><input class="input sl-groove-num" data-gk="count" data-int="1" value="${Number(gr.count || 1)}"></div>
                <div class="field"><label>Gap</label><input class="input sl-groove-num" data-gk="gap" value="${Number(gr.gap || 0).toFixed(2)}" ${Number(gr.count) > 1 ? '' : 'disabled'}></div>
              </div>
            ` : `<button type="button" class="btn btn-sm" id="slCutConnEdit">${Number(ci.connectors) > 0 ? `Edit connectors (${ci.connectors})` : 'Add connectors'}</button>`}
            <hr class="slicer-sep">
            <div class="row" style="gap:6px"><strong style="min-width:46px">Upper</strong><label class="row" style="gap:3px"><input type="checkbox" class="sl-cut-k" data-ck="keep_upper" ${ck.keep_upper ? 'checked' : ''} ${ck.keep_as_parts ? 'disabled' : ''}><span>Keep</span></label><label class="row" style="gap:3px"><input type="checkbox" class="sl-cut-k" data-ck="place_upper" ${ck.place_upper ? 'checked' : ''} ${ck.keep_upper && !ck.keep_as_parts ? '' : 'disabled'}><span>Place</span></label><label class="row" style="gap:3px"><input type="checkbox" class="sl-cut-k" data-ck="flip_upper" ${ck.flip_upper ? 'checked' : ''} ${ck.keep_upper && !ck.keep_as_parts ? '' : 'disabled'}><span>Flip</span></label></div>
            <div class="row" style="gap:6px"><strong style="min-width:46px">Lower</strong><label class="row" style="gap:3px"><input type="checkbox" class="sl-cut-k" data-ck="keep_lower" ${ck.keep_lower ? 'checked' : ''} ${ck.keep_as_parts ? 'disabled' : ''}><span>Keep</span></label><label class="row" style="gap:3px"><input type="checkbox" class="sl-cut-k" data-ck="place_lower" ${ck.place_lower ? 'checked' : ''} ${ck.keep_lower && !ck.keep_as_parts ? '' : 'disabled'}><span>Place</span></label><label class="row" style="gap:3px"><input type="checkbox" class="sl-cut-k" data-ck="flip_lower" ${ck.flip_lower ? 'checked' : ''} ${ck.keep_lower && !ck.keep_as_parts ? '' : 'disabled'}><span>Flip</span></label></div>
            <label class="row" style="gap:6px"><input type="checkbox" class="sl-cut-k" data-ck="keep_as_parts" ${ck.keep_as_parts ? 'checked' : ''} ${isGr || Number(ci.connectors) > 0 ? 'disabled' : ''}><span class="subtext">${esc(s.slicerCutToParts || 'Cut to parts')}</span></label>
            <button type="button" class="btn btn-sm btn-primary" id="slCutPerform">${esc(s.slicerPerformCut || 'Perform cut')}</button>
          `;
        }
      } else if (g === 'Brim ears') {
        const br = sl.gizmoData.brim || {};
        const l = br.labels || {};
        inner = `
          ${header(g)}
          <div><div class="row-between"><span class="subtext">${esc(l.brim_ear_radius || 'Radius')}</span><strong>${Number(br.radius || 0).toFixed(1)}</strong></div><input type="range" class="sl-brim-rng" data-bk="radius" min="0" max="100" step="0.5" value="${Number(br.radius || 0)}" style="width:100%"></div>
          <div><div class="row-between"><span class="subtext">${esc(l.max_angle || 'Max angle')}</span><strong>${Number(br.max_angle || 0).toFixed(0)}°</strong></div><input type="range" class="sl-brim-rng" data-bk="max_angle" min="0" max="180" step="1" value="${Number(br.max_angle || 0)}" style="width:100%"></div>
          <div><div class="row-between"><span class="subtext">${esc(l.detection_radius || 'Detection radius')}</span><strong>${Number(br.detection_radius || 0).toFixed(1)}</strong></div><input type="range" class="sl-brim-rng" data-bk="detection_radius" min="0" max="${Math.max(1, Number(br.detection_radius_max || 100))}" step="0.5" value="${Number(br.detection_radius || 0)}" style="width:100%"></div>
          <div class="row" style="gap:6px;flex-wrap:wrap">
            <button type="button" class="btn btn-sm btn-primary sl-brim-act" data-ba="auto_generate">${esc(l.auto_generate || 'Auto-generate')}</button>
            <button type="button" class="btn btn-sm sl-brim-act" data-ba="remove_selected" ${br.any_selected ? '' : 'disabled'}>${esc(l.remove_selected || 'Remove sel')}</button>
            <button type="button" class="btn btn-sm btn-danger sl-brim-act" data-ba="remove_all" ${Number(br.count) > 0 ? '' : 'disabled'}>${esc(l.remove_all || 'Remove all')}</button>
          </div>
          ${br.brim_not_painted ? `<div class="banner-warn" style="font-size:11px">${esc(l.warning_painted || '')} <a href="#" id="slBrimSetPainted">${esc(l.set_painted || 'Set painted')}</a></div>` : ''}
        `;
      } else if (g === 'Mesh boolean') {
        const mb = sl.gizmoData.boolean || {};
        const l = mb.labels || {};
        const mode = mb.mode || 'union';
        inner = `
          ${header(g)}
          <div class="slicer-chips-row">${['union', 'difference', 'intersection'].map(m => `<button type="button" class="btn btn-sm ${mode === m ? 'btn-primary' : ''} sl-bool-set" data-bk="mode" data-bv="${m}">${esc(l[m] || m)}</button>`).join('')}</div>
          <div class="row-between"><span class="subtext">${esc(l.cap1 || 'Source')}</span><button type="button" class="btn btn-sm ${mb.selecting === 'source' ? 'btn-primary' : ''} sl-bool-set" data-bk="selecting" data-bv="source">${esc(mb.src || (l.select || 'Select'))}</button>${mb.src ? `<button type="button" class="btn btn-sm sl-bool-set" data-bk="reset_src" data-bv="1">✕</button>` : ''}</div>
          <div class="row-between"><span class="subtext">${esc(l.cap2 || 'Tool')}</span><button type="button" class="btn btn-sm ${mb.selecting === 'tool' ? 'btn-primary' : ''} sl-bool-set" data-bk="selecting" data-bv="tool">${esc(mb.tool || (l.select || 'Select'))}</button>${mb.tool ? `<button type="button" class="btn btn-sm sl-bool-set" data-bk="reset_tool" data-bv="1">✕</button>` : ''}</div>
          ${mode !== 'union' ? `<label class="row" style="gap:6px"><input type="checkbox" id="slBoolDelInput" ${mb.delete_input ? 'checked' : ''}><span class="subtext">${esc(l.delete_input || 'Delete input')}</span></label>` : ''}
          <button type="button" class="btn btn-sm btn-primary" id="slBoolApply" ${mb.src && mb.tool ? '' : 'disabled'}>${esc(l[mode] || s.slicerApply || 'Apply')}</button>
        `;
      } else if (g === 'Text shape') {
        const tx = sl.gizmoData.text || {};
        const l = tx.labels || {};
        const styles = tx.styles || [];
        inner = `
          ${header(g)}
          <textarea class="textarea" id="slTextContent" style="min-height:60px">${esc(tx.text || '')}</textarea>
          <div class="row" style="gap:4px">
            <select class="select" id="slTextStyleSel" style="flex:1">${styles.map((stN, i) => `<option value="${i}" ${i === Number(tx.style_index) ? 'selected' : ''}>${esc(stN)}</option>`).join('')}</select>
            <button type="button" class="btn btn-sm" id="slTextStyleSave" ${tx.modified ? '' : 'disabled'}>💾</button>
            <button type="button" class="btn btn-sm" id="slTextStyleSaveAs">+</button>
            <button type="button" class="btn btn-sm" id="slTextStyleReset" ${tx.modified && Number(tx.style_index) >= 0 ? '' : 'disabled'}>↺</button>
          </div>
          <div class="row" style="gap:4px">
            <button type="button" class="btn btn-sm" id="slTextFontBtn" style="flex:1;justify-content:flex-start;overflow:hidden">${esc(tx.face || 'Font')}</button>
            <button type="button" class="btn btn-sm ${tx.bold ? 'btn-primary' : ''} sl-text-tog" data-tk="bold" data-tv="${tx.bold ? 0 : 1}"><b>B</b></button>
            <button type="button" class="btn btn-sm ${tx.italic ? 'btn-primary' : ''} sl-text-tog" data-tk="italic" data-tv="${tx.italic ? 0 : 1}"><i>I</i></button>
          </div>
          <div class="row" style="gap:6px">
            <div class="field" style="flex:1"><label>${esc(l.height || 'Height')}</label><input class="input sl-text-num" data-tk="height" value="${Number(tx.height || 10).toFixed(2)}"></div>
            <div class="field" style="flex:1"><label>${esc(l.depth || 'Depth')}</label><input class="input sl-text-num" data-tk="depth" value="${Number(tx.depth || 2).toFixed(2)}"></div>
          </div>
          <div class="row" style="gap:10px">
            <label class="row" style="gap:4px"><input type="checkbox" class="sl-text-cb" data-tk="use_surface" ${tx.use_surface ? 'checked' : ''} ${tx.can_use_surface ? '' : 'disabled'}><span class="subtext">${esc(l.use_surface || 'Surface')}</span></label>
            <label class="row" style="gap:4px"><input type="checkbox" class="sl-text-cb" data-tk="per_glyph" ${tx.per_glyph ? 'checked' : ''} ${tx.can_per_glyph ? '' : 'disabled'}><span class="subtext">${esc(l.per_glyph || 'Per glyph')}</span></label>
          </div>
          ${tx.show_type ? `<div class="slicer-chips-row">${[['part', l.join || 'Join'], ['negative', l.cut || 'Cut'], ['modifier', l.modifier || 'Modifier']].map(([t, tl]) => `<button type="button" class="btn btn-sm ${tx.type === t ? 'btn-primary' : ''} sl-text-type" data-tt="${t}">${esc(tl)}</button>`).join('')}</div>` : ''}
        `;
      } else if (g === 'Measure' || g === 'Assemble') {
        const ms = sl.gizmoData.measure || {};
        const l = ms.labels || {};
        const acts = ms.actions || {};
        const rows = ms.rows || [];
        inner = `${header(g)}`;
        if (ms.assembly) {
          inner += `<div class="row-between"><span class="subtext">${esc(l.mode || 'Mode')}</span><select class="select" id="slMeasAsmMode" style="max-width:165px">${(l.modes || []).map((m, mi) => `<option value="${mi}" ${mi === Number(ms.assembly_mode) ? 'selected' : ''}>${esc(m)}</option>`).join('')}</select></div>`;
        }
        inner += `
          <div class="row-between"><span class="subtext" style="color:#40bfbf">${esc(l.sel1 || 'Selection 1')}: ${esc(ms.sel1 || '—')}</span>${ms.has1 ? `<button type="button" class="btn btn-sm sl-meas-cmd" data-mc="reset1">✕</button>` : ''}</div>
          <div class="row-between"><span class="subtext" style="color:#bf40bf">${esc(l.sel2 || 'Selection 2')}: ${esc(ms.sel2 || '—')}</span>${ms.has1 && ms.has2 ? `<button type="button" class="btn btn-sm sl-meas-cmd" data-mc="reset2">✕</button>` : ''}</div>
        `;
        if (ms.actions) {
          inner += `<div class="row" style="gap:6px"><button type="button" class="btn btn-sm btn-primary sl-meas-cmd" data-mc="center_coincidence" ${acts.center_coincidence ? '' : 'disabled'}>${esc(l.center_coincidence || 'Center')}</button><button type="button" class="btn btn-sm sl-meas-cmd" data-mc="parallel" ${acts.parallel ? '' : 'disabled'}>${esc(l.parallel || 'Parallel')}</button></div>`;
          inner += `<label class="row" style="gap:6px"><input type="checkbox" id="slMeasFlip" ${acts.flip ? 'checked' : ''}><span class="subtext">${esc(l.flip || 'Flip')}</span></label>`;
        }
        if (rows.length) {
          inner += `<hr class="slicer-sep">` + rows.map((r, ri) => `<div class="row-between"><span class="subtext">${esc(r.label || '')}</span><strong>${esc(r.value || '')}</strong><button type="button" class="btn btn-sm sl-meas-copy" data-copy="${esc(`${r.label}: ${r.value}`)}">⧉</button></div>`).join('');
        }
        if (ms.xyz?.values) {
          inner += `<div class="grid-3">${[0, 1, 2].map(ax => `<div class="field"><label>${'XYZ'[ax]}</label><input class="input sl-meas-xyz" data-ma="${ax}" value="${Number(ms.xyz.values[ax] || 0).toFixed(2)}" ${ms.xyz.enabled?.[ax] ? '' : 'disabled'}></div>`).join('')}</div>`;
        }
        if (!ms.assembly) {
          inner += `<label class="row" style="gap:6px"><input type="checkbox" id="slMeasPtSel" ${ms.point_selection ? 'checked' : ''}><span class="subtext">${esc(l.point_selection || 'Select point (Shift)')}</span></label>`;
        }
      } else if (g === 'Simplify') {
        const sp = sl.gizmoData.simplify || {};
        const uc = !!sp.use_count;
        const lvls = sp.levels || [];
        inner = `
          ${header(g)}
          <div class="subtext">${esc(sp.name || '')} • ${Number(sp.triangles || 0)} Δ</div>
          <label class="row" style="gap:6px"><input type="radio" name="slSimpMode" value="level" ${!uc ? 'checked' : ''}><span class="subtext">Detail: ${esc(lvls[sp.reduction ?? 2] || '')}</span></label>
          <input type="range" id="slSimpLvl" min="0" max="4" step="1" value="${Number(sp.reduction ?? 2)}" ${uc ? 'disabled' : ''}>
          <label class="row" style="gap:6px"><input type="radio" name="slSimpMode" value="ratio" ${uc ? 'checked' : ''}><span class="subtext">Decimate: ${Number(sp.decimate_ratio || 0).toFixed(1)}%</span></label>
          <input type="range" id="slSimpRatio" min="0" max="100" step="0.5" value="${Number(sp.decimate_ratio || 0)}" ${uc ? '' : 'disabled'}>
          <div class="subtext">${esc(sp.count_text || '')}</div>
          <label class="row" style="gap:6px"><input type="checkbox" id="slSimpWire" ${sp.wireframe ? 'checked' : ''}><span class="subtext">Wireframe</span></label>
          ${sp.running ? `<div class="progress-bar"><div class="progress-fill" style="width:${Number(sp.progress || 0)}%"></div></div>` : ''}
          <button type="button" class="btn btn-sm btn-primary" id="slSimpApply" ${sp.running || !sp.ready ? 'disabled' : ''}>${esc(s.slicerApply || 'Apply')}</button>
        `;
      } else if (g === 'Variable layer height') {
        const vlh = sl.gizmoData.vlh || {};
        const l = vlh.labels || {};
        const acts = l.actions || [];
        inner = `
          ${header(g)}
          <div class="row" style="gap:6px"><button type="button" class="btn btn-sm" id="slVlhAdapt">${esc(l.adaptive || 'Adaptive')}</button><input type="range" id="slVlhQual" min="0" max="1" step="0.05" value="${Number(vlh.adaptive_quality ?? 0.5)}" style="flex:1"><span>${Number(vlh.adaptive_quality ?? 0.5).toFixed(2)}</span></div>
          <div class="row" style="gap:6px"><button type="button" class="btn btn-sm" id="slVlhSmooth">${esc(l.smooth || 'Smooth')}</button><input type="range" id="slVlhRad" min="1" max="10" step="1" value="${Number(vlh.radius ?? 5)}" style="flex:1"><span>${Number(vlh.radius ?? 5)}</span></div>
          <label class="row" style="gap:6px"><input type="checkbox" id="slVlhKeepMin" ${vlh.keep_min ? 'checked' : ''}><span class="subtext">${esc(l.keep_min || 'Keep min')}</span></label>
          <select class="select" id="slVlhAction">${acts.map((a, i) => `<option value="${i}" ${i === Number(vlh.touch_action) ? 'selected' : ''}>${esc(a)}</option>`).join('')}</select>
          <div><div class="row-between"><span class="subtext">${esc(l.edit_area || 'Edit area')}</span><strong>${Number(vlh.band_width ?? 3).toFixed(1)}</strong></div><input type="range" id="slVlhBand" min="1.5" max="10" step="0.5" value="${Number(vlh.band_width ?? 3)}" style="width:100%"></div>
          <button type="button" class="btn btn-sm" id="slVlhReset" ${vlh.reset_enabled ? '' : 'disabled'}>${esc(l.reset || 'Reset')}</button>
        `;
      }
      return `<div class="slicer-gizmo-panel">${inner}</div>`;
    };

    const buildSectionPopoverHtml = () => {
      if (sl.mode !== 'full' || st.previewShown || !sl.sectionOpen) return '';
      const ss = sl.sectionState || {};
      const ratio = Number(ss.ratio ?? 0);
      return `
        <div class="slicer-section-popover">
          <div class="row-between"><strong>${esc(s.slicerSectionView || 'Section View')}</strong><button type="button" class="btn btn-sm" id="slSecCloseBtn">✕</button></div>
          <input type="range" id="slSecRange" min="-1" max="1" step="0.01" value="${ratio}">
          <div class="row" style="gap:4px">
            <button type="button" class="btn btn-sm" id="slSecAlignBtn">Align View</button>
            <button type="button" class="btn btn-sm" id="slSecToggleBtn">Flip</button>
            <button type="button" class="btn btn-sm" id="slSecResetBtn">Reset</button>
          </div>
        </div>
      `;
    };

    const buildImexGhostHtml = () => {
      const gh = sl.imexGhost;
      if (!gh || st.previewShown) return '';
      const lanes = gh.lanes || [];
      return `
        <div class="slicer-imex-ghost">
          <div class="row-between" style="margin-bottom:4px">
            <strong>Head #${Number(gh.head ?? 0) + 1}${gh.filament ? ` • ${esc(gh.filament)}` : ''}</strong>
            <button type="button" class="btn btn-sm" id="slGhostClose">✕</button>
          </div>
          ${lanes.length ? `<div class="slicer-chips-row">${lanes.map((ln, li) => `<button type="button" class="btn btn-sm ${ln.active ? 'btn-primary' : ''} sl-ghost-lane" data-lane="${ln.lane ?? li}">${esc(ln.label || `L${li + 1}`)}</button>`).join('')}</div>` : ''}
        </div>
      `;
    };

    const buildPrinterFilamentSummaryCard = () => {
      const variants = printer.variants || [];
      const bed = printer.bed_type || {};
      const bedTypes = bed.types || [];
      const mixed = area.mixed || [];
      return `
        <div class="card col-stack" style="gap:8px">
          <div class="row-between" style="flex-wrap:wrap;gap:6px">
            <strong>${esc(s.slicerPrinter || 'Printer')} & ${esc(s.slicerFilaments || 'Filaments')} (${physical.length})</strong>
            <div class="row" style="gap:4px;flex-wrap:wrap">
              <button class="btn btn-sm" id="slWizardBtn" type="button">${esc(s.slicerWizardBtn || 'Printers...')}</button>
              <button class="btn btn-sm" id="slCreatePrinterModalBtn" type="button">${esc(s.slicerCreatePrinterBtn || '+ Printer...')}</button>
              ${hasKlipper ? `<button class="btn btn-sm" id="slSyncHostBtn" type="button">${esc(s.slicerSyncHost || 'Sync Host')}</button>` : ''}
              ${hasKlipper ? `<button class="btn btn-sm" id="slSyncBedBtn" type="button">${esc(s.slicerSyncBed || 'Sync Bed')}</button>` : ''}
              ${hasKlipper ? `<button class="btn btn-sm btn-primary" id="slSyncFilamentsBtn" type="button">${esc(syncFilamentsLabel)}</button>` : ''}
              ${hasKlipper && aceSlots.length > 0 && hasMultiHeads ? `<button class="btn btn-sm" id="slSyncHeadsBtn" type="button">${esc(s.slicerSyncHeadsOnly || 'Heads only')}</button>` : ''}
              ${area.purge_mode ? `<button class="btn btn-sm" id="slPurgeModeBtn" type="button">${esc(s.slicerPurgeMode || 'Purge mode')}</button>` : ''}
            </div>
          </div>
          <div class="row" style="gap:6px;flex-wrap:wrap">
            <div style="flex:1;min-width:160px">${buildPresetSelectHtml(printerList, printer.name || '', 'slFullPrinterQuickSel')}</div>
            ${variants.length > 1 ? `
              <select class="select" id="slVariantSel" style="max-width:110px" title="${esc(s.slicerVariant || 'Variant')}">
                ${variants.map(v => `<option value="${esc(v.name)}" ${v.name === printer.name ? 'selected' : ''}>${esc(v.variant || v.name)}</option>`).join('')}
              </select>
            ` : ''}
            ${bedTypes.length > 0 ? `
              <select class="select" id="slBedTypeSel" style="max-width:165px" ${bed.enabled === false ? 'disabled' : ''} title="${esc(s.slicerBedType || 'Plate Type')}">
                ${bedTypes.map(bt => `<option value="${esc(bt.value)}" ${Number(bt.value) === Number(bed.value) ? 'selected' : ''}>${esc(bt.label || '')}</option>`).join('')}
              </select>
            ` : ''}
          </div>
          <div class="row-between">
            <span class="subtext">${esc(s.slicerNozzle || 'Nozzle')}: <strong>${Number(printer.nozzle_diameter || 0.4).toFixed(2).replace(/\.?0+$/, '')} mm</strong></span>
            <div class="row" style="gap:4px">
              ${semm && physical.length > 1 ? `<button class="btn btn-sm" id="slFilRemBtn" type="button">−</button>` : ''}
              ${semm && !area.at_limit ? `<button class="btn btn-sm" id="slFilAddBtn" type="button">+</button>` : ''}
            </div>
          </div>
          <div class="col-stack" style="gap:5px">
            ${physical.map(slotIdx => {
              const fl = filaments[slotIdx] || {};
              const col = /^#[0-9a-fA-F]{6}/.test(fl.color || '') ? fl.color.slice(0, 7) : '#009688';
              return `
                <div class="slicer-filament-row">
                  <label class="slicer-color-btn" style="background:${esc(col)}">
                    <input type="color" class="sl-fil-color" data-fil-slot="${slotIdx}" value="${esc(col)}">
                  </label>
                  <select class="select sl-fil-sel" data-fil-slot="${slotIdx}">
                    ${(fl.name && !filamentList.some(it => it.name === fl.name) ? [{ name: fl.name, label: fl.name, compatible: false }, ...filamentList] : filamentList).map(it => `<option value="${esc(it.name)}" ${it.name === fl.name ? 'selected' : ''}>${esc(it.label || it.name)}${it.compatible === false ? ' (!)' : ''}</option>`).join('')}
                  </select>
                  <button class="btn btn-sm sl-fil-edit" data-fil-name="${esc(fl.name || '')}" title="${esc(s.slicerEditSlot || 'Edit')}" type="button">✎</button>
                  ${semm && physical.length > 1 ? `<button class="btn btn-sm btn-danger sl-fil-del-slot" data-fil-slot="${slotIdx}" title="${esc(s.delete || 'Delete')}" type="button">✕</button>` : ''}
                </div>
              `;
            }).join('')}
          </div>
          ${semm && physical.length >= 2 ? `
            <div class="row-between" style="margin-top:2px">
              <span class="subtext">${esc(s.slicerMixedFilaments || 'Mixed Filaments')} (${mixed.length})</span>
              <div class="row" style="gap:4px">
                ${!area.at_limit ? `<button class="btn btn-sm" id="slMixedAddBtn" type="button">${esc(s.slicerAddMixed || '+ Mixed')}</button>` : ''}
                ${mixed.length > 0 ? `<button class="btn btn-sm btn-danger" id="slMixedClearBtn" type="button">✕</button>` : ''}
              </div>
            </div>
          ` : ''}
        </div>
      `;
    };

    const previewSectionRows = (preview.legend?.sections || []).flatMap(sec => sec.rows || []);
    const activeModeIdx = Math.max(0, Math.min(3, Number(cfg?.mode ?? 2)));
    const calibTests = [
      ['temp', 'Temperature'],
      ['max_flowrate', 'Max flowrate'],
      ['pa', 'Pressure advance'],
      ['flowrate', 'Flow ratio'],
      ['retraction', 'Retraction'],
      ['cornering', 'Cornering'],
      ['is_freq', 'Input Shaping Freq'],
      ['is_damp', 'Input Shaping Damp'],
      ['vfa', 'VFA']
    ];

    const prevMainScroll = main.scrollTop || 0;
    const prevSettingsScroll = main.querySelector('.slicer-settings-scroll')?.scrollTop || 0;
    const prevObjectsScroll = main.querySelector('.slicer-objects-list')?.scrollTop || 0;
    const prevGizmoScroll = main.querySelector('.slicer-gizmo-panel')?.scrollTop || 0;

    const cloudSt = st.cloud || {};
    const cloudLogged = !!cloudSt.logged_in;
    const cloudBtnLabel = cloudLogged ? (cloudSt.name || cloudSt.user_id || s.slicerCloudBtn || 'Orca Cloud') : (s.slicerCloudBtn || 'Orca Cloud');

    main.innerHTML = `
      <div class="slicer-shell">
        <div class="slicer-topbar">
          <div class="row" style="gap:8px;flex-wrap:wrap">
            <h2 style="margin:0;font-size:18px">${esc(s.slicerTitle || 'OrcaSlicer Web')}</h2>
            ${st.version ? `<span class="chip">${esc(st.version)}</span>` : ''}
            ${st.lastSyncMessage ? `<span class="chip chip-success">${esc(st.lastSyncMessage)}</span>` : ''}
            ${sl.mode === 'full' ? buildFullOrcaMenubarHtml() : ''}
          </div>
          <div class="row" style="gap:6px;flex-wrap:wrap">
            <div class="slicer-mode-pill">
              <button type="button" id="slModeQuick" class="${sl.mode === 'quick' ? 'active' : ''}">${esc(s.slicerQuickMode || 'Quick Slice')}</button>
              <button type="button" id="slModeFull" class="${sl.mode === 'full' ? 'active' : ''}">${esc(s.slicerFullMode || 'Full Orca')}</button>
            </div>
            ${sl.mode === 'full' ? `
              <select class="select" id="slSettingsModeSel" style="max-width:130px;padding:5px 8px;font-size:12px" title="${esc(s.slicerModeLabel || 'Mode')}">
                <option value="simple" ${activeModeIdx === 0 ? 'selected' : ''}>${esc(s.slicerModeSimple || 'Simple')}</option>
                <option value="advanced" ${activeModeIdx === 1 ? 'selected' : ''}>${esc(s.slicerModeAdvanced || 'Advanced')}</option>
                <option value="expert" ${activeModeIdx === 2 ? 'selected' : ''}>${esc(s.slicerModeExpert || 'Expert')}</option>
                <option value="develop" ${activeModeIdx === 3 ? 'selected' : ''}>${esc(s.slicerModeDevelop || 'Develop')}</option>
              </select>
              <select class="select" id="slCalibSel" style="max-width:130px;padding:5px 8px;font-size:12px" ${st.previewShown ? 'disabled' : ''}>
                <option value="">${esc(s.slicerCalibBtn || 'Calibration')} ▾</option>
                ${calibTests.map(([k, lbl]) => `<option value="${k}">${esc(lbl)}</option>`).join('')}
              </select>
              <button class="btn btn-sm" id="slPrefsBtn" type="button">${esc(s.slicerPrefsBtn || 'Preferences')}</button>
              <button class="btn btn-sm" id="slHostBtn" type="button">${esc(s.slicerHostBtn || 'Host')}</button>
              <button class="btn btn-sm ${sl.showPrinterBar ? 'btn-primary' : ''}" id="slTogglePBarBtn" type="button">${esc(s.slicerShowPrinterBar || 'Printer & Filaments')}</button>
              <button class="btn btn-sm ${sl.widePanel ? 'btn-primary' : ''}" id="slWideToggleBtn" type="button" title="${esc(s.slicerWideSettings || 'Wide panel')}">⬌</button>
            ` : ''}
            <button class="btn btn-sm ${st.cloudConflict ? 'btn-danger' : (cloudLogged ? 'btn-tonal' : '')}" id="slCloudBtn" type="button" title="${esc(s.slicerCloudTitle || 'Orca Cloud')}">☁ ${esc(cloudBtnLabel)}${st.cloudConflict ? ' ⚠' : ''}</button>
            ${cloudLogged ? `<button class="btn btn-sm" id="slCloudQuickSyncBtn" type="button" title="${esc(s.slicerCloudSyncNow || 'Sync now')}">↻</button>` : ''}
            <button class="btn btn-sm" id="slUndoBtn" type="button" title="${esc(s.slicerUndo || 'Undo')}">↶</button>
            <button class="btn btn-sm" id="slRedoBtn" type="button" title="${esc(s.slicerRedo || 'Redo')}">↷</button>
            <button class="btn btn-sm" id="slNewBtn" type="button">${esc(s.slicerNewProject || 'New')}</button>
            ${hasKlipper ? `<button class="btn btn-sm btn-primary" id="slSyncAllBtn" type="button" ${st.syncBusy ? 'disabled' : ''}>${esc(s.slicerSyncAll || 'Sync Klipper')}</button>` : ''}
          </div>
        </div>

        ${st.cloudConflict ? `
          <div class="banner-warn row-between" style="flex-wrap:wrap;gap:8px">
            <div>
              <strong>${esc(s.slicerCloudConflictTitle || 'Orca Cloud Sync Conflict')}:</strong>
              <span>${esc(st.cloudConflict.text || '')}</span>
            </div>
            <div class="row" style="gap:6px">
              <button class="btn btn-sm btn-primary" id="slCloudBannerPull" type="button">${esc(s.slicerCloudPull || 'Pull from cloud')}</button>
              <button class="btn btn-sm btn-danger" id="slCloudBannerPush" type="button">${esc(s.slicerCloudPush || 'Force push local')}</button>
            </div>
          </div>
        ` : ''}

        <div class="slicer-workspace ${sl.mode === 'full' ? (sl.widePanel ? 'full-wide' : 'full-mode') : ''}">
          <div class="card slicer-viewport-card">
            <div class="slicer-stage" id="slicerStage">
              <img id="slicerStageImg" class="slicer-stage-img ${sl.vpBlobUrl ? '' : 'hidden'}" ${sl.vpBlobUrl ? `src="${sl.vpBlobUrl}"` : ''} alt="3D Viewport">
              <div class="slicer-stage-overlays" id="slStageOverlay"></div>
              <input type="file" id="slFileInput" class="hidden" multiple accept=".stl,.3mf,.obj,.step,.stp,.svg,.zip,.amf">

              <div class="slicer-stage-overlay-top">
                <div class="slicer-floating-bar">
                  <button class="btn btn-sm ${!st.previewShown ? 'btn-primary' : ''}" id="slTabPrepare" type="button">${esc(s.slicerPrepare || 'Prepare')}</button>
                  <button class="btn btn-sm ${st.previewShown ? 'btn-primary' : ''}" id="slTabPreview" type="button" ${st.canExport ? '' : 'disabled'}>${esc(s.slicerPreview || 'Preview')}</button>
                </div>
                <div class="slicer-floating-bar">
                  <button class="btn btn-sm" id="slAddFileBtn" type="button">+ ${esc(s.slicerAddModel || 'Add')}</button>
                  <button class="btn btn-sm" id="slAddCubeBtn" type="button">${esc(s.slicerAddCube || '+ Cube')}</button>
                  ${!st.previewShown ? `
                    <button class="btn btn-sm" id="slArrangeBtn" type="button" ${st.hasObjects ? '' : 'disabled'}>${esc(s.slicerArrange || 'Arrange')}</button>
                    <button class="btn btn-sm" id="slOrientBtn" type="button" ${st.hasObjects ? '' : 'disabled'}>${esc(s.slicerOrient || 'Orient')}</button>
                    <button class="btn btn-sm" id="slClearBtn" type="button" ${st.hasObjects ? '' : 'disabled'}>${esc(s.slicerClearPlate || 'Clear')}</button>
                  ` : ''}
                  <button class="btn btn-sm" id="slViewIso" type="button">${esc(s.slicerViewIso || 'Iso')}</button>
                  <button class="btn btn-sm" id="slViewTop" type="button">${esc(s.slicerViewTop || 'Top')}</button>
                  <button class="btn btn-sm" id="slViewFront" type="button">${esc(s.slicerViewFront || 'Front')}</button>
                  <button class="btn btn-sm" id="slCenterBtn" type="button" title="${esc(s.slicerCenterView || 'Center')}">⌖</button>
                </div>
              </div>

              ${buildStageGizmoRailHtml()}
              ${buildStageGizmoPanelHtml()}
              ${buildSectionPopoverHtml()}
              ${buildImexGhostHtml()}

              ${(!st.hasObjects && !st.previewShown) ? `
                <div class="slicer-stage-empty">
                  <div style="font-weight:700">${esc(s.slicerDropHint || 'Drop STL / 3MF / OBJ / STEP / SVG / ZIP')}</div>
                  <div class="row">
                    <button class="btn btn-primary btn-sm" id="slEmptyUploadBtn" type="button">${esc(s.slicerAddModel || 'Add model')}</button>
                    <button class="btn btn-sm" id="slEmptyCubeBtn" type="button">${esc(s.slicerAddCube || '+ Cube')}</button>
                  </div>
                </div>
              ` : ''}

              ${st.slicing ? `
                <div class="slicer-stage-progress">
                  <div class="row-between" style="margin-bottom:6px">
                    <strong id="slStageProgText">${esc(st.sliceEvent?.text || s.slicerSlicing || 'Slicing...')}</strong>
                    <span id="slStageProgPct">${Math.max(0, Math.min(100, st.sliceEvent?.percent || 0))}%</span>
                  </div>
                  <div class="progress-bar"><div class="progress-fill" id="slStageProgBar" style="width:${Math.max(0, Math.min(100, st.sliceEvent?.percent || 0))}%"></div></div>
                </div>
              ` : ''}
            </div>

            <div class="row-between">
              <span class="subtext">${esc(s.slicerViewportHint || 'Drag = Orbit • Shift/Right = Pan • Wheel = Zoom • Click = Select')}</span>
              <span class="subtext">${esc(s.slicerPlateLabel || 'Plate')} ${curPlate + 1}/${Math.max(1, plates.length)}</span>
            </div>

            ${st.previewShown && layers.length > 0 ? `
              <div class="slicer-layer-bar">
                <strong>${esc(s.slicerLayers || 'Layers')}</strong>
                <input type="range" id="slLayerRange" min="0" max="${Math.max(0, layers.length - 1)}" value="${Math.min(lr[1] ?? (layers.length - 1), layers.length - 1)}">
                <span id="slLayerReadout" style="font-weight:700">${(lr[1] ?? (layers.length - 1)) + 1}/${layers.length} (${Number(layers[Math.min(lr[1] ?? (layers.length - 1), layers.length - 1)] || 0).toFixed(2)} mm)</span>
                ${viewTypes.length > 0 ? `
                  <select class="select" id="slViewTypeSel" style="max-width:190px">
                    ${viewTypes.map(vt => `<option value="${esc(vt.id)}" ${vt.id === curViewType ? 'selected' : ''}>${esc(vt.name || vt.label || vt.id)}</option>`).join('')}
                  </select>
                ` : ''}
              </div>
              ${previewSectionRows.length > 0 ? `
                <div class="slicer-legend-grid">
                  ${previewSectionRows.map(row => {
                    const col = Array.isArray(row.color) ? `rgb(${row.color[0]},${row.color[1]},${row.color[2]})` : '#888';
                    const lbl = (row.cols || []).join(' • ');
                    return `<span class="slicer-legend-chip" style="${row.visible === false ? 'opacity:0.45;' : ''}${row.toggle ? 'cursor:pointer;' : ''}" ${row.toggle ? `data-legend-toggle="${esc(JSON.stringify(row.toggle))}"` : ''}><span class="slicer-legend-swatch" style="background:${col}"></span>${esc(lbl)}</span>`;
                  }).join('')}
                </div>
              ` : ''}
            ` : ''}
          </div>

          <div class="slicer-sidebar">
            ${summaryPairs.length > 0 ? `
              <div class="card col-stack" style="gap:8px">
                <strong>${esc(s.slicerResult || 'Slice Result')}</strong>
                <div class="grid-3">
                  ${summaryPairs.map(([k, v]) => `
                    <div class="card-inset">
                      <div class="subtext">${esc(k)}</div>
                      <div style="font-weight:800;color:var(--primary)">${esc(v)}</div>
                    </div>
                  `).join('')}
                </div>
              </div>
            ` : ''}

            ${st.sliceResult?.state === 'error' ? `<div class="banner-error">${esc(st.sliceResult.text || 'Slice failed')}</div>` : ''}
            ${(st.sliceWarnings || []).length > 0 ? `<div class="banner-warn">${st.sliceWarnings.map(w => esc(w)).join('<br>')}</div>` : ''}

            ${sl.mode === 'quick' ? `
              <div class="card col-stack" style="gap:8px">
                <div class="row-between" style="flex-wrap:wrap;gap:6px">
                  <strong>${esc(s.slicerPrinter || 'Printer')}</strong>
                  <div class="row" style="gap:4px;flex-wrap:wrap">
                    <button class="btn btn-sm" id="slWizardBtn" type="button">${esc(s.slicerWizardBtn || 'Printers...')}</button>
                    <button class="btn btn-sm" id="slCreatePrinterModalBtn" type="button">${esc(s.slicerCreatePrinterBtn || '+ Printer...')}</button>
                    ${hasKlipper ? `<button class="btn btn-sm" id="slSyncHostBtn" type="button">${esc(s.slicerSyncHost || 'Sync Host')}</button>` : ''}
                    ${hasKlipper ? `<button class="btn btn-sm" id="slSyncBedBtn" type="button">${esc(s.slicerSyncBed || 'Sync Bed')}</button>` : ''}
                    ${hasKlipper ? `<button class="btn btn-sm" id="slCreatePrinterBtn" type="button">${esc(s.slicerCreateKlipperPrinter || 'From Klipper')}</button>` : ''}
                  </div>
                </div>
                ${buildPresetSelectHtml(printerList, printer.name || '', 'slQuickPrinterSel')}
                <div class="subtext">
                  ${esc(s.slicerNozzle || 'Nozzle')}: <strong>${Number(printer.nozzle_diameter || 0.4).toFixed(2).replace(/\.?0+$/, '')} mm</strong>
                  ${hasKlipper ? ` • Klipper: ${Math.round((appState.printer?.bedMaxX || 220) - (appState.printer?.bedMinX || 0))}×${Math.round((appState.printer?.bedMaxY || 220) - (appState.printer?.bedMinY || 0))} mm` : ''}
                </div>
              </div>

              <div class="card col-stack" style="gap:8px">
                <div class="row-between">
                  <strong>${esc(s.slicerFilaments || 'Filaments')} (${physical.length})</strong>
                  <div class="row" style="gap:4px">
                    ${hasKlipper ? `<button class="btn btn-sm btn-primary" id="slSyncFilamentsBtn" type="button">${esc(syncFilamentsLabel)}</button>` : ''}
                    ${hasKlipper && aceSlots.length > 0 && hasMultiHeads ? `<button class="btn btn-sm" id="slSyncHeadsBtn" type="button">${esc(s.slicerSyncHeadsOnly || 'Heads only')}</button>` : ''}
                    ${semm && physical.length > 1 ? `<button class="btn btn-sm" id="slFilRemBtn" type="button">−</button>` : ''}
                    ${semm && !area.at_limit ? `<button class="btn btn-sm" id="slFilAddBtn" type="button">+</button>` : ''}
                  </div>
                </div>
                ${(aceSlots.length > 0 || externalLoadedHeads.length > 0) ? `
                  <div class="slicer-ace-strip">
                    ${aceSlots.map((as, idx) => {
                      const real = hasRealAceSlot(as);
                      const empty = !real || (String(as.status || '').toLowerCase() === 'empty' && !as.material);
                      const rawCss = as.colorCss || (as.colorHex != null ? `#${(Number(as.colorHex) & 0xFFFFFF).toString(16).padStart(6, '0')}` : '');
                      const hex = empty ? '#7A8288' : (/^#[0-9a-fA-F]{6}$/.test(rawCss) ? rawCss : '#7A8288');
                      return `<span class="slicer-ace-chip"><span class="slicer-legend-swatch" style="background:${esc(hex)}"></span>#${idx + 1} ${empty ? esc(s.slicerSlotEmpty || 'Empty') : esc(as.material || 'PLA')}</span>`;
                    }).join('')}
                    ${externalLoadedHeads.map(th => {
                      const rawCss = th.filamentColorCss || (th.filamentColorHex != null ? `#${(Number(th.filamentColorHex) & 0xFFFFFF).toString(16).padStart(6, '0')}` : '');
                      const hex = /^#[0-9a-fA-F]{6}$/.test(rawCss) ? rawCss : '#009688';
                      return `<span class="slicer-ace-chip"><span class="slicer-legend-swatch" style="background:${esc(hex)}"></span>${esc(th.label || `T${th.index}`)} ${esc(th.filamentMaterial || 'PLA')}</span>`;
                    }).join('')}
                  </div>
                ` : ''}
                <div class="col-stack" style="gap:6px">
                  ${physical.map(slotIdx => {
                    const fl = filaments[slotIdx] || {};
                    const col = /^#[0-9a-fA-F]{6}/.test(fl.color || '') ? fl.color.slice(0, 7) : '#009688';
                    return `
                      <div class="slicer-filament-row">
                        <label class="slicer-color-btn" style="background:${esc(col)}">
                          <input type="color" class="sl-fil-color" data-fil-slot="${slotIdx}" value="${esc(col)}">
                        </label>
                        <select class="select sl-fil-sel" data-fil-slot="${slotIdx}">
                          ${(fl.name && !filamentList.some(it => it.name === fl.name) ? [{ name: fl.name, label: fl.name, compatible: false }, ...filamentList] : filamentList).map(it => `<option value="${esc(it.name)}" ${it.name === fl.name ? 'selected' : ''}>${esc(it.label || it.name)}${it.compatible === false ? ' (!)' : ''}</option>`).join('')}
                        </select>
                      </div>
                    `;
                  }).join('')}
                </div>
              </div>

              <div class="card col-stack" style="gap:10px">
                <div class="row-between">
                  <strong>${esc(s.slicerQuickSettings || 'Quick Settings')}</strong>
                  <button class="btn btn-sm" id="slOpenFullPrintBtn" type="button">${esc(s.slicerAllSettings || 'All settings')}</button>
                </div>
                ${buildPresetSelectHtml(processList, process.name || '', 'slQuickProcessSel')}
                ${cfg ? `
                  <div>
                    <div class="row-between" style="margin-bottom:4px"><span class="subtext">${esc(s.slicerLayerHeight || 'Layer height')}</span><strong>${esc(layerVal)} mm</strong></div>
                    <div class="slicer-chips-row">
                      ${['0.12', '0.16', '0.20', '0.24', '0.28'].map(lh => `
                        <button class="btn btn-sm ${Math.abs(parseFloat(layerVal) - parseFloat(lh)) < 0.005 ? 'btn-primary' : ''}" data-q-layer="${lh}" type="button">${lh} mm</button>
                      `).join('')}
                    </div>
                  </div>
                  <div>
                    <div class="row-between" style="margin-bottom:4px"><span class="subtext">${esc(s.slicerInfill || 'Infill')}</span><strong>${infillPct}%</strong></div>
                    <div class="slicer-chips-row">
                      ${['10', '15', '20', '40', '100'].map(inf => `
                        <button class="btn btn-sm ${Number(inf) === infillPct ? 'btn-primary' : ''}" data-q-infill="${inf}${infillUsesPct ? '%' : ''}" type="button">${inf}%</button>
                      `).join('')}
                    </div>
                  </div>
                  <div class="row-between">
                    <div>
                      <div class="subtext" style="margin-bottom:4px">${esc(s.slicerWalls || 'Wall loops')}</div>
                      <div class="row" style="gap:6px">
                        <button class="btn btn-sm" id="slWallDec" type="button">−</button>
                        <strong>${wallLoops}</strong>
                        <button class="btn btn-sm" id="slWallInc" type="button">+</button>
                      </div>
                    </div>
                    <div>
                      <div class="subtext" style="margin-bottom:4px">${esc(s.slicerSupports || 'Supports')}</div>
                      <label class="row" style="cursor:pointer">
                        <input type="checkbox" id="slSupToggle" ${supportOn ? 'checked' : ''}>
                        <span>${esc(supportOn ? (s.slicerEnabled || 'On') : (s.slicerDisabled || 'Off'))}</span>
                      </label>
                    </div>
                  </div>
                  ${supportOn && sl.schema?.support_type ? `
                    <div>
                      <div class="subtext" style="margin-bottom:4px">${esc(s.slicerSupportType || 'Support type')}</div>
                      <div class="slicer-chips-row">
                        ${(sl.schema.support_type.enum_values || ['normal(auto)', 'tree(auto)']).map((v, i) => `
                          <button class="btn btn-sm ${v === curSupType ? 'btn-primary' : ''}" data-q-suptype="${esc(v)}" type="button">${esc((sl.schema.support_type.enum_labels || [])[i] || v)}</button>
                        `).join('')}
                      </div>
                    </div>
                  ` : ''}
                  ${sl.schema?.brim_type ? `
                    <div>
                      <div class="subtext" style="margin-bottom:4px">${esc(s.slicerBrim || 'Brim')}</div>
                      <div class="slicer-chips-row">
                        ${(sl.schema.brim_type.enum_values || ['no_brim', 'outer_only', 'auto_brim']).slice(0, 4).map((v, i) => `
                          <button class="btn btn-sm ${v === curBrim ? 'btn-primary' : ''}" data-q-brim="${esc(v)}" type="button">${esc((sl.schema.brim_type.enum_labels || [])[i] || v)}</button>
                        `).join('')}
                      </div>
                    </div>
                  ` : ''}
                ` : `<div class="row"><div class="spinner"></div><span class="subtext">${esc(s.loading || 'Loading...')}</span></div>`}
              </div>
            ` : `
              ${sl.showPrinterBar ? buildPrinterFilamentSummaryCard() : ''}
              <div class="card col-stack" style="gap:10px">
                <div class="slicer-subtabs">
                  ${[
                    ['process', s.slicerTabProcess || 'Process'],
                    ['filament', s.slicerTabFilament || 'Filament'],
                    ['printer', s.slicerTabPrinter || 'Printer'],
                    ['objects', s.slicerTabObjects || 'Objects'],
                    ['view', s.slicerTabView || 'View']
                  ].map(([id, lbl]) => `
                    <button class="btn btn-sm ${sl.fullTab === id ? 'btn-primary' : ''}" data-sl-subtab="${id}" type="button">${esc(lbl)}</button>
                  `).join('')}
                </div>
                ${sl.fullTab === 'objects' ? buildObjectsHtml() : sl.fullTab === 'view' ? buildViewOptionsHtml() : buildFullSettingsHtml()}
              </div>
            `}

            <div class="slicer-action-bar">
              ${st.slicing ? `
                <div style="flex:1;min-width:160px">
                  <div class="subtext" id="slBarProgText">${esc(st.sliceEvent?.text || s.slicerSlicing || 'Slicing...')}</div>
                  <div class="progress-bar" style="margin-top:4px"><div class="progress-fill" id="slBarProgBar" style="width:${Math.max(0, Math.min(100, st.sliceEvent?.percent || 0))}%"></div></div>
                </div>
                <button class="btn btn-danger" id="slCancelSliceBtn" type="button">${esc(s.slicerCancelSlice || 'Cancel')}</button>
              ` : `
                <div class="row" style="flex:1;gap:6px">
                  <button class="btn btn-primary" id="slSliceBtn" type="button" ${st.hasObjects ? '' : 'disabled'}>
                    ${esc(st.canExport && !st.previewShown ? (s.slicerPreview || 'Preview') : st.canExport ? (s.slicerReslice || 'Re-slice') : (s.slicerSlice || 'Slice'))}
                  </button>
                  ${hasKlipper ? `<button class="btn btn-primary" id="slSlicePrintBtn" type="button" ${st.hasObjects ? '' : 'disabled'}>${esc(st.canExport ? (s.startPrint || 'Print') : (s.slicerSliceAndPrint || 'Slice & Print'))}</button>` : ''}
                  ${hasKlipper && st.canExport ? `<button class="btn" id="slUploadKlipperBtn" type="button">${esc(s.slicerUploadKlipper || 'Upload')}</button>` : ''}
                </div>
                ${st.canExport ? `
                  <div class="row" style="gap:6px">
                    <button class="btn btn-sm" id="slExportGcodeBtn" type="button">${esc(s.slicerExportGcode || 'G-code')}</button>
                    <button class="btn btn-sm" id="slExport3mfBtn" type="button">3MF</button>
                  </div>
                ` : ''}
              `}
            </div>
          </div>
        </div>
      </div>
    `;

    main.scrollTop = prevMainScroll;
    const newSettingsScroll = main.querySelector('.slicer-settings-scroll');
    if (newSettingsScroll) newSettingsScroll.scrollTop = prevSettingsScroll;
    const newObjectsScroll = main.querySelector('.slicer-objects-list');
    if (newObjectsScroll) newObjectsScroll.scrollTop = prevObjectsScroll;
    const newGizmoScroll = main.querySelector('.slicer-gizmo-panel');
    if (newGizmoScroll) newGizmoScroll.scrollTop = prevGizmoScroll;

    // Bind interactive viewport pointer, wheel, and drag-and-drop events
    const stage = document.getElementById('slicerStage');
    const fileInput = document.getElementById('slFileInput');
    if (fileInput) {
      fileInput.onchange = (e) => uploadSlicerFiles(e.target.files);
    }
    if (stage) {
      stage.addEventListener('contextmenu', async (e) => {
        e.preventDefault();
        if (st.previewShown) return;
        const sz = slicerStageSize(false);
        const { px, py } = slicerStageCoords(stage.getBoundingClientRect(), e.clientX, e.clientY, sz);
        try {
          const res = await apiJson('/api/slicer/viewport/action', {
            method: 'POST',
            body: JSON.stringify({ action: 'right_click', x: px, y: py, w: sz.w, h: sz.h })
          });
          if (res.state) sl.state = res.state;
          if (res.overlay) sl.overlay = res.overlay;
          if (res.ui === 'imex_mode' && res.imexMenu) {
            openSlicerImexModeModal({ plate: res.plate, ...(res.imexMenu) });
          } else if (res.imex_mode) {
            openSlicerImexModeModal(res.imex_mode);
          } else if (res.handled) {
            sl.gizmoDataKey = '';
            renderSlicerTab(true);
          } else if (res.menu?.items) {
            showSlicerContextMenu(e.clientX, e.clientY, res.menu.items);
            await fetchViewportFrame(false);
          }
        } catch (_) {}
      });
      stage.addEventListener('dblclick', async (e) => {
        if (e.target.closest('.slicer-floating-bar, .slicer-gizmo-rail, .slicer-gizmo-panel, .slicer-gizmo-pill, .slicer-section-popover, .slicer-imex-ghost, .slicer-stage-empty, .slicer-stage-progress, .slicer-ov-plate, .slicer-ov-measure')) return;
        const sz = slicerStageSize(false);
        const { px, py } = slicerStageCoords(stage.getBoundingClientRect(), e.clientX, e.clientY, sz);
        try {
          await sendVpFrameAction({ action: 'double_tap', x: px, y: py, w: sz.w, h: sz.h }, { interactive: false, skipState: true, settleMs: 0 });
        } catch (_) {}
      });
      stage.addEventListener('dragover', e => {
        e.preventDefault();
        stage.classList.add('dragover');
      });
      stage.addEventListener('dragleave', () => stage.classList.remove('dragover'));
      stage.addEventListener('drop', e => {
        e.preventDefault();
        stage.classList.remove('dragover');
        if (e.dataTransfer?.files?.length) uploadSlicerFiles(e.dataTransfer.files);
      });
      stage.addEventListener('pointerdown', async (e) => {
        if (e.target.closest('.slicer-floating-bar, .slicer-gizmo-rail, .slicer-gizmo-panel, .slicer-gizmo-pill, .slicer-section-popover, .slicer-imex-ghost, .slicer-stage-empty, .slicer-stage-progress, .slicer-ov-plate, .slicer-ov-measure')) return;
        stage.setPointerCapture(e.pointerId);
        const rect = stage.getBoundingClientRect();
        const szCrisp = slicerStageSize(false);
        const szInt = slicerStageSize(true);
        const { px, py } = slicerStageCoords(rect, e.clientX, e.clientY, szCrisp);
        const isPaint = !st.previewShown && e.button === 0 && !e.shiftKey && SLICER_PAINT_GIZMOS.has(st.activeGizmo || '');
        const isVlh = !st.previewShown && e.button === 0 && !e.shiftKey && st.activeGizmo === 'Variable layer height';
        const mode = (e.button === 2 || e.button === 1 || e.shiftKey) ? 'pan' : isPaint ? 'paint' : isVlh ? 'vlh' : 'orbit';
        const dragState = {
          id: e.pointerId,
          startX: e.clientX,
          startY: e.clientY,
          lastX: e.clientX,
          lastY: e.clientY,
          moved: false,
          mode,
          draggingObj: false,
          vlhStarted: false,
          busy: false,
          w: szCrisp.w,
          h: szCrisp.h,
          intW: szInt.w,
          intH: szInt.h,
          px, py
        };
        sl.vpDrag = dragState;
        if (mode === 'paint') {
          try {
            const cInt = slicerStageCoords(rect, e.clientX, e.clientY, szInt);
            await sendVpFrameAction(
              { action: 'paint_tap', x: cInt.px, y: cInt.py, w: szInt.w, h: szInt.h },
              { interactive: true, skipState: true, settleMs: 180 }
            );
          } catch (_) {}
          return;
        }
        if (mode === 'vlh') {
          try {
            const res = await apiJson('/api/slicer/viewport/action', {
              method: 'POST',
              body: JSON.stringify({ action: 'vlh_press', x: px, y: py, w: szCrisp.w, h: szCrisp.h })
            });
            if (res.started && sl.vpDrag === dragState) {
              dragState.vlhStarted = true;
              await fetchViewportFrame(true);
              return;
            }
            dragState.mode = 'orbit';
          } catch (_) { dragState.mode = 'orbit'; }
        }
        if (dragState.mode === 'orbit' && !st.previewShown && st.hasObjects) {
          try {
            const res = await apiJson('/api/slicer/viewport/action', {
              method: 'POST',
              body: JSON.stringify({ action: 'drag_start', x: px, y: py, w: szCrisp.w, h: szCrisp.h })
            });
            if (res.started && sl.vpDrag === dragState) {
              dragState.draggingObj = true;
            }
          } catch (_) {}
        }
      });
      stage.addEventListener('pointermove', async (e) => {
        const d = sl.vpDrag;
        if (!d || d.id !== e.pointerId) return;
        const dxTot = e.clientX - d.startX;
        const dyTot = e.clientY - d.startY;
        if (!d.moved && Math.hypot(dxTot, dyTot) > 4) d.moved = true;
        const rect = stage.getBoundingClientRect();
        const intSz = { w: d.intW, h: d.intH };
        const { px, py, sx, sy } = slicerStageCoords(rect, e.clientX, e.clientY, intSz);
        if (d.mode === 'paint') {
          if (d.busy) return;
          d.busy = true;
          try {
            await sendVpFrameAction(
              { action: 'paint_tap', x: px, y: py, w: intSz.w, h: intSz.h },
              { interactive: true, skipState: true, settleMs: 180 }
            );
          } catch (_) {} finally { d.busy = false; }
          return;
        }
        if (d.vlhStarted) {
          if (d.busy) return;
          d.busy = true;
          try {
            await sendVpFrameAction(
              { action: 'vlh_move', x: px, y: py, w: intSz.w, h: intSz.h },
              { interactive: true, skipState: true, settleMs: 180 }
            );
          } catch (_) {} finally { d.busy = false; }
          return;
        }
        if (!d.moved || d.busy) return;
        const dx = (e.clientX - d.lastX) * sx;
        const dy = (e.clientY - d.lastY) * sy;
        d.lastX = e.clientX;
        d.lastY = e.clientY;
        d.busy = true;
        try {
          if (d.draggingObj) {
            await sendVpFrameAction(
              { action: 'drag_move', x: px, y: py, w: intSz.w, h: intSz.h },
              { interactive: true, skipState: true, settleMs: 180 }
            );
          } else {
            await sendVpFrameAction(
              { action: d.mode, dx, dy, w: intSz.w, h: intSz.h },
              { interactive: true, skipState: true, settleMs: 180 }
            );
          }
        } catch (_) {
        } finally {
          d.busy = false;
        }
      });
      const finishPointer = async (e) => {
        const d = sl.vpDrag;
        if (!d || d.id !== e.pointerId) return;
        sl.vpDrag = null;
        try { stage.releasePointerCapture(e.pointerId); } catch (_) {}
        const rect = stage.getBoundingClientRect();
        const { px, py } = slicerStageCoords(rect, e.clientX, e.clientY, { w: d.w, h: d.h });
        if (d.vlhStarted) {
          if (sl.vpSettleTimer) { clearTimeout(sl.vpSettleTimer); sl.vpSettleTimer = null; }
          try {
            const res = await apiJson('/api/slicer/viewport/action', {
              method: 'POST',
              body: JSON.stringify({ action: 'vlh_release', w: d.w, h: d.h })
            });
            if (res.state) sl.state = res.state;
            if (res.overlay) sl.overlay = res.overlay;
            sl.gizmoDataKey = '';
            renderSlicerTab(true);
          } catch (_) {}
          return;
        }
        if (d.mode === 'paint') {
          if (sl.vpSettleTimer) { clearTimeout(sl.vpSettleTimer); sl.vpSettleTimer = null; }
          await fetchViewportFrame(false);
          return;
        }
        if (d.draggingObj) {
          if (sl.vpSettleTimer) { clearTimeout(sl.vpSettleTimer); sl.vpSettleTimer = null; }
          try {
            const res = await apiJson('/api/slicer/viewport/action', {
              method: 'POST',
              body: JSON.stringify({ action: 'drag_end', w: d.w, h: d.h })
            });
            if (res.state) sl.state = res.state;
            if (res.overlay) sl.overlay = res.overlay;
            sl.gizmoDataKey = '';
            sl.gizmoInfoKey = '';
            renderSlicerTab(true);
          } catch (_) {}
          return;
        }
        if (!d.moved && e.button === 0) {
          try {
            const res = await apiJson('/api/slicer/viewport/action', {
              method: 'POST',
              body: JSON.stringify({ action: 'pick', x: px, y: py, add: e.ctrlKey || e.metaKey, w: d.w, h: d.h })
            });
            if (res.state) sl.state = res.state;
            if (res.overlay) sl.overlay = res.overlay;
            const psIdx = res.openPlateSettings ?? res.plate_settings;
            if (psIdx != null) {
              openSlicerPlateDialog(Number(psIdx));
            } else if (res.imex_ghost) {
              sl.imexGhost = res.imex_ghost;
              renderSlicerTab(true);
            } else if (res.handled) {
              sl.gizmoDataKey = '';
              renderSlicerTab(true);
            } else {
              sl.imexGhost = null;
              sl.gizmoDataKey = '';
              sl.gizmoInfoKey = '';
              renderSlicerTab(true);
            }
          } catch (_) {}
        }
      };
      stage.addEventListener('pointerup', finishPointer);
      stage.addEventListener('pointercancel', finishPointer);
      stage.addEventListener('wheel', (e) => {
        e.preventDefault();
        const step = e.deltaY < 0 ? 1.15 : 0.87;
        sl.vpWheelFactor = (sl.vpWheelFactor || 1) * step;
        sl.vpWheelPt = { clientX: e.clientX, clientY: e.clientY };
        const drainWheel = async () => {
          if (sl.vpWheelBusy) return;
          sl.vpWheelBusy = true;
          try {
            while (sl.vpWheelFactor && Math.abs(sl.vpWheelFactor - 1) > 0.001) {
              const factor = sl.vpWheelFactor;
              const pt = sl.vpWheelPt || { clientX: e.clientX, clientY: e.clientY };
              sl.vpWheelFactor = 1;
              const sz = slicerStageSize(true);
              const { px, py } = slicerStageCoords(stage.getBoundingClientRect(), pt.clientX, pt.clientY, sz);
              await sendVpFrameAction(
                { action: 'zoom', factor, x: px, y: py, w: sz.w, h: sz.h },
                { interactive: true, skipState: true, settleMs: 200 }
              );
            }
          } catch (_) {
          } finally {
            sl.vpWheelBusy = false;
            if (sl.vpWheelFactor && Math.abs(sl.vpWheelFactor - 1) > 0.001) drainWheel();
          }
        };
        drainWheel();
      }, { passive: false });
    }

    // Bind topbar & stage toolbar actions
    const bind = (id, fn) => { const el = document.getElementById(id); if (el) el.onclick = fn; };
    bind('slModeQuick', () => {
      sl.mode = 'quick';
      try { localStorage.setItem('kc_slicer_mode', 'quick'); } catch (_) {}
      apiJson('/api/settings', { method: 'POST', body: JSON.stringify({ slicerMode: 'quick' }) }).catch(() => {});
      renderSlicerTab(true);
    });
    bind('slModeFull', async () => {
      sl.mode = 'full';
      try { localStorage.setItem('kc_slicer_mode', 'full'); } catch (_) {}
      apiJson('/api/settings', { method: 'POST', body: JSON.stringify({ slicerMode: 'full' }) }).catch(() => {});
      await promoteFullOrcaToExpertIfNeeded(sl.fullConfig || sl.quickConfig || { mode: 0 });
      renderSlicerTab(true);
    });
    const settingsModeSel = document.getElementById('slSettingsModeSel');
    if (settingsModeSel) {
      settingsModeSel.onchange = async (e) => {
        sl.userPickedMode = true;
        try {
          const r = await apiJson('/api/slicer/mode', { method: 'POST', body: JSON.stringify({ mode: e.target.value }) });
          if (r.state) sl.state = r.state;
          sl.fullConfigKey = '';
          sl.quickConfig = null;
          sl.fullConfig = null;
          renderSlicerTab(true);
        } catch (err) { toast(s.slicerTitle || 'OrcaSlicer', err.message, 'error'); }
      };
    }
    const calibSel = document.getElementById('slCalibSel');
    if (calibSel) {
      calibSel.onchange = (e) => {
        const kind = e.target.value;
        e.target.value = '';
        if (kind) openSlicerCalibModal(kind);
      };
    }
    bind('slPrefsBtn', () => openSlicerPrefsModal());
    bind('slHostBtn', () => openSlicerHostModal());
    bind('slCloudBtn', () => openSlicerCloudModal());
    bind('slCloudQuickSyncBtn', async () => {
      try {
        const res = await apiJson('/api/slicer/cloud', { method: 'POST', body: JSON.stringify({ action: 'sync' }) });
        if (res.state) sl.state = res.state;
        sl.presetLists = {};
        sl.fullConfigKey = '';
        toast(s.slicerCloudBtn || 'Orca Cloud', 'OK', 'success');
        renderSlicerTab(true);
      } catch (e) { toast(s.slicerCloudBtn || 'Orca Cloud', e.message, 'error'); }
    });
    const resolveBannerConflict = async (mode) => {
      if (!st.cloudConflict) return;
      try {
        const res = await apiJson('/api/slicer/cloud', { method: 'POST', body: JSON.stringify({ action: 'conflict', id: st.cloudConflict.id, mode }) });
        if (res.state) sl.state = res.state;
        sl.presetLists = {};
        sl.fullConfigKey = '';
        renderSlicerTab(true);
      } catch (e) { toast(s.slicerCloudBtn || 'Orca Cloud', e.message, 'error'); }
    };
    bind('slCloudBannerPull', () => resolveBannerConflict(0));
    bind('slCloudBannerPush', () => resolveBannerConflict(1));
    bind('slTogglePBarBtn', () => {
      sl.showPrinterBar = !sl.showPrinterBar;
      renderSlicerTab(true);
    });
    bind('slWideToggleBtn', () => {
      sl.widePanel = !sl.widePanel;
      try { localStorage.setItem('kc_slicer_wide', sl.widePanel ? '1' : '0'); } catch (_) {}
      renderSlicerTab(true);
    });
    bind('slUndoBtn', async () => { await slicerPost('/api/slicer/project/action', { action: 'undo' }); sl.fullConfigKey = ''; renderSlicerTab(true); });
    bind('slRedoBtn', async () => { await slicerPost('/api/slicer/project/action', { action: 'redo' }); sl.fullConfigKey = ''; renderSlicerTab(true); });
    bind('slNewBtn', async () => { await slicerPost('/api/slicer/project/action', { action: 'new' }); sl.selectedObj = null; sl.fullConfigKey = ''; renderSlicerTab(true); });
    bind('slSyncAllBtn', async () => {
      try {
        const res = await apiJson('/api/slicer/sync', { method: 'POST', body: JSON.stringify({ mode: 'all' }) });
        if (res.state) sl.state = res.state;
        sl.fullConfigKey = '';
        toast(s.slicerTitle || 'OrcaSlicer', res.message || 'OK', 'success');
        renderSlicerTab(true);
      } catch (e) { toast(s.slicerTitle || 'OrcaSlicer', e.message, 'error'); }
    });
    bind('slAddFileBtn', () => fileInput?.click());
    bind('slEmptyUploadBtn', () => fileInput?.click());
    const doAddCube = async () => {
      try {
        await slicerPost('/api/slicer/primitive');
        renderSlicerTab(true);
      } catch (e) { toast(s.slicerTitle || 'OrcaSlicer', e.message, 'error'); }
    };
    bind('slAddCubeBtn', doAddCube);
    bind('slEmptyCubeBtn', doAddCube);
    bind('slArrangeBtn', async () => { await slicerPost('/api/slicer/project/action', { action: 'arrange' }); renderSlicerTab(true); });
    bind('slOrientBtn', async () => { await slicerPost('/api/slicer/project/action', { action: 'orient' }); renderSlicerTab(true); });
    bind('slClearBtn', async () => { await slicerPost('/api/slicer/project/action', { action: 'clear' }); sl.selectedObj = null; renderSlicerTab(true); });
    const doVp = async (payload) => {
      if (payload.action === 'view' || payload.action === 'zoom_to' || payload.action === 'single_sided') {
        await sendVpFrameAction(payload, { interactive: false, skipState: true, settleMs: 0 });
        return;
      }
      const { w, h } = slicerStageSize(false);
      const res = await apiJson('/api/slicer/viewport/action', { method: 'POST', body: JSON.stringify({ ...payload, w, h }) });
      if (res.state) sl.state = res.state;
      if (res.overlay) sl.overlay = res.overlay;
      renderSlicerTab(true);
    };
    bind('slTabPrepare', () => doVp({ action: 'preview_toggle', shown: false }));
    bind('slTabPreview', () => { if (st.canExport) doVp({ action: 'preview_toggle', shown: true }); });
    bind('slViewIso', () => doVp({ action: 'view', name: 'iso' }));
    bind('slViewTop', () => doVp({ action: 'view', name: 'top' }));
    bind('slViewFront', () => doVp({ action: 'view', name: 'front' }));
    bind('slCenterBtn', () => doVp({ action: 'zoom_to', what: (selection.length && !st.previewShown) ? 'selection' : 'plate' }));

    // Preview layer slider, view type & legend toggles
    const layerInput = document.getElementById('slLayerRange');
    if (layerInput) {
      const pushLayerPreview = async (idx, isFinal) => {
        if (sl.layerBusy && !isFinal) {
          sl.layerPending = idx;
          return;
        }
        sl.layerBusy = true;
        try {
          if (isFinal) {
            sl.layerPending = null;
            if (sl.state?.preview) sl.state.preview.layer_range = [0, idx];
            await sendVpFrameAction(
              { action: 'preview_set', args: { layer_range: [0, idx] } },
              { interactive: false, skipState: true, settleMs: 0 }
            );
          } else {
            await sendVpFrameAction(
              { action: 'preview_set', args: { layer_range: [0, idx] } },
              { interactive: true, skipState: true, settleMs: 180 }
            );
          }
        } catch (_) {
        } finally {
          sl.layerBusy = false;
          if (sl.layerPending != null && sl.layerPending !== idx) {
            const nxt = sl.layerPending;
            sl.layerPending = null;
            pushLayerPreview(nxt, false);
          }
        }
      };
      layerInput.oninput = (e) => {
        const idx = Number(e.target.value);
        const readout = document.getElementById('slLayerReadout');
        if (readout) readout.textContent = `${idx + 1}/${layers.length} (${Number(layers[idx] || 0).toFixed(2)} mm)`;
        pushLayerPreview(idx, false);
      };
      layerInput.onchange = (e) => {
        const idx = Number(e.target.value);
        pushLayerPreview(idx, true);
      };
    }
    const vtSel = document.getElementById('slViewTypeSel');
    if (vtSel) {
      vtSel.onchange = (e) => doVp({ action: 'preview_set', args: { view_type: Number(e.target.value) } });
    }
    document.querySelectorAll('[data-legend-toggle]').forEach(el => {
      el.onclick = () => {
        try {
          const tg = JSON.parse(el.dataset.legendToggle);
          const args = tg.role != null ? { toggle_role: tg.role } : { toggle_option: tg.option };
          doVp({ action: 'preview_set', args });
        } catch (_) {}
      };
    });

    // Quick Mode bindings
    bind('slSyncHostBtn', async () => {
      const res = await apiJson('/api/slicer/sync', { method: 'POST', body: JSON.stringify({ mode: 'host' }) });
      if (res.state) sl.state = res.state;
      toast(s.slicerTitle || 'OrcaSlicer', res.message || 'OK', 'success');
      renderSlicerTab(true);
    });
    bind('slSyncBedBtn', async () => {
      const res = await apiJson('/api/slicer/sync', { method: 'POST', body: JSON.stringify({ mode: 'bed' }) });
      if (res.state) sl.state = res.state;
      toast(s.slicerTitle || 'OrcaSlicer', res.message || 'OK', 'success');
      renderSlicerTab(true);
    });
    bind('slCreatePrinterBtn', async () => {
      try {
        await slicerPost('/api/slicer/create-klipper-printer', {});
        sl.presetLists = {};
        sl.fullConfigKey = '';
        renderSlicerTab(true);
      } catch (e) { toast(s.slicerTitle || 'OrcaSlicer', e.message, 'error'); }
    });
    bind('slSyncFilamentsBtn', async () => {
      const res = await apiJson('/api/slicer/sync', { method: 'POST', body: JSON.stringify({ mode: 'filaments' }) });
      if (res.state) sl.state = res.state;
      sl.fullConfigKey = '';
      toast(s.slicerTitle || 'OrcaSlicer', res.message || 'OK', 'success');
      renderSlicerTab(true);
    });
    bind('slSyncHeadsBtn', async () => {
      const res = await apiJson('/api/slicer/sync', { method: 'POST', body: JSON.stringify({ mode: 'heads' }) });
      if (res.state) sl.state = res.state;
      sl.fullConfigKey = '';
      toast(s.slicerTitle || 'OrcaSlicer', res.message || 'OK', 'success');
      renderSlicerTab(true);
    });
    // Full Orca Menubar, Gizmo Rail, Gizmo Panels, Section & Ghost bindings
    document.querySelectorAll('[data-sl-menu]').forEach(el => {
      el.onclick = (e) => {
        e.stopPropagation();
        const id = el.dataset.slMenu;
        sl.openMenu = sl.openMenu === id ? '' : id;
        renderSlicerTab(true);
      };
    });
    document.querySelectorAll('[data-menu-act]').forEach(el => {
      el.onclick = async () => {
        const act = el.dataset.menuAct;
        sl.openMenu = '';
        if (act === 'new') { await slicerPost('/api/slicer/project/action', { action: 'new' }); sl.selectedObj = null; sl.fullConfigKey = ''; renderSlicerTab(true); }
        else if (act === 'import') fileInput?.click();
        else if (act === 'save_3mf') window.open('/api/slicer/export/3mf', '_blank');
        else if (act === 'export_gcode') window.open(`/api/slicer/export/gcode?plate=${curPlate}`, '_blank');
        else if (act === 'export_sliced_3mf') window.open(`/api/slicer/export/sliced-3mf?plate=${curPlate}&all=0`, '_blank');
        else if (act === 'export_sliced_all') window.open(`/api/slicer/export/sliced-3mf?plate=${curPlate}&all=1`, '_blank');
        else if (act === 'export_generic_3mf') window.open('/api/slicer/export/generic-3mf', '_blank');
        else if (act === 'export_stl') window.open('/api/slicer/export/stl', '_blank');
        else if (act === 'export_drc') window.open('/api/slicer/export/stl?format=drc', '_blank');
        else if (act === 'section_toggle') { sl.sectionOpen = !sl.sectionOpen; await slicerSectionCall('state'); }
        else if (act === 'assemble_toggle') { await slicerPost('/api/slicer/project/action', { action: 'assemble_set', view: !st.assembleView }); renderSlicerTab(true); }
        else if (act === 'clone') { await slicerRunObjectMenu('clone'); }
        else { await slicerPost('/api/slicer/project/action', { action: act }); sl.fullConfigKey = ''; renderSlicerTab(true); }
      };
    });
    document.querySelectorAll('[data-prim]').forEach(el => {
      el.onclick = async () => {
        sl.openMenu = '';
        await slicerPost('/api/slicer/primitive', { shape: el.dataset.prim });
        renderSlicerTab(true);
      };
    });
    document.querySelectorAll('[data-vp-view]').forEach(el => {
      el.onclick = () => { sl.openMenu = ''; doVp({ action: 'view', name: el.dataset.vpView }); };
    });
    document.querySelectorAll('[data-view-toggle]').forEach(el => {
      el.onclick = async () => {
        const k = el.dataset.viewToggle;
        const on = !(st.viewOptions?.[k]);
        await slicerPost('/api/slicer/project/action', { action: 'view_set', key: k, on });
        renderSlicerTab(true);
      };
    });
    document.querySelectorAll('[data-stage-gizmo]').forEach(el => {
      el.onclick = async () => {
        const g = el.dataset.stageGizmo;
        const next = (st.activeGizmo === g) ? '' : g;
        sl.gizmoFolded = false;
        await slicerGizmoCall('set', { name: next });
      };
    });
    bind('slRailSplitObj', async () => {
      if (selection.length) await slicerPost('/api/slicer/project/action', { action: 'split_objects', obj: selection[0].obj });
      renderSlicerTab(true);
    });
    bind('slRailSplitPart', async () => {
      if (selection.length) await slicerPost('/api/slicer/project/action', { action: 'split_parts', obj: selection[0].obj });
      renderSlicerTab(true);
    });
    bind('slRailSectionBtn', async () => { sl.sectionOpen = !sl.sectionOpen; await slicerSectionCall('state'); });
    bind('slEnterAssembleBtn', async () => { await slicerPost('/api/slicer/project/action', { action: 'assemble_set', view: true }); renderSlicerTab(true); });
    bind('slExitAssembleBtn', async () => { await slicerPost('/api/slicer/project/action', { action: 'assemble_set', view: false }); renderSlicerTab(true); });
    bind('slAssemblePartBtn', async () => { await slicerPost('/api/slicer/project/action', { action: 'assemble_set', part_mode: !st.assemblePartMode }); renderSlicerTab(true); });

    bind('slGizmoFoldBtn', () => { sl.gizmoFolded = !sl.gizmoFolded; renderSlicerTab(true); });
    bind('slGizmoDoneBtn', () => slicerGizmoCall('set', { name: '' }));

    const stGzCoords = document.getElementById('slStGizmoCoords');
    if (stGzCoords) stGzCoords.onchange = (e) => { sl.gizmoCoords = e.target.value; sl.gizmoDataKey = ''; renderSlicerTab(true); };
    const stUniform = document.getElementById('slStUniform');
    if (stUniform) stUniform.onchange = (e) => { sl.uniformScale = e.target.checked; };
    const stSingleSided = document.getElementById('slStSingleSided');
    if (stSingleSided) stSingleSided.onchange = async (e) => { sl.singleSidedScale = e.target.checked; await doVp({ action: 'single_sided', on: e.target.checked }); };
    document.querySelectorAll('.sl-st-gz-cmd').forEach(el => {
      el.onclick = () => slicerGizmoCall('input', { field: el.dataset.gzField, axis: 0, value: 0, coords: el.dataset.gzCoords || 'world', uniform: sl.uniformScale });
    });
    document.querySelectorAll('.sl-st-gz-inp').forEach(el => {
      const commit = () => {
        const v = Number(String(el.value).replace(',', '.'));
        const prev = Number(el.dataset.gzPrev);
        if (!Number.isFinite(v) || Math.abs(v - prev) <= 1e-6) return;
        const field = el.dataset.gzField;
        if (field === 'rotation' && Math.abs(v) <= 1e-6) return;
        slicerGizmoCall('input', { field, axis: Number(el.dataset.gzAxis), value: v, coords: el.dataset.gzCoords || 'world', uniform: sl.uniformScale });
      };
      el.addEventListener('keydown', e => { if (e.key === 'Enter') { e.preventDefault(); commit(); } });
      el.addEventListener('blur', commit);
    });
    const alignParentSel = document.getElementById('slAlignParentSel');
    if (alignParentSel) alignParentSel.onchange = (e) => {
      sl.gizmoData.alignParent = Number(e.target.value) > 0;
      slicerGizmoCall('align_state', { parent: sl.gizmoData.alignParent });
    };
    document.querySelectorAll('.sl-align-btn').forEach(el => {
      el.onclick = () => slicerGizmoCall('align_run', { type: Number(el.dataset.alignT), parent: el.dataset.alignP === '1' });
    });

    document.querySelectorAll('.sl-paint-set').forEach(el => {
      el.onclick = () => {
        const k = el.dataset.pk;
        const raw = el.dataset.pv;
        const val = (k === 'mode' || k === 'extruder') ? Number(raw) : raw;
        slicerGizmoCall('paint_set', { [k]: val });
      };
    });
    document.querySelectorAll('.sl-paint-range').forEach(el => {
      el.oninput = () => slicerGizmoCall('paint_set', { [el.dataset.pk]: Number(el.value) }, false);
      el.onchange = () => slicerGizmoCall('paint_set', { [el.dataset.pk]: Number(el.value) });
    });
    document.querySelectorAll('.sl-paint-cb').forEach(el => {
      el.onchange = () => slicerGizmoCall('paint_set', { [el.dataset.pk]: el.checked });
    });
    bind('slPaintGapFill', () => slicerGizmoCall('paint_gap_fill'));
    bind('slPaintEraseAll', () => slicerGizmoCall('paint_erase_all'));

    document.querySelectorAll('.sl-cut-mode').forEach(el => {
      el.onclick = () => slicerGizmoCall('cut_groove', { mode: Number(el.dataset.cm) });
    });
    const cutZInp = document.getElementById('slCutZ');
    if (cutZInp) cutZInp.onchange = () => { const v = Number(String(cutZInp.value).replace(',', '.')); if (Number.isFinite(v)) slicerGizmoCall('cut_set', { z: v }); };
    bind('slCutReset', () => slicerGizmoCall('cut_set', { reset: true }));
    const cutLineCb = document.getElementById('slCutLine');
    if (cutLineCb) cutLineCb.onchange = (e) => slicerGizmoCall('cut_set', { cut_line: e.target.checked });
    document.querySelectorAll('.sl-groove-num').forEach(el => {
      el.onchange = () => {
        const v = Number(String(el.value).replace(',', '.'));
        if (Number.isFinite(v)) slicerGizmoCall('cut_groove', { [el.dataset.gk]: el.dataset.int ? Math.round(v) : v });
      };
    });
    bind('slCutConnEdit', () => slicerGizmoCall('cut_connectors_edit', { edit: true }));
    bind('slConnConfirm', () => slicerGizmoCall('cut_connectors_edit', { edit: false }));
    bind('slConnCancel', () => slicerGizmoCall('cut_connectors_edit', { edit: false, cancel: true }));
    bind('slConnClear', () => slicerGizmoCall('cut_connectors_clear'));
    document.querySelectorAll('.sl-conn-p').forEach(el => {
      el.onclick = () => slicerGizmoCall('cut_connector_params', { [el.dataset.ck]: Number(el.dataset.cv) });
    });
    document.querySelectorAll('.sl-conn-sel').forEach(el => {
      el.onchange = () => slicerGizmoCall('cut_connector_params', { [el.dataset.ck]: Number(el.value) });
    });
    document.querySelectorAll('.sl-conn-num').forEach(el => {
      el.onchange = () => {
        const v = Number(String(el.value).replace(',', '.'));
        const scale = Number(el.dataset.scale || 1);
        if (Number.isFinite(v)) slicerGizmoCall('cut_connector_params', { [el.dataset.ck]: v * scale });
      };
    });
    document.querySelectorAll('.sl-cut-k').forEach(el => {
      el.onchange = () => {
        const k = el.dataset.ck;
        const on = el.checked;
        const ck = sl.cutKeep;
        ck[k] = on;
        if (k === 'keep_as_parts' && on) { ck.keep_upper = true; ck.keep_lower = true; ck.place_upper = false; ck.place_lower = false; ck.flip_upper = false; ck.flip_lower = false; }
        if (k === 'place_upper' && on) ck.flip_upper = false;
        if (k === 'flip_upper' && on) ck.place_upper = false;
        if (k === 'place_lower' && on) ck.flip_lower = false;
        if (k === 'flip_lower' && on) ck.place_lower = false;
        renderSlicerTab(true);
      };
    });
    bind('slCutPerform', () => slicerGizmoCall('cut_perform', sl.cutKeep));

    document.querySelectorAll('.sl-brim-rng').forEach(el => {
      el.oninput = () => slicerGizmoCall('brim_set', { [el.dataset.bk]: Number(el.value) }, false);
      el.onchange = () => slicerGizmoCall('brim_set', { [el.dataset.bk]: Number(el.value), ...(el.dataset.bk === 'radius' ? { final: true } : {}) });
    });
    document.querySelectorAll('.sl-brim-act').forEach(el => {
      el.onclick = () => slicerGizmoCall('brim_action', { what: el.dataset.ba });
    });
    bind('slBrimSetPainted', (e) => { e.preventDefault(); slicerGizmoCall('brim_set', { painted: true }); });

    document.querySelectorAll('.sl-bool-set').forEach(el => {
      el.onclick = () => slicerGizmoCall('boolean_set', { [el.dataset.bk]: el.dataset.bv === '1' ? true : el.dataset.bv });
    });
    const boolDelCb = document.getElementById('slBoolDelInput');
    if (boolDelCb) boolDelCb.onchange = (e) => slicerGizmoCall('boolean_set', { delete_input: e.target.checked });
    bind('slBoolApply', () => slicerGizmoCall('boolean_apply'));

    const textArea = document.getElementById('slTextContent');
    if (textArea) {
      textArea.oninput = () => {
        if (sl.textDebounce) clearTimeout(sl.textDebounce);
        sl.textDebounce = setTimeout(() => slicerGizmoCall('text_set', { text: textArea.value }, false), 320);
      };
    }
    const textStyleSel = document.getElementById('slTextStyleSel');
    if (textStyleSel) textStyleSel.onchange = (e) => slicerGizmoCall('text_style', { what: 'select', index: Number(e.target.value) });
    bind('slTextStyleSave', () => slicerGizmoCall('text_style', { what: 'save' }));
    bind('slTextStyleSaveAs', () => {
      const nm = prompt('Style name:', sl.gizmoData.text?.style_name || '');
      if (nm && nm.trim()) slicerGizmoCall('text_style', { what: 'save_as', name: nm.trim() });
    });
    bind('slTextStyleReset', () => slicerGizmoCall('text_style', { what: 'reset' }));
    bind('slTextFontBtn', () => openSlicerFontPicker(sl.gizmoData.text?.face || '', (face) => slicerGizmoCall('text_set', { face })));
    document.querySelectorAll('.sl-text-tog').forEach(el => {
      el.onclick = () => slicerGizmoCall('text_set', { [el.dataset.tk]: el.dataset.tv === '1' });
    });
    document.querySelectorAll('.sl-text-num').forEach(el => {
      el.onchange = () => { const v = Number(String(el.value).replace(',', '.')); if (Number.isFinite(v)) slicerGizmoCall('text_set', { [el.dataset.tk]: v }); };
    });
    document.querySelectorAll('.sl-text-cb').forEach(el => {
      el.onchange = () => slicerGizmoCall('text_set', { [el.dataset.tk]: el.checked });
    });
    document.querySelectorAll('.sl-text-type').forEach(el => {
      el.onclick = () => slicerGizmoCall('text_set', { type: el.dataset.tt });
    });

    const measAsm = document.getElementById('slMeasAsmMode');
    if (measAsm) measAsm.onchange = (e) => slicerGizmoCall('measure_command', { what: 'assembly_mode', mode: Number(e.target.value) });
    document.querySelectorAll('.sl-meas-cmd').forEach(el => {
      el.onclick = () => slicerGizmoCall('measure_command', { what: el.dataset.mc });
    });
    const measFlip = document.getElementById('slMeasFlip');
    if (measFlip) measFlip.onchange = () => slicerGizmoCall('measure_command', { what: 'flip' });
    const measPtSel = document.getElementById('slMeasPtSel');
    if (measPtSel) measPtSel.onchange = (e) => slicerGizmoCall('measure_command', { what: 'point_selection', on: e.target.checked });
    document.querySelectorAll('.sl-meas-xyz').forEach(el => {
      el.onchange = () => { const v = Number(String(el.value).replace(',', '.')); if (Number.isFinite(v)) slicerGizmoCall('measure_command', { what: 'distance', axis: Number(el.dataset.ma), value: v }); };
    });
    document.querySelectorAll('.sl-meas-copy').forEach(el => {
      el.onclick = () => { navigator.clipboard?.writeText(el.dataset.copy || '').catch(() => {}); toast('Measure', 'Copied', 'info'); };
    });

    document.querySelectorAll('input[name="slSimpMode"]').forEach(el => {
      el.onchange = () => slicerGizmoCall('simplify_set', { use_count: el.value === 'ratio' });
    });
    const simpLvl = document.getElementById('slSimpLvl');
    if (simpLvl) simpLvl.onchange = () => slicerGizmoCall('simplify_set', { reduction: Number(simpLvl.value) });
    const simpRatio = document.getElementById('slSimpRatio');
    if (simpRatio) simpRatio.onchange = () => slicerGizmoCall('simplify_set', { decimate_ratio: Number(simpRatio.value) });
    const simpWire = document.getElementById('slSimpWire');
    if (simpWire) simpWire.onchange = () => slicerGizmoCall('simplify_set', { wireframe: simpWire.checked });
    bind('slSimpApply', () => slicerGizmoCall('simplify_apply'));

    bind('slVlhAdapt', () => slicerGizmoCall('vlh_command', { what: 'adaptive', quality: Number(document.getElementById('slVlhQual')?.value ?? 0.5) }));
    const vlhQual = document.getElementById('slVlhQual');
    if (vlhQual) vlhQual.onchange = () => slicerGizmoCall('vlh_command', { what: 'set', quality: Number(vlhQual.value) });
    bind('slVlhSmooth', () => slicerGizmoCall('vlh_command', { what: 'smooth' }));
    const vlhRad = document.getElementById('slVlhRad');
    if (vlhRad) vlhRad.onchange = () => slicerGizmoCall('vlh_command', { what: 'set', radius: Number(vlhRad.value) });
    const vlhKeep = document.getElementById('slVlhKeepMin');
    if (vlhKeep) vlhKeep.onchange = () => slicerGizmoCall('vlh_command', { what: 'set', keep_min: vlhKeep.checked });
    const vlhAct = document.getElementById('slVlhAction');
    if (vlhAct) vlhAct.onchange = () => slicerGizmoCall('vlh_command', { what: 'set', touch_action: Number(vlhAct.value) });
    const vlhBand = document.getElementById('slVlhBand');
    if (vlhBand) vlhBand.onchange = () => slicerGizmoCall('vlh_command', { what: 'set', band_width: Number(vlhBand.value) });
    bind('slVlhReset', () => slicerGizmoCall('vlh_command', { what: 'reset' }));

    bind('slSecCloseBtn', () => { sl.sectionOpen = false; renderSlicerTab(true); });
    const secRng = document.getElementById('slSecRange');
    if (secRng) {
      secRng.oninput = () => slicerSectionCall('set', { ratio: Number(secRng.value) }, false);
      secRng.onchange = () => slicerSectionCall('set', { ratio: Number(secRng.value) });
    }
    bind('slSecAlignBtn', () => slicerSectionCall('align'));
    bind('slSecToggleBtn', () => slicerSectionCall('toggle'));
    bind('slSecResetBtn', () => slicerSectionCall('set', { ratio: 0 }));

    bind('slGhostClose', () => { sl.imexGhost = null; renderSlicerTab(true); });
    document.querySelectorAll('.sl-ghost-lane').forEach(el => {
      el.onclick = async () => {
        await slicerPost('/api/slicer/project/action', { action: 'imex_ghost_set', head: sl.imexGhost?.head ?? 0, slot: Number(el.dataset.lane) });
        sl.imexGhost = null;
        renderSlicerTab(true);
      };
    });

    renderSlicerOverlayDom();
    bind('slWizardBtn', () => openSlicerWizardModal());
    bind('slCreatePrinterModalBtn', () => openSlicerCreatePrinterModal());
    bind('slFilAddBtn', async () => { await slicerPost('/api/slicer/presets/filaments', { action: 'add' }); renderSlicerTab(true); });
    bind('slFilRemBtn', async () => { await slicerPost('/api/slicer/presets/filaments', { action: 'delete' }); renderSlicerTab(true); });
    bind('slOpenFullPrintBtn', async () => {
      sl.mode = 'full';
      sl.fullTab = 'process';
      try { localStorage.setItem('kc_slicer_mode', 'full'); } catch (_) {}
      await promoteFullOrcaToExpertIfNeeded(sl.fullConfig || sl.quickConfig || { mode: 0 });
      renderSlicerTab(true);
    });
    const quickPrinterSel = document.getElementById('slQuickPrinterSel');
    if (quickPrinterSel) {
      quickPrinterSel.onchange = async (e) => {
        await slicerPost('/api/slicer/presets/select', { type: 'printer', name: e.target.value });
        sl.presetLists = {};
        sl.fullConfigKey = '';
        renderSlicerTab(true);
      };
    }
    const quickProcSel = document.getElementById('slQuickProcessSel');
    if (quickProcSel) {
      quickProcSel.onchange = async (e) => {
        await slicerPost('/api/slicer/presets/select', { type: 'print', name: e.target.value });
        sl.fullConfigKey = '';
        renderSlicerTab(true);
      };
    }
    document.querySelectorAll('.sl-fil-sel').forEach(el => {
      el.onchange = async () => {
        await slicerPost('/api/slicer/presets/select', { type: 'filament', name: el.value, slot: Number(el.dataset.filSlot) });
        sl.fullConfigKey = '';
        renderSlicerTab(true);
      };
    });
    document.querySelectorAll('.sl-fil-color').forEach(el => {
      el.onchange = async () => {
        await slicerPost('/api/slicer/presets/color', { slot: Number(el.dataset.filSlot), color: el.value });
        renderSlicerTab(true);
      };
    });
    document.querySelectorAll('[data-q-layer]').forEach(el => {
      el.onclick = () => setSlicerOption('print', 'layer_height', el.dataset.qLayer);
    });
    document.querySelectorAll('[data-q-infill]').forEach(el => {
      el.onclick = () => setSlicerOption('print', 'sparse_infill_density', el.dataset.qInfill);
    });
    bind('slWallDec', () => { if (wallLoops > 1) setSlicerOption('print', 'wall_loops', String(wallLoops - 1)); });
    bind('slWallInc', () => { if (wallLoops < 12) setSlicerOption('print', 'wall_loops', String(wallLoops + 1)); });
    const supToggle = document.getElementById('slSupToggle');
    if (supToggle) supToggle.onchange = (e) => setSlicerOption('print', 'enable_support', e.target.checked ? '1' : '0');
    document.querySelectorAll('[data-q-suptype]').forEach(el => {
      el.onclick = () => setSlicerOption('print', 'support_type', el.dataset.qSuptype);
    });
    document.querySelectorAll('[data-q-brim]').forEach(el => {
      el.onclick = () => setSlicerOption('print', 'brim_type', el.dataset.qBrim);
    });

    // Full Orca Mode bindings
    const fullPrinterQuickSel = document.getElementById('slFullPrinterQuickSel');
    if (fullPrinterQuickSel) {
      fullPrinterQuickSel.onchange = async (e) => {
        await slicerPost('/api/slicer/presets/select', { type: 'printer', name: e.target.value });
        sl.presetLists = {};
        sl.fullConfigKey = '';
        sl.imexState = null;
        renderSlicerTab(true);
      };
    }
    const variantSel = document.getElementById('slVariantSel');
    if (variantSel) {
      variantSel.onchange = async (e) => {
        await slicerPost('/api/slicer/presets/select', { type: 'printer', name: e.target.value });
        sl.presetLists = {};
        sl.fullConfigKey = '';
        sl.imexState = null;
        renderSlicerTab(true);
      };
    }
    const bedTypeSel = document.getElementById('slBedTypeSel');
    if (bedTypeSel) {
      bedTypeSel.onchange = async (e) => {
        try {
          const r = await apiJson('/api/slicer/presets/bed-type', { method: 'POST', body: JSON.stringify({ value: Number(e.target.value) }) });
          sl.state = r;
          sl.fullConfigKey = '';
          renderSlicerTab(true);
        } catch (err) { toast(s.slicerTitle || 'OrcaSlicer', err.message, 'error'); }
      };
    }
    bind('slPurgeModeBtn', () => openSlicerPurgeModeModal());
    document.querySelectorAll('.sl-fil-edit').forEach(el => {
      el.onclick = async () => {
        const nm = el.dataset.filName;
        if (nm) {
          try { await slicerPost('/api/slicer/presets/select', { type: 'filament', name: nm }); } catch (_) {}
        }
        sl.mode = 'full';
        sl.fullTab = 'filament';
        sl.fullConfigKey = '';
        renderSlicerTab(true);
      };
    });
    document.querySelectorAll('.sl-fil-del-slot').forEach(el => {
      el.onclick = async () => {
        try {
          const r = await apiJson('/api/slicer/presets/mixed', { method: 'POST', body: JSON.stringify({ action: 'delete_slot', index: Number(el.dataset.filSlot) }) });
          sl.state = r;
          sl.fullConfigKey = '';
          renderSlicerTab(true);
        } catch (err) { toast(s.slicerTitle || 'OrcaSlicer', err.message, 'error'); }
      };
    });
    bind('slMixedAddBtn', async () => {
      try {
        const r = await apiJson('/api/slicer/presets/mixed', { method: 'POST', body: JSON.stringify({ action: 'add' }) });
        sl.state = r;
        renderSlicerTab(true);
      } catch (err) { toast(s.slicerTitle || 'OrcaSlicer', err.message, 'error'); }
    });
    bind('slMixedClearBtn', async () => {
      try {
        const r = await apiJson('/api/slicer/presets/mixed', { method: 'POST', body: JSON.stringify({ action: 'remove_all' }) });
        sl.state = r;
        renderSlicerTab(true);
      } catch (err) { toast(s.slicerTitle || 'OrcaSlicer', err.message, 'error'); }
    });

    document.querySelectorAll('[data-sl-subtab]').forEach(el => {
      el.onclick = () => {
        sl.fullTab = el.dataset.slSubtab;
        sl.fullConfigKey = '';
        renderSlicerTab(true);
      };
    });
    document.querySelectorAll('[data-sl-ext]').forEach(el => {
      el.onclick = () => {
        sl.extruderIdx = Number(el.dataset.slExt);
        renderSlicerTab(true);
      };
    });
    document.querySelectorAll('[data-sl-page]').forEach(el => {
      el.onclick = () => {
        const k = objTarget ? 'object' : ((sl.fullTab === 'objects' || sl.fullTab === 'process') ? 'print' : sl.fullTab);
        sl.fullPageIdx[k] = Number(el.dataset.slPage);
        renderSlicerTab(true);
      };
    });
    const searchEl = document.getElementById('slParamSearch');
    if (searchEl) {
      searchEl.oninput = (e) => {
        sl.search = e.target.value;
        renderSlicerTab(true);
        const again = document.getElementById('slParamSearch');
        if (again) {
          again.focus();
          again.setSelectionRange(again.value.length, again.value.length);
        }
      };
    }
    const fullPresetSel = document.getElementById('slFullPresetSel');
    if (fullPresetSel) {
      fullPresetSel.onchange = async (e) => {
        await slicerPost('/api/slicer/presets/select', { type: cfgType, name: e.target.value });
        if (cfgType === 'printer') sl.presetLists = {};
        else sl.presetLists[cfgType] = null;
        sl.fullConfigKey = '';
        sl.imexState = null;
        renderSlicerTab(true);
      };
    }
    bind('slSavePresetBtn', async () => {
      const name = prompt(s.slicerSavePresetPrompt || 'Preset name:', cfg?.preset || '');
      if (!name || !name.trim()) return;
      try {
        await slicerPost('/api/slicer/presets/save', { type: cfgType, name: name.trim(), toProject: false });
        sl.presetLists[cfgType] = null;
        sl.fullConfigKey = '';
        renderSlicerTab(true);
      } catch (e) { toast(s.slicerTitle || 'OrcaSlicer', e.message, 'error'); }
    });
    bind('slDelPresetBtn', async () => {
      if (!confirm(`${s.slicerDeletePreset || 'Delete'} "${cfg?.preset || ''}"?`)) return;
      try {
        await slicerPost('/api/slicer/presets/delete', { type: cfgType, name: cfg?.preset || '' });
        sl.presetLists[cfgType] = null;
        sl.fullConfigKey = '';
        renderSlicerTab(true);
      } catch (e) { toast(s.slicerTitle || 'OrcaSlicer', e.message, 'error'); }
    });
    bind('slDiscardPresetBtn', async () => {
      await slicerPost('/api/slicer/presets/discard', { type: cfgType });
      sl.fullConfigKey = '';
      sl.imexState = null;
      renderSlicerTab(true);
    });
    document.querySelectorAll('.sl-opt-reset').forEach(el => {
      el.onclick = () => resetSlicerOption(cfgType, el.dataset.resetKey, el.dataset.resetTo || 'saved', objTarget ? objTarget.obj : null, objTarget ? (objTarget.vol ?? -1) : -1, activeRange);
    });
    document.querySelectorAll('.sl-opt-override').forEach(el => {
      el.onchange = () => {
        const idx = Number(el.dataset.optIdx);
        const val = el.checked ? (el.dataset.ovDefault || '0') : 'nil';
        setSlicerOption(cfgType, el.dataset.optKey, val, idx >= 0 ? idx : null, objTarget ? objTarget.obj : null, objTarget ? (objTarget.vol ?? -1) : -1, activeRange);
      };
    });
    document.querySelectorAll('.sl-opt-bool').forEach(el => {
      el.onchange = () => {
        const idx = Number(el.dataset.optIdx);
        setSlicerOption(cfgType, el.dataset.optKey, el.checked ? '1' : '0', idx >= 0 ? idx : null, objTarget ? objTarget.obj : null, objTarget ? (objTarget.vol ?? -1) : -1, activeRange);
      };
    });
    document.querySelectorAll('.sl-opt-select').forEach(el => {
      el.onchange = () => {
        const idx = Number(el.dataset.optIdx);
        setSlicerOption(cfgType, el.dataset.optKey, el.value, idx >= 0 ? idx : null, objTarget ? objTarget.obj : null, objTarget ? (objTarget.vol ?? -1) : -1, activeRange);
      };
    });
    document.querySelectorAll('.sl-opt-open-sel').forEach(el => {
      el.onchange = () => {
        if (!el.value) return;
        const idx = Number(el.dataset.optIdx);
        setSlicerOption(cfgType, el.dataset.optKey, el.value, idx >= 0 ? idx : null, objTarget ? objTarget.obj : null, objTarget ? (objTarget.vol ?? -1) : -1, activeRange);
      };
    });
    document.querySelectorAll('.sl-opt-color').forEach(el => {
      el.onchange = () => {
        const idx = Number(el.dataset.optIdx);
        setSlicerOption(cfgType, el.dataset.optKey, el.value, idx >= 0 ? idx : null, objTarget ? objTarget.obj : null, objTarget ? (objTarget.vol ?? -1) : -1, activeRange);
      };
    });
    document.querySelectorAll('.sl-opt-input').forEach(el => {
      const commit = (fromBlur = false) => {
        if (fromBlur && el.value === el.defaultValue) return;
        const idx = Number(el.dataset.optIdx);
        const val = el.dataset.optVec === '1'
          ? el.value.split(',').map(x => x.trim()).filter(Boolean)
          : el.value;
        setSlicerOption(cfgType, el.dataset.optKey, val, idx >= 0 ? idx : null, objTarget ? objTarget.obj : null, objTarget ? (objTarget.vol ?? -1) : -1, activeRange);
      };
      el.addEventListener('keydown', e => { if (e.key === 'Enter') { e.preventDefault(); commit(false); } });
      el.addEventListener('blur', () => commit(true));
    });
    document.querySelectorAll('.sl-opt-code').forEach(el => {
      el.onclick = () => {
        const idx = Number(el.dataset.optIdx);
        openSlicerCodeModal(el.dataset.optLabel || el.dataset.optKey, el.dataset.optVal || '', (nextVal) => {
          setSlicerOption(cfgType, el.dataset.optKey, nextVal, idx >= 0 ? idx : null, objTarget ? objTarget.obj : null, objTarget ? (objTarget.vol ?? -1) : -1, activeRange);
        });
      };
    });
    document.querySelectorAll('.sl-plugin-add').forEach(el => {
      el.onclick = async () => {
        const key = el.dataset.pluginKey;
        try {
          const r = await apiJson('/api/slicer/plugins/pick', { method: 'POST', body: JSON.stringify({ key }) });
          if (r.value) {
            const cur = Array.isArray(cfg?.values?.[key]) ? cfg.values[key].filter(Boolean) : [];
            await setSlicerOption(cfgType, key, [...cur, r.value], null, objTarget ? objTarget.obj : null, objTarget ? (objTarget.vol ?? -1) : -1, activeRange);
          }
        } catch (err) { toast(s.slicerTitle || 'OrcaSlicer', err.message, 'error'); }
      };
    });
    document.querySelectorAll('.sl-plugin-rem').forEach(el => {
      el.onclick = () => {
        const key = el.dataset.pluginKey;
        const pIdx = Number(el.dataset.pluginIdx);
        const cur = Array.isArray(cfg?.values?.[key]) ? cfg.values[key].filter(Boolean) : [];
        cur.splice(pIdx, 1);
        setSlicerOption(cfgType, key, cur, null, objTarget ? objTarget.obj : null, objTarget ? (objTarget.vol ?? -1) : -1, activeRange);
      };
    });
    document.querySelectorAll('.sl-plugin-cfg').forEach(el => {
      el.onclick = () => {
        const idx = Number(el.dataset.optIdx);
        openSlicerPluginConfigModal(el.dataset.optKey, el.dataset.optVal || '[]', (nextVal) => {
          setSlicerOption(cfgType, el.dataset.optKey, nextVal, idx >= 0 ? idx : null, objTarget ? objTarget.obj : null, objTarget ? (objTarget.vol ?? -1) : -1, activeRange);
        });
      };
    });
    document.querySelectorAll('.sl-app-bool').forEach(el => {
      el.onchange = async () => {
        const appKey = el.dataset.appKey;
        sl.appConfigs[appKey] = el.checked;
        try {
          await apiJson('/api/slicer/app-config', { method: 'POST', body: JSON.stringify({ key: appKey, value: el.checked ? 'true' : 'false' }) });
        } catch (err) { toast(s.slicerTitle || 'OrcaSlicer', err.message, 'error'); }
      };
    });
    document.querySelectorAll('.sl-custom-btn').forEach(el => {
      el.onclick = () => {
        const ck = el.dataset.customKey;
        if (ck === 'printable_area') {
          openSlicerBedShapeModal(cfg, (pts) => setSlicerOption(cfgType, 'printable_area', pts));
        } else if (ck === 'compatible_printers' || ck === 'compatible_prints') {
          openSlicerCompatibleModal(ck, cfg, (vals) => setSlicerOption(cfgType, ck, vals));
        } else if (ck === 'filament_ramming_parameters') {
          openSlicerRammingModal(slicerValue(cfg, 'filament_ramming_parameters', 0), (val) => setSlicerOption(cfgType, 'filament_ramming_parameters', [val]));
        }
      };
    });
    const runImex = async (payload) => {
      try {
        const r = await apiJson('/api/slicer/custom/imex', { method: 'POST', body: JSON.stringify(payload) });
        sl.imexState = r;
        if (r.config) sl.fullConfig = r.config;
        if (r.state) sl.state = r.state;
        renderSlicerTab(true);
      } catch (err) { toast(s.slicerTitle || 'OrcaSlicer', err.message, 'error'); }
    };
    bind('slImexAddBtn', () => runImex({ what: 'add' }));
    document.querySelectorAll('.sl-imex-name').forEach(el => {
      el.onchange = async () => {
        const row = Number(el.dataset.imexRow);
        try {
          await apiJson('/api/slicer/custom/imex', { method: 'POST', body: JSON.stringify({ what: 'name', row, value: el.value }) });
        } catch (_) {}
        runImex({ what: 'name_commit', row });
      };
    });
    document.querySelectorAll('.sl-imex-tile').forEach(el => {
      el.onclick = () => runImex({ what: 'tile', row: Number(el.dataset.imexRow), tile: Number(el.dataset.imexTile) });
    });
    document.querySelectorAll('.sl-imex-gcode').forEach(el => {
      el.onchange = () => runImex({ what: 'gcode', row: Number(el.dataset.imexRow), value: el.value });
    });
    document.querySelectorAll('.sl-imex-rem').forEach(el => {
      el.onclick = () => runImex({ what: 'remove', row: Number(el.dataset.imexRow) });
    });
    document.querySelectorAll('.sl-imex-reset').forEach(el => {
      el.onclick = () => runImex({ what: 'reset', row: Number(el.dataset.imexRow) });
    });

    // Objects & View options bindings
    document.querySelectorAll('[data-sl-plate]').forEach(el => {
      el.onclick = async () => {
        await slicerPost('/api/slicer/project/action', { action: 'plate_select', plate: Number(el.dataset.slPlate) });
        renderSlicerTab(true);
      };
    });
    bind('slPlateAdd', async () => { await slicerPost('/api/slicer/project/action', { action: 'plate_add' }); renderSlicerTab(true); });
    bind('slPlateDup', async () => { await slicerPost('/api/slicer/project/action', { action: 'plate_duplicate' }); renderSlicerTab(true); });
    bind('slPlateDel', async () => { await slicerPost('/api/slicer/project/action', { action: 'plate_delete', plate: curPlate }); renderSlicerTab(true); });
    bind('slSelAll', async () => { await slicerPost('/api/slicer/project/action', { action: 'select_all' }); renderSlicerTab(true); });
    bind('slSelNone', async () => { await slicerPost('/api/slicer/project/action', { action: 'deselect' }); sl.selectedObj = null; sl.objectLayerMode = false; sl.selectedRange = null; renderSlicerTab(true); });
    bind('slInstAdd', async () => { await slicerPost('/api/slicer/project/action', { action: 'add_instance' }); renderSlicerTab(true); });
    bind('slInstRem', async () => { await slicerPost('/api/slicer/project/action', { action: 'remove_instance' }); renderSlicerTab(true); });
    bind('slObjMenuBtn', () => openSlicerObjectMenuModal());
    bind('slSelDel', async () => { await slicerPost('/api/slicer/project/action', { action: 'delete_selected' }); sl.selectedObj = null; sl.objectLayerMode = false; sl.selectedRange = null; renderSlicerTab(true); });
    document.querySelectorAll('.slicer-filament-row[data-sl-obj]:not(.sl-vol-row):not(.sl-ranges-root):not(.sl-range-pick)').forEach(el => {
      el.onclick = async (e) => {
        if (e.target.closest('button, select, input')) return;
        const idx = Number(el.dataset.slObj);
        sl.selectedObj = { obj: idx, vol: -1 };
        sl.objectLayerMode = false;
        sl.selectedRange = null;
        sl.fullConfigKey = '';
        sl.gizmoInfoKey = '';
        await slicerPost('/api/slicer/project/action', { action: 'select_object', obj: idx });
        renderSlicerTab(true);
      };
    });
    document.querySelectorAll('.sl-obj-exp').forEach(el => {
      el.onclick = (e) => {
        e.stopPropagation();
        const idx = Number(el.dataset.slObj);
        sl.expandedObjs[idx] = sl.expandedObjs[idx] === false;
        renderSlicerTab(true);
      };
    });
    document.querySelectorAll('.sl-obj-printable').forEach(el => {
      el.onclick = (e) => e.stopPropagation();
      el.onchange = async () => {
        const idx = Number(el.dataset.slObj);
        await slicerPost('/api/slicer/project/action', { action: 'select_object', obj: idx });
        await slicerRunObjectMenu('printable');
      };
    });
    document.querySelectorAll('.sl-obj-ext').forEach(el => {
      el.onclick = (e) => e.stopPropagation();
      el.onchange = async () => {
        const idx = Number(el.dataset.slObj);
        await slicerPost('/api/slicer/project/action', { action: 'select_object', obj: idx });
        await slicerRunObjectMenu(`filament:${el.value}`);
      };
    });
    document.querySelectorAll('.sl-obj-layers').forEach(el => {
      el.onclick = async (e) => {
        e.stopPropagation();
        const idx = Number(el.dataset.slObj);
        const turnOn = !(sl.objectLayerMode && objTarget?.obj === idx);
        sl.selectedObj = { obj: idx, vol: -1 };
        sl.selectedRange = null;
        sl.objectLayerMode = turnOn;
        sl.layersObjKey = '';
        await slicerPost('/api/slicer/project/action', { action: 'select_object', obj: idx });
        if (turnOn) {
          await slicerRunObjectMenu('layers');
        } else {
          renderSlicerTab(true);
        }
      };
    });
    document.querySelectorAll('.sl-obj-rename').forEach(el => {
      el.onclick = async (e) => {
        e.stopPropagation();
        const idx = Number(el.dataset.slObj);
        const nextName = prompt(s.newPathLabel || 'New name:', objects[idx]?.name || '');
        if (nextName && nextName.trim()) {
          await slicerPost('/api/slicer/gizmo', { action: 'rename', obj: idx, vol: -1, name: nextName.trim() });
          sl.fullConfigKey = '';
          renderSlicerTab(true);
        }
      };
    });
    document.querySelectorAll('.sl-vol-row').forEach(el => {
      el.onclick = async (e) => {
        if (e.target.closest('select, button, input')) return;
        const idx = Number(el.dataset.slObj);
        const vi = Number(el.dataset.slVol);
        sl.selectedObj = { obj: idx, vol: vi };
        sl.objectLayerMode = false;
        sl.selectedRange = null;
        sl.fullConfigKey = '';
        sl.gizmoInfoKey = '';
        await slicerPost('/api/slicer/project/action', { action: 'select_object', obj: idx, vol: vi });
        renderSlicerTab(true);
      };
    });
    document.querySelectorAll('.sl-vol-ext').forEach(el => {
      el.onclick = (e) => e.stopPropagation();
      el.onchange = async () => {
        const idx = Number(el.dataset.slObj);
        const vi = Number(el.dataset.slVol);
        await slicerPost('/api/slicer/project/action', { action: 'select_object', obj: idx, vol: vi });
        await slicerRunObjectMenu(`filament:${el.value}`);
      };
    });
    document.querySelectorAll('.sl-ranges-root').forEach(el => {
      el.onclick = async () => {
        const idx = Number(el.dataset.slObj);
        sl.selectedObj = { obj: idx, vol: -1 };
        sl.objectLayerMode = true;
        sl.selectedRange = null;
        sl.layersObjKey = '';
        await slicerPost('/api/slicer/project/action', { action: 'select_object', obj: idx });
        renderSlicerTab(true);
      };
    });
    document.querySelectorAll('.sl-range-pick').forEach(el => {
      el.onclick = async () => {
        const idx = Number(el.dataset.slObj);
        sl.selectedObj = { obj: idx, vol: -1 };
        sl.objectLayerMode = false;
        sl.selectedRange = [Number(el.dataset.rMin), Number(el.dataset.rMax)];
        sl.fullConfigKey = '';
        await slicerPost('/api/slicer/project/action', { action: 'select_object', obj: idx });
        renderSlicerTab(true);
      };
    });
    document.querySelectorAll('[data-gz-tab]').forEach(el => {
      el.onclick = () => {
        sl.gizmoTab = el.dataset.gzTab;
        sl.gizmoInfoKey = '';
        renderSlicerTab(true);
      };
    });
    const gizmoCoordsSel = document.getElementById('slGizmoCoords');
    if (gizmoCoordsSel) {
      gizmoCoordsSel.onchange = (e) => {
        sl.gizmoCoords = e.target.value;
        sl.gizmoInfoKey = '';
        renderSlicerTab(true);
      };
    }
    const gizmoUniformCb = document.getElementById('slGizmoUniform');
    if (gizmoUniformCb) {
      gizmoUniformCb.onchange = (e) => { sl.uniformScale = e.target.checked; };
    }
    const sendGizmoInput = async (field, axis = 0, value = 0, coordsOverride = null) => {
      try {
        const single = !!sl.gizmoInfo?.single;
        const coords = coordsOverride || ((sl.gizmoTab === 'rotate' || !single) ? 'world' : sl.gizmoCoords);
        const r = await apiJson('/api/slicer/gizmo', {
          method: 'POST',
          body: JSON.stringify({ action: 'input', field, axis, value, coords, uniform: sl.uniformScale })
        });
        if (r.state) sl.state = r.state;
        sl.gizmoInfoKey = '';
        sl.gizmoDataKey = '';
        renderSlicerTab(true);
      } catch (err) { toast(s.slicerTitle || 'OrcaSlicer', err.message, 'error'); }
    };
    bind('slGizmoDrop', () => sendGizmoInput('drop', 0, 0));
    bind('slGizmoResetRot', () => sendGizmoInput('reset_rotation', 0, 0, 'world'));
    bind('slGizmoResetScale', () => sendGizmoInput('reset_scale', 0, 0));
    document.querySelectorAll('.sl-gizmo-inp').forEach(el => {
      const commit = () => {
        const val = Number(String(el.value).replace(',', '.'));
        const prev = Number(el.dataset.gzPrev);
        if (!Number.isFinite(val) || Math.abs(val - prev) <= 1e-6) return;
        const field = el.dataset.gzField;
        if (field === 'rotation' && Math.abs(val) <= 1e-6) return;
        sendGizmoInput(field, Number(el.dataset.gzAxis), val);
      };
      el.addEventListener('keydown', e => { if (e.key === 'Enter') { e.preventDefault(); commit(); } });
      el.addEventListener('blur', commit);
    });
    bind('slLayerModeClose', () => {
      sl.objectLayerMode = false;
      renderSlicerTab(true);
    });
    const runLayerAct = async (action, idx, extra = {}) => {
      if (!objTarget) return;
      const rg = (sl.layersState?.ranges || [])[idx];
      if (!rg) return;
      try {
        const r = await apiJson('/api/slicer/objects/layers', {
          method: 'POST',
          body: JSON.stringify({ action, obj: objTarget.obj, range: [rg.min, rg.max], ...extra })
        });
        if (r.layers) sl.layersState = r.layers;
        if (r.state) sl.state = r.state;
        if (r.notice) toast(s.slicerHeightRanges || 'Height Ranges', r.notice, 'info');
        sl.layersObjKey = '';
        renderSlicerTab(true);
      } catch (err) { toast(s.slicerHeightRanges || 'Height Ranges', err.message, 'error'); }
    };
    document.querySelectorAll('.sl-layer-inp').forEach(el => {
      el.onchange = () => {
        const val = Number(String(el.value).replace(',', '.'));
        if (!Number.isFinite(val)) return;
        runLayerAct('edit', Number(el.dataset.lIdx), { [el.dataset.lField]: val });
      };
    });
    document.querySelectorAll('.sl-layer-add').forEach(el => {
      el.onclick = () => runLayerAct('add_after', Number(el.dataset.lIdx));
    });
    document.querySelectorAll('.sl-layer-del').forEach(el => {
      el.onclick = () => runLayerAct('delete', Number(el.dataset.lIdx));
    });
    document.querySelectorAll('.sl-view-opt').forEach(el => {
      el.onchange = async () => {
        await slicerPost('/api/slicer/project/action', { action: 'view_set', key: el.dataset.viewKey, on: el.checked });
        renderSlicerTab(true);
      };
    });

    // Bottom Action Bar bindings
    bind('slSliceBtn', async () => {
      if (st.canExport && !st.previewShown) {
        await doVp({ action: 'preview_toggle', shown: true });
        return;
      }
      try {
        await slicerPost('/api/slicer/slice', { plate: curPlate, printAfter: false });
        renderSlicerTab(true);
      } catch (e) { toast(s.slicerTitle || 'OrcaSlicer', e.message, 'error'); }
    });
    bind('slSlicePrintBtn', async () => {
      try {
        if (st.canExport) {
          const res = await apiJson('/api/slicer/upload-klipper', { method: 'POST', body: JSON.stringify({ plate: curPlate, startPrint: true }) });
          if (res?.status === 'picker_required' && res.picker) {
            openPreflightPickerModal(res);
          } else {
            toast(s.slicerTitle || 'OrcaSlicer', res.filename || 'OK', 'success');
          }
        } else {
          await slicerPost('/api/slicer/slice', { plate: curPlate, printAfter: true });
          renderSlicerTab(true);
        }
      } catch (e) { toast(s.slicerTitle || 'OrcaSlicer', e.message, 'error'); }
    });
    bind('slUploadKlipperBtn', async () => {
      try {
        const res = await apiJson('/api/slicer/upload-klipper', { method: 'POST', body: JSON.stringify({ plate: curPlate, startPrint: false }) });
        if (res?.status === 'picker_required' && res.picker) {
          openPreflightPickerModal(res);
        } else {
          toast(s.slicerTitle || 'OrcaSlicer', res.filename || 'OK', 'success');
        }
      } catch (e) { toast(s.slicerTitle || 'OrcaSlicer', e.message, 'error'); }
    });
    bind('slCancelSliceBtn', async () => {
      await slicerPost('/api/slicer/slice/cancel');
      renderSlicerTab(true);
    });
    bind('slExportGcodeBtn', () => {
      window.open(`/api/slicer/export/gcode?plate=${curPlate}`, '_blank');
    });
    bind('slExport3mfBtn', () => {
      window.open('/api/slicer/export/3mf', '_blank');
    });

    if (!sl.vpBlobUrl || sl.vpLastVer !== (st.viewportVersion || 0)) {
      scheduleViewportFrame(10);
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
      case 'control': renderControlTab(); break;
      case 'console': renderConsoleTab(fullRebuild); break;
      case 'heads': renderHeadsTab(); break;
      case 'history': loadHistory(); break;
      case 'slicer': renderSlicerTab(fullRebuild); break;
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
    renderChrome();
    renderActiveTab(true);
  };

  document.getElementById('btnFleet').onclick = openFleetModal;
  document.getElementById('btnEstop').onclick = () => {
    if (confirm(S().confirmEstop || 'EMERGENCY STOP?')) {
      sendCmd('estop');
    }
  };

  function openPreflightPickerModal(payload) {
    const s = S();
    const picker = payload?.picker;
    const sessionId = payload?.sessionId;
    const startPrint = !!payload?.startPrint;
    if (!picker || !sessionId) return;

    const targets = picker.targets || [];
    const targetById = new Map(targets.map(t => [String(t.id), t]));
    const filaments = picker.filaments || [];
    const plans = picker.plans || [];
    let selectedPlan = picker.defaultPlan || (picker.mode === 'head' ? 'loadout' : 'slicer');
    const assignment = {};
    filaments.forEach(f => {
      const k = String(f.t);
      if (picker.defaults && picker.defaults[k] !== undefined) {
        assignment[k] = String(picker.defaults[k]);
      }
    });

    let confirmed = false;
    appState.preflightCancelCb = () => {
      if (!confirmed) {
        apiJson('/api/slicer/preflight/cancel', {
          method: 'POST',
          body: JSON.stringify({ sessionId })
        }).catch(() => {});
      }
    };

    const formatTargetOption = (t) => {
      const src = (t.ace != null && t.slot != null)
        ? `ACE #${t.ace + 1} #${t.slot + 1}`
        : `Feeder T${(t.head || 0) + 1}`;
      const noz = t.nozzle != null ? ` (${t.nozzle}mm)` : '';
      const star = t.loaded ? ' ★' : '';
      const nm = t.name ? ` — ${t.name}` : '';
      return `${src}${noz} • ${t.material || '?'} ${t.color || ''}${nm}${star}`;
    };

    const renderPicker = () => {
      const counts = new Map();
      Object.values(assignment).forEach(tid => {
        if (tid) counts.set(tid, (counts.get(tid) || 0) + 1);
      });
      const missingCount = filaments.filter(f => !assignment[String(f.t)]).length;

      openModal(`
        <div class="card-header">
          <div>
            <h3 class="card-title">${esc(s.preflightTitle || 'multiACE Preflight — Přiřazení cívek')}</h3>
            <div class="subtext">${esc(picker.filename || '')} • <span class="badge">${esc(picker.mode === 'head' ? (s.preflightModeHead || 'Režim hlav (T0..T3)') : (s.preflightModeMulti || 'Režim multi (ACE sloty)'))}</span></div>
          </div>
          <button class="btn btn-sm" id="pfClose">✕</button>
        </div>
        <div class="col-stack">
          ${picker.reason ? `<div class="preflight-warn-banner"><strong>${esc(s.preflightWarningLabel || 'Upozornění')}:</strong> ${esc(picker.reason)}</div>` : ''}
          ${plans.length > 0 ? `
            <div class="row" style="flex-wrap:wrap;gap:6px;align-items:center">
              <span class="subtext" style="font-weight:600">${esc(s.preflightPlanLabel || 'Strategie plánu')}:</span>
              ${plans.map(pl => `
                <button type="button" class="chip ${selectedPlan === pl.id ? 'active' : ''}" data-pf-plan="${esc(pl.id)}">${esc(pl.label || pl.id)}</button>
              `).join('')}
            </div>
          ` : ''}
          <div class="col-stack">
            ${filaments.map(f => {
              const k = String(f.t);
              const chosenId = assignment[k] || '';
              const chosenTarget = targetById.get(chosenId);
              const dup = chosenId && (counts.get(chosenId) || 0) > 1;
              const matWarn = chosenTarget && f.material && chosenTarget.material &&
                f.material.toUpperCase() !== chosenTarget.material.toUpperCase();
              const nozWarn = chosenTarget && f.nozzle != null && chosenTarget.nozzle != null &&
                Math.abs(Number(f.nozzle) - Number(chosenTarget.nozzle)) > 1e-4;
              const warnMsgs = [];
              if (dup) warnMsgs.push(s.preflightDuplicateWarn || 'Stejná cívka je přiřazena více filamentům.');
              if (matWarn) warnMsgs.push(`${s.preflightMatMismatch || 'Neshoda materiálu'}: ${f.material} ≠ ${chosenTarget.material}`);
              if (nozWarn) warnMsgs.push(`${s.preflightNozzleMismatch || 'Neshoda průměru trysky'}: ${f.nozzle}mm ≠ ${chosenTarget.nozzle}mm`);

              return `
                <div class="preflight-row">
                  <div class="row" style="gap:8px;min-width:180px">
                    <span class="spool-dot-sm" style="background:${esc(f.hex || '#64748b')}"></span>
                    <div>
                      <div style="font-weight:700;font-size:13px">T${f.t + 1} • ${esc(f.material || '?')} ${esc(f.hex || '')}</div>
                      <div class="subtext">${[f.name, f.nozzle != null ? `${f.nozzle}mm` : ''].filter(Boolean).join(' • ')}</div>
                    </div>
                  </div>
                  <div class="col-stack" style="flex:1;min-width:240px;gap:4px">
                    <div class="row" style="gap:8px">
                      <span class="spool-dot-sm" style="background:${esc(chosenTarget?.color || '#334155')}"></span>
                      <select class="select" data-pf-select="${esc(k)}" style="flex:1">
                        <option value="">— ${esc(s.preflightNoMatch || 'Nevybráno / není k dispozici')} —</option>
                        ${targets.map(t => `<option value="${esc(String(t.id))}" ${chosenId === String(t.id) ? 'selected' : ''}>${esc(formatTargetOption(t))}</option>`).join('')}
                      </select>
                    </div>
                    ${warnMsgs.length ? `<div class="subtext" style="color:var(--warning);font-weight:600">⚠ ${esc(warnMsgs.join(' • '))}</div>` : ''}
                  </div>
                </div>
              `;
            }).join('')}
          </div>
          <div class="row-between" style="margin-top:6px">
            <span class="subtext">★ = ${esc(s.preflightLoadedStar || 'zavedeno v hlavě')}</span>
            <div class="row" style="gap:8px">
              <button type="button" class="btn" id="pfCancel">${esc(s.cancel || 'Zrušit')}</button>
              <button type="button" class="btn btn-primary" id="pfConfirm" ${missingCount > 0 ? 'disabled' : ''}>
                ${esc(startPrint ? (s.preflightConfirmPrint || 'Použít mapování a tisknout') : (s.preflightConfirmUpload || 'Použít mapování a nahrát'))}
              </button>
            </div>
          </div>
        </div>
      `, true);

      document.getElementById('pfClose').onclick = () => closeModal();
      document.getElementById('pfCancel').onclick = () => closeModal();
      document.querySelectorAll('[data-pf-plan]').forEach(btn => {
        btn.onclick = () => {
          const pid = btn.dataset.pfPlan;
          const found = plans.find(p => p.id === pid);
          if (found) {
            selectedPlan = pid;
            Object.entries(found.mapping || {}).forEach(([k, v]) => {
              assignment[String(k)] = String(v);
            });
            renderPicker();
          }
        };
      });
      document.querySelectorAll('[data-pf-select]').forEach(sel => {
        sel.onchange = () => {
          assignment[String(sel.dataset.pfSelect)] = String(sel.value || '');
          renderPicker();
        };
      });
      document.getElementById('pfConfirm').onclick = async () => {
        const confirmBtn = document.getElementById('pfConfirm');
        if (confirmBtn) confirmBtn.disabled = true;
        try {
          const res = await apiJson('/api/slicer/preflight/confirm', {
            method: 'POST',
            body: JSON.stringify({ sessionId, assignment, plan: selectedPlan })
          });
          confirmed = true;
          appState.preflightCancelCb = null;
          closeModal();
          toast(s.slicerTitle || 'OrcaSlicer', res.filename || 'OK', 'success');
        } catch (err) {
          toast('multiACE Preflight', err.message, 'error');
          if (confirmBtn) confirmBtn.disabled = false;
        }
      };
    };

    renderPicker();
  }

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
        if (msg.type === 'slicer_preflight' && msg.picker && msg.sessionId) {
          openPreflightPickerModal(msg);
          return;
        }
        if (msg.type === 'slicer' && msg.state) {
          const prevSig = appState.slicer.renderSig;
          const prevVer = appState.slicer.vpLastVer;
          const prevCloudSig = JSON.stringify(appState.slicer.state?.cloud || {});
          appState.slicer.state = msg.state;
          if (JSON.stringify(msg.state.cloud || {}) !== prevCloudSig) {
            appState.slicer.presetLists = {};
            appState.slicer.fullConfigKey = '';
          }
          if (msg.state.overlay) {
            appState.slicer.overlay = msg.state.overlay;
          }
          if (Array.isArray(msg.state.asks) && msg.state.asks.length > 0) {
            handleSlicerAsk(msg.state.asks);
          }
          if (appState.tab === 'slicer') {
            if (msg.state.viewportVersion && msg.state.viewportVersion !== prevVer) {
              scheduleViewportFrame(15);
            }
            renderSlicerOverlayDom();
            if (msg.state.slicing) {
              const pct = Math.max(0, Math.min(100, msg.state.sliceEvent?.percent || 0));
              const txt = msg.state.sliceEvent?.text || (S().slicerSlicing || 'Slicing...');
              const t1 = document.getElementById('slStageProgText');
              const p1 = document.getElementById('slStageProgPct');
              const b1 = document.getElementById('slStageProgBar');
              const t2 = document.getElementById('slBarProgText');
              const b2 = document.getElementById('slBarProgBar');
              if (t1) t1.textContent = txt;
              if (p1) p1.textContent = `${pct}%`;
              if (b1) b1.style.width = `${pct}%`;
              if (t2) t2.textContent = txt;
              if (b2) b2.style.width = `${pct}%`;
            }
            const nextSig = slicerViewSig(msg.state);
            if (nextSig !== prevSig && !document.activeElement?.matches('#mainContent input, #mainContent select, #mainContent textarea')) {
              renderSlicerTab(false);
            }
          }
          return;
        }
        if (msg.type === 'state') {
          const prevFw = appState.printer.hasExtendedFw;
          const prevProfId = appState.activeProfile?.id;
          const prevConnMode = appState.activeProfile?.connection_mode || (appState.activeProfile?.use_remote ? 'cf' : 'lan');
          const prevPrinterSlicerSig = slicerPrinterSummarySig();
          const prevQueueSig = `${appState.printer.jobQueueState}|${(appState.printer.jobQueue || []).map(j => j.jobId).join(',')}`;
          const prevCtrlSig = `${appState.printer.hasBedMesh}|${appState.printer.bedMesh?.activeProfile}|${(appState.printer.bedMesh?.profiles || []).join(',')}|${(appState.printer.bedMesh?.probedMatrix || []).length}|${appState.printer.hasProbe}|${appState.printer.hasInputShaper}|${appState.printer.shaperFreqX}|${appState.printer.shaperFreqY}|${(appState.printer.moonrakerPowerDevices || []).map(d => `${d.device}:${d.isOn}`).join(',')}|${appState.printer.printState}`;
          appState.printer = msg.printer;
          appState.power = msg.power;
          if (msg.dryer) {
            appState.dryer = msg.dryer;
            refreshOpenSpacePiDryerModal();
          }
          appState.autoPowerOff = !!msg.autoPowerOff;
          if (appState.activeProfile && msg.activeProfileId === appState.activeProfile.id) {
            appState.activeProfile.use_remote = !!msg.useRemote;
            if (msg.connectionMode) appState.activeProfile.connection_mode = msg.connectionMode;
            const matchProf = (appState.config.profiles || []).find(pr => pr.id === msg.activeProfileId);
            if (matchProf) {
              matchProf.use_remote = !!msg.useRemote;
              if (msg.connectionMode) matchProf.connection_mode = msg.connectionMode;
            }
          }
          const nextConnMode = appState.activeProfile?.connection_mode || (appState.activeProfile?.use_remote ? 'cf' : 'lan');
          notifyPluginListeners();
          renderChrome();
          if (appState.tab === 'printer') renderPrinterTab(false);
          else if (appState.tab === 'console') renderConsoleTab(false);
          else if (appState.tab === 'heads' && !document.activeElement?.matches('input,select')) renderHeadsTab();
          else if (appState.tab === 'files') {
            const nextQueueSig = `${msg.printer.jobQueueState}|${(msg.printer.jobQueue || []).map(j => j.jobId).join(',')}`;
            if (nextQueueSig !== prevQueueSig || prevConnMode !== nextConnMode) {
              renderFilesTab(document.activeElement?.id === 'inpFileSearch');
            }
          }
          else if (appState.tab === 'history' && prevConnMode !== nextConnMode) {
            loadHistory();
          }
          else if (appState.tab === 'control' && !document.activeElement?.matches('input,select')) {
            const nextCtrlSig = `${msg.printer.hasBedMesh}|${msg.printer.bedMesh?.activeProfile}|${(msg.printer.bedMesh?.profiles || []).join(',')}|${(msg.printer.bedMesh?.probedMatrix || []).length}|${msg.printer.hasProbe}|${msg.printer.hasInputShaper}|${msg.printer.shaperFreqX}|${msg.printer.shaperFreqY}|${(msg.printer.moonrakerPowerDevices || []).map(d => `${d.device}:${d.isOn}`).join(',')}|${msg.printer.printState}|${(msg.printer.fans || []).length}|${(msg.printer.lights || []).length}|${!!msg.printer.hasFirmwareRetraction}`;
            if (nextCtrlSig !== prevCtrlSig) {
              renderControlTab();
            } else {
              const coordLine = document.getElementById('ctrlCoordLine');
              if (coordLine && msg.printer) {
                const p = msg.printer;
                coordLine.textContent = `Homed: ${p.homedAxes ? p.homedAxes.toUpperCase() : '—'} • X:${p.toolheadX?.toFixed(1) ?? '—'} Y:${p.toolheadY?.toFixed(1) ?? '—'} Z:${p.toolheadZ?.toFixed(2) ?? '—'}`;
                const zEl = document.getElementById('ctrlZOffsetReadout');
                if (zEl) zEl.innerHTML = `Z-Offset: <strong>${(Number(p.zOffset) || 0) >= 0 ? '+' : ''}${(Number(p.zOffset) || 0).toFixed(3)} mm</strong>`;
                const spVal = document.getElementById('ctrlSpeedVal');
                if (spVal) spVal.textContent = `${Number(p.speedFactor) || 100}%`;
                const flVal = document.getElementById('ctrlFlowVal');
                if (flVal) flVal.textContent = `${Number(p.extrudeFactor) || 100}%`;
                drawBedMeshCanvas(p.bedMesh);
              }
            }
          }
          else if (appState.tab === 'slicer' && !document.activeElement?.matches('#mainContent input, #mainContent select, #mainContent textarea')) {
            if (prevProfId !== msg.activeProfileId) {
              renderSlicerTab(true);
            } else if (prevPrinterSlicerSig !== slicerPrinterSummarySig()) {
              renderSlicerTab(false);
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

  let _shiftHeld = false;
  window.addEventListener('keydown', (e) => {
    if (e.key === 'Shift' && !_shiftHeld) {
      _shiftHeld = true;
      if (appState.tab === 'slicer' && !appState.slicer.state?.previewShown) {
        apiJson('/api/slicer/viewport/action', { method: 'POST', body: JSON.stringify({ action: 'shift', down: true }) }).catch(() => {});
      }
    }
  });
  window.addEventListener('keyup', (e) => {
    if (e.key === 'Shift' && _shiftHeld) {
      _shiftHeld = false;
      if (appState.tab === 'slicer' && !appState.slicer.state?.previewShown) {
        apiJson('/api/slicer/viewport/action', { method: 'POST', body: JSON.stringify({ action: 'shift', down: false }) }).catch(() => {});
      }
    }
  });
  window.addEventListener('blur', () => {
    if (_shiftHeld) {
      _shiftHeld = false;
      if (appState.tab === 'slicer' && !appState.slicer.state?.previewShown) {
        apiJson('/api/slicer/viewport/action', { method: 'POST', body: JSON.stringify({ action: 'shift', down: false }) }).catch(() => {});
      }
    }
  });
  document.addEventListener('click', (e) => {
    if (appState.tab === 'slicer' && appState.slicer.openMenu && !e.target?.closest?.('.slicer-menu-wrap')) {
      appState.slicer.openMenu = '';
      renderSlicerTab(true);
    }
  });

  window.addEventListener('beforeunload', () => stopCameraMedia(true));

  let _dryerModalEl = null;
  function formatDryerRemainWeb(sec) {
    const s = Math.max(0, Math.floor(Number(sec) || 0));
    if (s <= 0) return '';
    const h = Math.floor(s / 3600);
    const m = Math.floor((s % 3600) / 60);
    return h > 0 ? `${h}h ${m}m` : `${m}m`;
  }
  function refreshOpenSpacePiDryerModal() {
    if (!_dryerModalEl) return;
    const d = appState.dryer || {};
    (d.zones || []).forEach(z => {
      const st = _dryerModalEl.querySelector(`[data-dry-live="${esc(z.zoneCode || z.name)}"]`);
      if (!st) return;
      const rh = z.rhPct != null ? `RH ${Number(z.rhPct).toFixed(1)}%` : '';
      const rem = formatDryerRemainWeb(z.remainingSec);
      const bits = [
        `${(Number(z.tempC) || 0).toFixed(1)}°C`,
        rh,
        !d.online || !z.online ? 'OFFLINE' : (z.hasFault ? (z.faultStr || 'FAULT') : (z.standby ? 'STANDBY' : (z.phase || 'IDLE'))),
        z.ptc ? 'PTC ON' : '',
        z.fan ? 'Fan ON' : '',
        rem
      ].filter(Boolean).join(' • ');
      st.textContent = bits;
    });
  }
  function openSpacePiDryerModal() {
    const d = appState.dryer || {};
    if (!d.configured || !Array.isArray(d.zones) || d.zones.length === 0) return;
    if (_dryerModalEl) { _dryerModalEl.remove(); _dryerModalEl = null; }
    const overlay = document.createElement('div');
    overlay.style.cssText = 'position:fixed;inset:0;z-index:9999;background:rgba(0,0,0,.6);display:flex;align-items:center;justify-content:center;padding:16px';
    const maxT = Number(d.maxTempC || 70);
    const srcLbl = d.source === 'KLIPPER' ? 'Klipper / Moonraker' : (`HTTP • ${d.endpointLabel || ''}`);
    const presets = Array.isArray(d.presets) && d.presets.length ? d.presets : [];
    overlay.innerHTML = `
      <div class="card col-stack" style="width:100%;max-width:560px;max-height:90vh;overflow:auto;padding:16px">
        <div class="row-between">
          <div>
            <h3 class="card-title" style="margin:0">Filament Dryer</h3>
            <div class="subtext">${esc(srcLbl)}${d.fwVer ? ' • ' + esc(d.fwVer) : ''}${d.wifiRssi != null ? ' • ' + d.wifiRssi + ' dBm' : ''}</div>
          </div>
          <button class="btn btn-sm" id="btnDryClose">✕</button>
        </div>
        <div class="row" style="gap:8px;flex-wrap:wrap">
          <button class="btn btn-sm ${d.standby ? 'btn-primary' : ''}" id="btnDryStandby">${d.standby ? 'Wake' : 'Standby'}</button>
          <button class="btn btn-sm btn-danger-soft" id="btnDryStopAll">STOP ALL</button>
        </div>
        ${d.zones.map(z => {
          const zc = z.zoneCode || (z.id === 1 ? 'R' : 'L');
          const defT = Number(z.targetC || 0) >= 1 ? Math.round(z.targetC) : 55;
          const defM = Number(z.minutes || 0) > 0 ? Math.round(z.minutes) : 240;
          const rh = z.rhPct != null ? `RH ${Number(z.rhPct).toFixed(1)}%` : '';
          const rem = formatDryerRemainWeb(z.remainingSec);
          const live = [
            `${(Number(z.tempC) || 0).toFixed(1)}°C`,
            rh,
            !d.online || !z.online ? 'OFFLINE' : (z.hasFault ? (z.faultStr || 'FAULT') : (z.standby ? 'STANDBY' : (z.phase || 'IDLE'))),
            z.ptc ? 'PTC ON' : '',
            z.fan ? 'Fan ON' : '',
            rem
          ].filter(Boolean).join(' • ');
          return `
            <div class="col-stack" style="padding:10px;background:var(--surface-2);border-radius:10px;border:1px solid ${z.hasFault || !z.online ? 'var(--danger)' : 'var(--border)'}">
              <div class="row-between">
                <strong>Dryer ${esc(zc)}</strong>
                <span class="subtext" data-dry-live="${esc(zc)}">${esc(live)}</span>
              </div>
              <div class="row" style="gap:4px;flex-wrap:wrap">
                ${presets.map(p => `<button class="chip" data-dry-preset="${esc(zc)}" data-t="${Math.round(p.targetC)}" data-m="${Math.round(p.minutes)}" data-rhf="${p.rhFinish ? 1 : 0}" data-rht="${Math.round(p.rhTarget || 20)}">${esc(p.label)} ${Math.round(p.targetC)}°</button>`).join('')}
              </div>
              <div class="row" style="gap:8px;flex-wrap:wrap">
                <div class="field" style="flex:1;min-width:90px"><label>°C (30–${maxT})</label><input class="input" type="number" id="dryT_${esc(zc)}" value="${defT}"/></div>
                <div class="field" style="flex:1;min-width:90px"><label>Min</label><input class="input" type="number" id="dryM_${esc(zc)}" value="${defM}"/></div>
                <div class="field" style="flex:1;min-width:90px"><label>RH target %</label><input class="input" type="number" id="dryRhT_${esc(zc)}" value="${Math.round(z.rhTarget || 20)}"/></div>
              </div>
              <div class="row" style="gap:8px;flex-wrap:wrap;align-items:center">
                <label class="row" style="gap:4px;cursor:pointer"><input type="checkbox" id="dryFan_${esc(zc)}" checked/> Fan</label>
                <label class="row" style="gap:4px;cursor:pointer"><input type="checkbox" id="dryRhF_${esc(zc)}" ${z.rhFinish ? 'checked' : ''}/> RH Finish</label>
                <label class="row" style="gap:4px;cursor:pointer"><input type="checkbox" id="dryCont_${esc(zc)}" ${z.continuous ? 'checked' : ''}/> Continuous</label>
              </div>
              <div class="row" style="gap:8px">
                <button class="btn btn-primary btn-sm" style="flex:1" data-dry-start="${esc(zc)}">Start</button>
                <button class="btn btn-sm" style="flex:1" data-dry-stop="${esc(zc)}">Stop</button>
              </div>
              <div class="row" style="gap:6px;flex-wrap:wrap;align-items:center;border-top:1px solid var(--border);padding-top:6px">
                <span class="subtext">Auto-Dry${z.auto ? ` (ON: ≥${Math.round(z.autoRh || 25)}%, ${Math.round(z.autoTargetC || 60)}°C)` : ''}:</span>
                <input class="input" type="number" id="dryAutoRh_${esc(zc)}" value="${Math.round(z.autoRh || 25)}" style="width:62px" title="RH %"/>
                <input class="input" type="number" id="dryAutoT_${esc(zc)}" value="${Math.round(z.autoTargetC || 60)}" style="width:62px" title="°C"/>
                <input class="input" type="number" id="dryAutoM_${esc(zc)}" value="180" style="width:68px" title="min"/>
                <button class="btn btn-sm" data-dry-auto="${esc(zc)}" data-en="1">ON</button>
                <button class="btn btn-sm" data-dry-auto="${esc(zc)}" data-en="0">OFF</button>
              </div>
            </div>
          `;
        }).join('')}
      </div>
    `;
    overlay.addEventListener('click', e => { if (e.target === overlay) { overlay.remove(); _dryerModalEl = null; } });
    overlay.querySelector('#btnDryClose').onclick = () => { overlay.remove(); _dryerModalEl = null; };
    overlay.querySelector('#btnDryStandby').onclick = async () => {
      try {
        const res = await apiJson('/api/dryer/standby', { method: 'POST', body: JSON.stringify({ enable: !d.standby }) });
        if (res.dryer) appState.dryer = res.dryer;
        openSpacePiDryerModal();
      } catch (err) { toast('Dryer', err.message, 'error'); }
    };
    overlay.querySelector('#btnDryStopAll').onclick = async () => {
      try {
        const res = await apiJson('/api/dryer/stop', { method: 'POST', body: JSON.stringify({}) });
        if (res.dryer) appState.dryer = res.dryer;
        refreshOpenSpacePiDryerModal();
      } catch (err) { toast('Dryer', err.message, 'error'); }
    };
    overlay.querySelectorAll('[data-dry-preset]').forEach(btn => {
      btn.onclick = () => {
        const zc = btn.dataset.dryPreset;
        overlay.querySelector(`#dryT_${zc}`).value = btn.dataset.t;
        overlay.querySelector(`#dryM_${zc}`).value = btn.dataset.m;
        overlay.querySelector(`#dryRhF_${zc}`).checked = btn.dataset.rhf === '1';
        overlay.querySelector(`#dryRhT_${zc}`).value = btn.dataset.rht;
      };
    });
    overlay.querySelectorAll('[data-dry-start]').forEach(btn => {
      btn.onclick = async () => {
        const zc = btn.dataset.dryStart;
        try {
          const res = await apiJson('/api/dryer/start', {
            method: 'POST',
            body: JSON.stringify({
              zone: zc,
              target: Number(overlay.querySelector(`#dryT_${zc}`).value || 55),
              minutes: Number(overlay.querySelector(`#dryM_${zc}`).value || 240),
              fan: overlay.querySelector(`#dryFan_${zc}`).checked,
              rhFinish: overlay.querySelector(`#dryRhF_${zc}`).checked,
              rhTarget: Number(overlay.querySelector(`#dryRhT_${zc}`).value || 20),
              continuous: overlay.querySelector(`#dryCont_${zc}`).checked,
              source: 'manual'
            })
          });
          if (res.dryer) appState.dryer = res.dryer;
          refreshOpenSpacePiDryerModal();
        } catch (err) { toast('Dryer', err.message, 'error'); }
      };
    });
    overlay.querySelectorAll('[data-dry-stop]').forEach(btn => {
      btn.onclick = async () => {
        const zc = btn.dataset.dryStop;
        try {
          const res = await apiJson('/api/dryer/stop', { method: 'POST', body: JSON.stringify({ zone: zc }) });
          if (res.dryer) appState.dryer = res.dryer;
          refreshOpenSpacePiDryerModal();
        } catch (err) { toast('Dryer', err.message, 'error'); }
      };
    });
    overlay.querySelectorAll('[data-dry-auto]').forEach(btn => {
      btn.onclick = async () => {
        const zc = btn.dataset.dryAuto;
        try {
          const res = await apiJson('/api/dryer/auto', {
            method: 'POST',
            body: JSON.stringify({
              zone: zc,
              enable: btn.dataset.en === '1',
              rh: Number(overlay.querySelector(`#dryAutoRh_${zc}`).value || 25),
              target: Number(overlay.querySelector(`#dryAutoT_${zc}`).value || 60),
              minutes: Number(overlay.querySelector(`#dryAutoM_${zc}`).value || 180)
            })
          });
          if (res.dryer) appState.dryer = res.dryer;
          refreshOpenSpacePiDryerModal();
        } catch (err) { toast('Dryer', err.message, 'error'); }
      };
    });
    document.body.appendChild(overlay);
    _dryerModalEl = overlay;
  }

  // ---- Boot ----
  (async function init() {
    if ('serviceWorker' in navigator) {
      navigator.serviceWorker.register('/sw.js').catch(() => {});
    }
    try {
      const boot = await apiJson(`/api/bootstrap?lang=${encodeURIComponent(effectiveWebLang())}`);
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
