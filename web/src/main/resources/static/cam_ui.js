(() => {
  'use strict';

  const kcCam = {
    config: { mjpegFps: 0, cfCamMode: 'mjpeg', snapshotIntervalMs: 600, language: 'auto' },
    activeProfile: null,
    manualOverrides: Object.create(null),
    autoSwitched: Object.create(null),
    lastProfileSig: ''
  };

  function esc(str) {
    return String(str ?? '')
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;');
  }

  function getStrings() {
    if (typeof window.resolveWebStrings === 'function') {
      return window.resolveWebStrings(kcCam.config?.language || 'auto');
    }
    return (window.KLIPPER_I18N && window.KLIPPER_I18N.en) || {};
  }

  function updateFromBootstrapPayload(data) {
    if (!data || typeof data !== 'object') return;
    if (data.config && typeof data.config === 'object') {
      const prevCf = kcCam.config?.cfCamMode;
      kcCam.config = data.config;
      if (prevCf !== data.config.cfCamMode) {
        kcCam.manualOverrides = Object.create(null);
        kcCam.autoSwitched = Object.create(null);
      }
      if (data.config.slicerMode && typeof localStorage !== 'undefined') {
        try {
          if (!localStorage.getItem('kc_slicer_mode')) {
            localStorage.setItem('kc_slicer_mode', data.config.slicerMode === 'full' ? 'full' : 'quick');
          }
        } catch (_) {}
      }
    }
    if (Object.prototype.hasOwnProperty.call(data, 'activeProfile')) {
      kcCam.activeProfile = data.activeProfile || null;
      const p = kcCam.activeProfile;
      const sig = `${p?.id || ''}|${p?.use_remote ? 1 : 0}|${p?.connection_mode || ''}`;
      if (sig !== kcCam.lastProfileSig) {
        kcCam.lastProfileSig = sig;
        kcCam.manualOverrides = Object.create(null);
        kcCam.autoSwitched = Object.create(null);
      }
    }
    scheduleEnhance();
  }

  const origFetch = window.fetch.bind(window);
  window.fetch = async (input, init) => {
    const urlStr = typeof input === 'string' ? input : (input && input.url) || '';
    let nextInit = init;
    if (urlStr.includes('/api/settings') && init && String(init.method || 'GET').toUpperCase() === 'POST' && typeof init.body === 'string') {
      try {
        const parsed = JSON.parse(init.body);
        const fpsEl = document.getElementById('stMjpegFps');
        const cfEl = document.getElementById('stCfCamMode');
        let touched = false;
        if (fpsEl && !Object.prototype.hasOwnProperty.call(parsed, 'mjpegFps')) {
          parsed.mjpegFps = Number(fpsEl.value) || 0;
          touched = true;
        }
        if (cfEl && !Object.prototype.hasOwnProperty.call(parsed, 'cfCamMode')) {
          parsed.cfCamMode = cfEl.value === 'snapshot' ? 'snapshot' : 'mjpeg';
          touched = true;
        }
        if (touched) {
          nextInit = Object.assign({}, init, { body: JSON.stringify(parsed) });
        }
      } catch (_) {}
    }

    const res = await origFetch(input, nextInit);
    if (
      res &&
      res.ok &&
      (urlStr.includes('/api/bootstrap') ||
        urlStr.includes('/api/settings') ||
        urlStr.includes('/api/profiles') ||
        urlStr.includes('/api/connection-mode') ||
        urlStr.includes('/api/backup/import') ||
        urlStr.includes('/api/snapmaker-cloud'))
    ) {
      res.clone().json().then(updateFromBootstrapPayload).catch(() => {});
    }
    return res;
  };

  function getActiveCamIdx() {
    const activeChip = document.querySelector('#printerGrid [data-card-id="camera"] [data-cam-idx].active');
    return activeChip ? Number(activeChip.dataset.camIdx || 0) : 0;
  }

  function currentCamStateKey(idx) {
    const p = kcCam.activeProfile;
    return `${p?.id || ''}|${p?.use_remote ? 1 : 0}|${p?.connection_mode || ''}|${idx}`;
  }

  function refreshActiveMjpegIfShown(newFps) {
    const idx = getActiveCamIdx();
    document.querySelectorAll('#camViewport img, #modalCamViewport img').forEach((img) => {
      const src = img.getAttribute('src') || '';
      if (src.includes('/api/cam/stream') && !src.includes('mode=rtsp')) {
        img.setAttribute('src', `/api/cam/stream?index=${idx}&fps=${Number(newFps || 0)}&_t=${Date.now()}`);
      }
    });
  }

  function enhanceCameraCard() {
    const camCard = document.querySelector('#printerGrid [data-card-id="camera"]');
    if (!camCard) return;
    const fsBtn = document.getElementById('btnCamFullscreen');
    if (fsBtn && !document.getElementById('btnCamSettings')) {
      const btn = document.createElement('button');
      btn.type = 'button';
      btn.className = 'btn btn-sm';
      btn.id = 'btnCamSettings';
      const s = getStrings();
      btn.title = s.camSettingsTitle || 'Camera settings';
      btn.textContent = '⚙';
      btn.onclick = () => openCameraSettingsModal();
      fsBtn.parentNode.insertBefore(btn, fsBtn);
    }

    const toggleBtn = document.getElementById('btnCamToggle');
    if (toggleBtn && !toggleBtn.dataset.kcStopHooked) {
      toggleBtn.dataset.kcStopHooked = '1';
      toggleBtn.addEventListener('click', () => {
        const isSm = String(kcCam.activeProfile?.connection_mode || '').toLowerCase() === 'snapmaker';
        const hasImg = !!document.querySelector('#camViewport img');
        if (isSm && hasImg) {
          origFetch('/api/cam/stop', { method: 'POST', body: '{}' }).catch(() => {});
        }
      }, true);
    }

    const p = kcCam.activeProfile;
    const isSm = String(p?.connection_mode || '').toLowerCase() === 'snapmaker';
    if (p && p.use_remote && !isSm) {
      const cfPref = String(kcCam.config?.cfCamMode || 'mjpeg').toLowerCase();
      const idx = getActiveCamIdx();
      const key = currentCamStateKey(idx);
      const mjpegBtn = camCard.querySelector('[data-cam-mode="MJPEG"]');
      const snapBtn = camCard.querySelector('[data-cam-mode="SNAPSHOT"]');
      const stLine = document.getElementById('camStatusLine')?.textContent || '';
      if (
        cfPref !== 'snapshot' &&
        !kcCam.manualOverrides[key] &&
        !kcCam.autoSwitched[key] &&
        mjpegBtn &&
        !mjpegBtn.classList.contains('active') &&
        snapBtn &&
        snapBtn.classList.contains('active') &&
        !stLine.includes('MJPEG error')
      ) {
        kcCam.autoSwitched[key] = true;
        mjpegBtn.click();
      }
    }
  }

  function enhanceGlobalSettingsForm() {
    const frm = document.getElementById('frmGlobalSettings');
    if (!frm || document.getElementById('stMjpegFps')) return;
    const snapInp = document.getElementById('stSnapMs');
    const snapRow = snapInp?.closest('.row');
    if (!snapRow) return;
    const s = getStrings();
    const cfg = kcCam.config || {};
    const fpsPresets = [0, 1, 2, 5, 10, 15, 25, 30];
    const row = document.createElement('div');
    row.className = 'row';
    row.innerHTML = `
      <div class="field">
        <label>${esc(s.mjpegFpsLabel || 'MJPEG Framerate (FPS)')}</label>
        <select class="select" id="stMjpegFps">
          ${fpsPresets.map(f => `<option value="${f}" ${Number(cfg.mjpegFps || 0) === f ? 'selected' : ''}>${f === 0 ? esc(s.mjpegFpsAuto || 'Auto') : f}</option>`).join('')}
        </select>
      </div>
      <div class="field">
        <label>${esc(s.cfCamModeLabel || 'Cloudflare camera mode')}</label>
        <select class="select" id="stCfCamMode">
          <option value="mjpeg" ${(cfg.cfCamMode || 'mjpeg') !== 'snapshot' ? 'selected' : ''}>${esc(s.cfCamModeMjpeg || 'MJPEG stream')}</option>
          <option value="snapshot" ${cfg.cfCamMode === 'snapshot' ? 'selected' : ''}>${esc(s.cfCamModeSnapshot || 'Snapshots')}</option>
        </select>
      </div>
    `;
    snapRow.parentNode.insertBefore(row, snapRow.nextSibling);
  }

  async function apiCamJson(url, opts) {
    const res = await origFetch(url, Object.assign({ headers: { 'Content-Type': 'application/json' } }, opts || {}));
    const txt = await res.text();
    let json = {};
    try { json = txt ? JSON.parse(txt) : {}; } catch (_) {}
    if (!res.ok) throw new Error(json.error || `HTTP ${res.status}`);
    return json;
  }

  function closeCamSettingsModal() {
    document.getElementById('modalBackdrop')?.classList.add('hidden');
    const box = document.getElementById('modalBox');
    if (box) {
      box.classList.remove('modal-wide');
      box.innerHTML = '';
    }
  }

  async function openCameraSettingsModal() {
    const backdrop = document.getElementById('modalBackdrop');
    const box = document.getElementById('modalBox');
    if (!backdrop || !box) return;

    const s = getStrings();
    const idx = getActiveCamIdx();
    const p = kcCam.activeProfile;
    const isSm = String(p?.connection_mode || '').toLowerCase() === 'snapmaker';
    const isRemoteScreen = !!document.querySelector('#printerGrid [data-card-id="camera"] [data-cam-mode="REMOTE_SCREEN"].active') ||
      !!document.querySelector('#camViewport iframe');

    const fpsPresets = [0, 1, 2, 5, 10, 15, 25, 30];
    const snapPresets = [[500, '0.5 s'], [1000, '1 s'], [2000, '2 s'], [5000, '5 s']];
    let ctrlData = { loading: !isSm && !isRemoteScreen, supported: false, driverInfo: '', controls: [], error: '' };
    let busyAction = false;

    const saveCamPref = async (patch) => {
      try {
        const res = await apiCamJson('/api/settings', { method: 'POST', body: JSON.stringify(patch) });
        updateFromBootstrapPayload(res);
        if (Object.prototype.hasOwnProperty.call(patch, 'mjpegFps')) {
          refreshActiveMjpegIfShown(patch.mjpegFps);
        }
        if (Object.prototype.hasOwnProperty.call(patch, 'cfCamMode') && p?.use_remote && !isSm) {
          const targetMode = patch.cfCamMode === 'snapshot' ? 'SNAPSHOT' : 'MJPEG';
          const btn = document.querySelector(`#printerGrid [data-card-id="camera"] [data-cam-mode="${targetMode}"]`);
          if (btn) btn.click();
        }
        renderModal();
      } catch (err) {
        ctrlData.error = err.message || 'Error';
        renderModal();
      }
    };

    const loadControls = async () => {
      if (isSm || isRemoteScreen) {
        ctrlData.loading = false;
        renderModal();
        return;
      }
      ctrlData.loading = true;
      ctrlData.error = '';
      renderModal();
      try {
        const res = await apiCamJson(`/api/cam/control?index=${idx}`);
        ctrlData = {
          loading: false,
          supported: !!res.supported,
          driverInfo: res.driverInfo || '',
          controls: Array.isArray(res.controls) ? res.controls : [],
          error: res.error || ''
        };
      } catch (err) {
        ctrlData = { loading: false, supported: false, driverInfo: '', controls: [], error: err.message || 'Error' };
      }
      renderModal();
    };

    const sendControlAction = async (payload) => {
      busyAction = true;
      try {
        const res = await apiCamJson('/api/cam/control', {
          method: 'POST',
          body: JSON.stringify(Object.assign({ index: idx }, payload))
        });
        ctrlData = {
          loading: false,
          supported: !!res.supported,
          driverInfo: res.driverInfo || ctrlData.driverInfo || '',
          controls: Array.isArray(res.controls) ? res.controls : ctrlData.controls,
          error: res.error || ''
        };
      } catch (err) {
        ctrlData.error = err.message || 'Error';
      } finally {
        busyAction = false;
        renderModal();
      }
    };

    const renderModal = () => {
      const cfg = kcCam.config || {};
      const curFps = Number(cfg.mjpegFps || 0);
      const curCfMode = String(cfg.cfCamMode || 'mjpeg') === 'snapshot' ? 'snapshot' : 'mjpeg';
      const curSnapMs = Number(cfg.snapshotIntervalMs || 600);

      box.classList.remove('modal-wide');
      box.innerHTML = `
        <div class="card-header">
          <h3 class="card-title">${esc(s.camSettingsTitle || 'Camera settings')}</h3>
          <button type="button" class="btn btn-sm" id="btnCamSetClose">✕</button>
        </div>
        <div class="col-stack" style="gap:12px">
          <div style="font-weight:700;font-size:13px">${esc(s.camStreamSettingsTitle || 'Stream & Cloudflare')}</div>
          ${isSm ? `
            <div class="subtext" style="color:var(--primary)">${esc(s.camSnapmakerModeLabel || 'Snapmaker Cloud — encrypted snapshots')}</div>
          ` : `
            <div>
              <div class="subtext" style="margin-bottom:6px">${esc(s.mjpegFpsLabel || 'MJPEG Framerate (FPS)')}</div>
              <div class="row" style="flex-wrap:wrap">
                ${fpsPresets.map(f => `
                  <button type="button" class="chip ${curFps === f ? 'active' : ''}" data-cam-fps="${f}">${f === 0 ? esc(s.mjpegFpsAuto || 'Auto') : f}</button>
                `).join('')}
              </div>
            </div>
            <div>
              <div class="subtext" style="margin-bottom:6px">${esc(s.cfCamModeLabel || 'Cloudflare camera mode')}</div>
              <div class="row">
                <button type="button" class="chip ${curCfMode !== 'snapshot' ? 'active' : ''}" data-cam-cf="mjpeg">${esc(s.cfCamModeMjpeg || 'MJPEG stream')}</button>
                <button type="button" class="chip ${curCfMode === 'snapshot' ? 'active' : ''}" data-cam-cf="snapshot">${esc(s.cfCamModeSnapshot || 'Snapshots')}</button>
              </div>
            </div>
          `}
          <div>
            <div class="subtext" style="margin-bottom:6px">${esc(s.snapshotIntervalLabel || 'Snapshot interval')}</div>
            <div class="row">
              ${snapPresets.map(([ms, lbl]) => `
                <button type="button" class="chip ${curSnapMs === ms ? 'active' : ''}" data-cam-snap="${ms}">${esc(lbl)}</button>
              `).join('')}
            </div>
          </div>

          ${(!isSm && !isRemoteScreen) ? `
            <div style="border-top:1px solid var(--border);padding-top:10px" class="col-stack">
              <div class="row-between">
                <div>
                  <div style="font-weight:700;font-size:13px">${esc(s.camV4l2Title || 'Camera controls (V4L2)')}</div>
                  ${ctrlData.driverInfo ? `<div class="subtext">${esc(s.camControlsDriver || 'Driver')}: ${esc(ctrlData.driverInfo)}</div>` : ''}
                </div>
                <div class="row">
                  <button type="button" class="btn btn-sm" id="btnCamCtrlRefresh" ${ctrlData.loading || busyAction ? 'disabled' : ''}>↻</button>
                  ${ctrlData.controls.length > 0 ? `<button type="button" class="btn btn-sm" id="btnCamCtrlReset" ${ctrlData.loading || busyAction ? 'disabled' : ''}>${esc(s.camControlsReset || 'Reset')}</button>` : ''}
                </div>
              </div>
              ${ctrlData.loading ? `
                <div class="subtext">${esc(s.camControlsLoading || 'Loading camera controls...')}</div>
              ` : ctrlData.controls.length === 0 ? `
                <div class="subtext">${esc(s.camControlsEmpty || 'Camera does not support V4L2 controls')} ${ctrlData.error ? `(${esc(ctrlData.error)})` : ''}</div>
              ` : `
                ${ctrlData.error ? `<div class="banner-error">${esc(ctrlData.error)}</div>` : ''}
                <div class="cam-ctrl-grid">
                  ${ctrlData.controls.map((c, ci) => {
                    const dis = (c.readonly || c.inactive || busyAction) ? 'disabled' : '';
                    const valNum = typeof c.value === 'boolean' ? (c.value ? 1 : 0) : Number(c.value ?? 0);
                    const defNum = typeof c.default === 'boolean' ? (c.default ? 1 : 0) : Number(c.default ?? 0);
                    const defBadge = valNum !== defNum ? `<span class="subtext">${esc(s.camControlsDefault || 'Default')}: ${defNum}</span>` : '';
                    if (c.type === 'bool') {
                      return `
                        <div class="cam-ctrl-card">
                          <div class="row-between"><strong>${esc(c.name)}</strong>${defBadge}</div>
                          <label class="switch" style="margin-top:6px">
                            <input type="checkbox" data-v4l2-bool="${ci}" ${valNum ? 'checked' : ''} ${dis}/>
                            <span>${valNum ? 'ON' : 'OFF'}</span>
                          </label>
                        </div>
                      `;
                    }
                    if (c.type === 'menu' && Array.isArray(c.menu)) {
                      return `
                        <div class="cam-ctrl-card">
                          <div class="row-between"><strong>${esc(c.name)}</strong>${defBadge}</div>
                          <select class="select" style="margin-top:6px" data-v4l2-menu="${ci}" ${dis}>
                            ${c.menu.map(opt => `<option value="${Number(opt.value)}" ${valNum === Number(opt.value) ? 'selected' : ''}>${esc(opt.label)}</option>`).join('')}
                          </select>
                        </div>
                      `;
                    }
                    const minV = Number(c.min ?? 0);
                    const maxV = Number(c.max ?? 0);
                    const stepV = Math.max(1, Number(c.step ?? 1));
                    return `
                      <div class="cam-ctrl-card">
                        <div class="row-between">
                          <strong>${esc(c.name)}</strong>
                          <span>${defBadge} <strong id="v4l2Val_${ci}">${valNum}</strong></span>
                        </div>
                        <div class="slider-row" style="margin-top:6px">
                          <button type="button" class="btn btn-sm" data-v4l2-step="${ci}" data-dir="-1" ${dis || valNum <= minV ? 'disabled' : ''}>−</button>
                          <input type="range" min="${minV}" max="${maxV}" step="${stepV}" value="${valNum}" data-v4l2-range="${ci}" ${dis}/>
                          <button type="button" class="btn btn-sm" data-v4l2-step="${ci}" data-dir="1" ${dis || valNum >= maxV ? 'disabled' : ''}>+</button>
                        </div>
                      </div>
                    `;
                  }).join('')}
                </div>
              `}
            </div>
          ` : ''}
        </div>
      `;
      backdrop.classList.remove('hidden');

      document.getElementById('btnCamSetClose').onclick = closeCamSettingsModal;
      box.querySelectorAll('[data-cam-fps]').forEach(b => {
        b.onclick = () => saveCamPref({ mjpegFps: Number(b.dataset.camFps) });
      });
      box.querySelectorAll('[data-cam-cf]').forEach(b => {
        b.onclick = () => saveCamPref({ cfCamMode: b.dataset.camCf });
      });
      box.querySelectorAll('[data-cam-snap]').forEach(b => {
        b.onclick = () => saveCamPref({ snapshotIntervalMs: Number(b.dataset.camSnap) });
      });
      document.getElementById('btnCamCtrlRefresh')?.addEventListener('click', loadControls);
      document.getElementById('btnCamCtrlReset')?.addEventListener('click', () => sendControlAction({ action: 'reset' }));
      box.querySelectorAll('[data-v4l2-bool]').forEach(inp => {
        inp.onchange = () => {
          const c = ctrlData.controls[Number(inp.dataset.v4l2Bool)];
          if (c) sendControlAction({ action: 'set', name: c.name, value: !!inp.checked });
        };
      });
      box.querySelectorAll('[data-v4l2-menu]').forEach(sel => {
        sel.onchange = () => {
          const c = ctrlData.controls[Number(sel.dataset.v4l2Menu)];
          if (c) sendControlAction({ action: 'set', name: c.name, value: Number(sel.value) });
        };
      });
      box.querySelectorAll('[data-v4l2-range]').forEach(inp => {
        const ci = Number(inp.dataset.v4l2Range);
        inp.oninput = () => {
          const el = document.getElementById(`v4l2Val_${ci}`);
          if (el) el.textContent = inp.value;
        };
        inp.onchange = () => {
          const c = ctrlData.controls[ci];
          if (c) sendControlAction({ action: 'set', name: c.name, value: Number(inp.value) });
        };
      });
      box.querySelectorAll('[data-v4l2-step]').forEach(btn => {
        btn.onclick = () => {
          const ci = Number(btn.dataset.v4l2Step);
          const dir = Number(btn.dataset.dir);
          const c = ctrlData.controls[ci];
          if (!c) return;
          const step = Math.max(1, Number(c.step ?? 1));
          const minV = Number(c.min ?? 0);
          const maxV = Number(c.max ?? 0);
          const cur = Number(c.value ?? 0);
          const next = Math.min(maxV, Math.max(minV, cur + dir * step));
          sendControlAction({ action: 'set', name: c.name, value: next });
        };
      });
    };

    renderModal();
    if (!isSm && !isRemoteScreen) {
      loadControls();
    }
  }

  function abortCameraStreams(selector = '#camViewport, #modalCamViewport') {
    document.querySelectorAll(`${selector} img`).forEach((img) => {
      try {
        const src = img.getAttribute('src') || '';
        if (src) {
          img.removeAttribute('src');
          img.src = '';
        }
      } catch (_) {}
    });
    document.querySelectorAll(`${selector} iframe`).forEach((ifr) => {
      try {
        if (ifr.getAttribute('src')) {
          ifr.src = 'about:blank';
        }
      } catch (_) {}
    });
  }

  let enhanceScheduled = false;
  function scheduleEnhance() {
    if (enhanceScheduled) return;
    enhanceScheduled = true;
    queueMicrotask(() => {
      enhanceScheduled = false;
      enhanceCameraCard();
      enhanceGlobalSettingsForm();
    });
  }

  document.addEventListener('click', (e) => {
    const target = e.target;
    if (!target || !target.closest) return;

    const modeBtn = target.closest('#printerGrid [data-card-id="camera"] [data-cam-mode]');
    if (modeBtn) {
      if (e.isTrusted) {
        kcCam.manualOverrides[currentCamStateKey(getActiveCamIdx())] = true;
      }
      abortCameraStreams('#camViewport, #modalCamViewport');
      return;
    }

    if (target.closest('[data-cam-idx]')) {
      abortCameraStreams('#camViewport, #modalCamViewport');
      return;
    }

    if (target.closest('#btnCamToggle')) {
      if (document.querySelector('#camViewport img, #camViewport iframe')) {
        abortCameraStreams('#camViewport');
      }
      return;
    }

    if (target.closest('#btnCamFullscreen')) {
      abortCameraStreams('#camViewport');
      return;
    }

    if (target.closest('#mClose') || target.id === 'modalBackdrop') {
      abortCameraStreams('#modalCamViewport');
      return;
    }

    if (target.closest('.nav-item, [data-tab], #profileSelect')) {
      abortCameraStreams('#camViewport, #modalCamViewport');
    }
  }, true);

  window.addEventListener('pagehide', () => abortCameraStreams('#camViewport, #modalCamViewport'));
  window.addEventListener('beforeunload', () => abortCameraStreams('#camViewport, #modalCamViewport'));

  function startObserver() {
    const main = document.getElementById('mainContent');
    if (main) {
      const obs = new MutationObserver(() => scheduleEnhance());
      obs.observe(main, { childList: true, subtree: true });
      scheduleEnhance();
    }
    const backdrop = document.getElementById('modalBackdrop');
    if (backdrop) {
      const modalObs = new MutationObserver(() => {
        if (backdrop.classList.contains('hidden')) {
          abortCameraStreams('#modalCamViewport');
        }
      });
      modalObs.observe(backdrop, { attributes: true, attributeFilter: ['class'] });
    }
  }

  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', startObserver);
  } else {
    startObserver();
  }
})();
