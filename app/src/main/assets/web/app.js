(function () {
  'use strict';

  const pageTitle = document.getElementById('pageTitle');
  const pageSubtitle = document.getElementById('pageSubtitle');
  const modeBadgeText = document.getElementById('modeBadgeText');
  const roomCodePill = document.getElementById('roomCodePill');
  const roomCodeText = document.getElementById('roomCodeText');
  const deviceCountPill = document.getElementById('deviceCountPill');
  const deviceCountText = document.getElementById('deviceCountText');
  const openInAppBtn = document.getElementById('openInAppBtn');

  const dropzone = document.getElementById('dropzone');
  const fileInput = document.getElementById('fileInput');
  const uploadQueueEl = document.getElementById('uploadQueue');
  const queueHeader = document.getElementById('queueHeader');
  const queueSummaryText = document.getElementById('queueSummaryText');
  const clearDoneBtn = document.getElementById('clearDoneBtn');
  const uploadPolicyChip = document.getElementById('uploadPolicyChip');
  const memberUploadBlocked = document.getElementById('memberUploadBlocked');

  const snippetInput = document.getElementById('snippetInput');
  const sendSnippetBtn = document.getElementById('sendSnippetBtn');
  const snippetsList = document.getElementById('snippetsList');

  const roomMembersCard = document.getElementById('roomMembersCard');
  const roomCardTitle = document.getElementById('roomCardTitle');
  const membersList = document.getElementById('membersList');
  const liveTransportChip = document.getElementById('liveTransportChip');

  const filesList = document.getElementById('filesList');
  const filesCountBadge = document.getElementById('filesCountBadge');
  const downloadAllBtn = document.getElementById('downloadAllBtn');
  const searchInput = document.getElementById('searchInput');
  const filterPills = document.getElementById('filterPills');
  const toastEl = document.getElementById('toast');

  const state = {
    isRoomMode: false,
    allowUploads: true,
    files: [],
    snippets: [],
    members: [],
    filter: 'all',
    search: '',
    sseActive: false,
    peerId: 'web_' + Math.random().toString(36).slice(2, 10),
  };

  if (openInAppBtn) {
    openInAppBtn.href = 'akit://drop?url=' + encodeURIComponent(window.location.origin);
  }

  let toastTimer = null;
  function showToast(msg) {
    toastEl.textContent = msg;
    toastEl.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => toastEl.classList.remove('show'), 2500);
  }

  function formatBytes(bytes) {
    if (!bytes || bytes <= 0) return '0 B';
    if (bytes < 1024) return bytes + ' B';
    const kb = bytes / 1024;
    if (kb < 1024) return kb.toFixed(1) + ' KB';
    const mb = kb / 1024;
    if (mb < 1024) return mb.toFixed(1) + ' MB';
    return (mb / 1024).toFixed(2) + ' GB';
  }

  function formatSpeed(bps) {
    if (!bps || bps <= 0) return '—';
    const mb = bps / (1024 * 1024);
    if (mb >= 1) return mb.toFixed(1) + ' MB/s';
    return Math.round(bps / 1024) + ' KB/s';
  }

  function formatEta(seconds) {
    if (!isFinite(seconds) || seconds < 0) return '—';
    const s = Math.ceil(seconds);
    if (s < 60) return s + 's';
    const m = Math.floor(s / 60);
    return m + 'm ' + (s % 60) + 's';
  }

  function getExtension(name) {
    const idx = (name || '').lastIndexOf('.');
    if (idx <= 0 || idx === name.length - 1) return 'FILE';
    return name.slice(idx + 1, idx + 6).toUpperCase();
  }

  function copyText(text) {
    if (navigator.clipboard && window.isSecureContext) {
      navigator.clipboard.writeText(text).then(() => showToast('Copied to clipboard')).catch(() => fallbackCopy(text));
    } else {
      fallbackCopy(text);
    }
  }

  function fallbackCopy(text) {
    const ta = document.createElement('textarea');
    ta.value = text;
    ta.style.position = 'fixed';
    ta.style.opacity = '0';
    document.body.appendChild(ta);
    ta.select();
    try {
      document.execCommand('copy');
      showToast('Copied to clipboard');
    } catch (_) {
      showToast('Press Ctrl+C to copy');
    }
    document.body.removeChild(ta);
  }

  function fileUrl(fileId) {
    const base = state.isRoomMode ? '/api/room/files/' : '/api/files/';
    return base + encodeURIComponent(fileId);
  }

  function applyStatePayload(data) {
    if (!data) return;
    if (data.mode === 'room') {
      state.isRoomMode = true;
      modeBadgeText.textContent = 'GROUP ROOM';
      pageTitle.textContent = data.roomName || 'A-Kit Group Room';
      pageSubtitle.textContent = 'Hosted by ' + (data.hostName || 'Host') + ' • Temporary Offline Room';
      roomCardTitle.textContent = data.roomName || 'Group Room';
      roomCodeText.textContent = data.roomCode || '------';
      deviceCountText.textContent = String(data.deviceCount || 1);
      roomCodePill.classList.remove('hidden');
      deviceCountPill.classList.remove('hidden');
      roomMembersCard.classList.remove('hidden');
      if (openInAppBtn) {
        openInAppBtn.href = 'akit://room?url=' + encodeURIComponent(window.location.origin) +
          '&code=' + encodeURIComponent(data.roomCode || '');
      }
      state.allowUploads = data.allowMembersToSend !== false;
      state.members = Array.isArray(data.members) ? data.members : [];
      renderMembers(state.members, data.hostName || 'Host');
    } else {
      state.isRoomMode = false;
      state.allowUploads = true;
      modeBadgeText.textContent = 'UNIVERSAL DROP';
    }

    uploadPolicyChip.textContent = state.allowUploads ? 'OPEN' : 'HOST ONLY';
    memberUploadBlocked.classList.toggle('hidden', state.allowUploads);
    dropzone.classList.toggle('hidden', !state.allowUploads);

    state.snippets = Array.isArray(data.snippets) ? data.snippets : [];
    state.files = Array.isArray(data.files) ? data.files : [];
    renderSnippets();
    renderFiles();
  }

  function renderMembers(members, hostName) {
    membersList.innerHTML = '';
    const hostChip = document.createElement('span');
    hostChip.className = 'member-chip';
    hostChip.innerHTML = '<span class="dot"></span>';
    hostChip.appendChild(document.createTextNode(hostName + ' (Host)'));
    membersList.appendChild(hostChip);

    members.forEach((m) => {
      const chip = document.createElement('span');
      chip.className = 'member-chip';
      chip.innerHTML = '<span class="dot"></span>';
      chip.appendChild(document.createTextNode(m.name || (m.browser ? 'Browser Peer' : 'Device')));
      membersList.appendChild(chip);
    });
  }

  function renderSnippets() {
    snippetsList.innerHTML = '';
    if (!state.snippets.length) {
      const empty = document.createElement('p');
      empty.className = 'card-sub';
      empty.textContent = 'No snippets yet. Send a link or note above.';
      snippetsList.appendChild(empty);
      return;
    }
    state.snippets.forEach((s) => {
      const card = document.createElement('div');
      card.className = 'snippet-item';

      const top = document.createElement('div');
      top.className = 'snippet-top';

      const meta = document.createElement('span');
      meta.className = 'snippet-meta';
      meta.textContent = (s.sender || 'Device') + ' • ' + (s.time || '');

      const copyBtn = document.createElement('button');
      copyBtn.type = 'button';
      copyBtn.className = 'btn btn-secondary btn-sm';
      copyBtn.textContent = 'Copy';
      copyBtn.addEventListener('click', () => copyText(s.text));

      top.appendChild(meta);
      top.appendChild(copyBtn);

      const body = document.createElement('div');
      body.className = 'snippet-body';
      body.textContent = s.text;

      card.appendChild(top);
      card.appendChild(body);
      snippetsList.appendChild(card);
    });
  }

  function matchesFilter(f) {
    const mime = (f.mimeType || '').toLowerCase();
    const isImg = Boolean(f.isImage) || mime.startsWith('image/');
    const isMedia = mime.startsWith('video/') || mime.startsWith('audio/');
    if (state.filter === 'images' && !isImg) return false;
    if (state.filter === 'videos' && !isMedia) return false;
    if (state.filter === 'docs' && (isImg || isMedia)) return false;

    const q = state.search.trim().toLowerCase();
    if (!q) return true;
    return (f.fileName || '').toLowerCase().includes(q) ||
      (f.sourceLabel || '').toLowerCase().includes(q);
  }

  function renderFiles() {
    const filtered = state.files.filter(matchesFilter);
    filesCountBadge.textContent = filtered.length + (filtered.length === 1 ? ' FILE' : ' FILES');
    downloadAllBtn.classList.toggle('hidden', filtered.length < 2);

    filesList.innerHTML = '';
    if (!filtered.length) {
      const empty = document.createElement('div');
      empty.className = 'empty-state';
      empty.textContent = state.files.length
        ? 'No files match your search/filter.'
        : 'No files shared yet. Drop files on the left or send from A-Kit.';
      filesList.appendChild(empty);
      return;
    }

    filtered.forEach((f) => {
      const card = document.createElement('article');
      card.className = 'file-card';

      const preview = document.createElement('div');
      preview.className = 'file-preview';
      if (f.isImage) {
        const img = document.createElement('img');
        img.loading = 'lazy';
        img.src = fileUrl(f.id);
        img.alt = f.fileName || 'Shared image';
        preview.appendChild(img);
      } else {
        const ext = document.createElement('span');
        ext.className = 'file-ext';
        ext.textContent = getExtension(f.fileName);
        preview.appendChild(ext);
      }

      const sizeBadge = document.createElement('span');
      sizeBadge.className = 'file-size-badge';
      sizeBadge.textContent = f.sizeLabel || formatBytes(f.sizeBytes);
      preview.appendChild(sizeBadge);

      const body = document.createElement('div');
      body.className = 'file-body';

      const name = document.createElement('div');
      name.className = 'file-name';
      name.textContent = f.fileName || 'File';

      const meta = document.createElement('div');
      meta.className = 'file-meta';
      const dlCount = f.downloads > 0 ? ' • ' + f.downloads + ' dl' : '';
      meta.textContent = (f.sourceLabel || 'Shared') + dlCount;

      const dlBtn = document.createElement('a');
      dlBtn.className = 'btn btn-primary btn-sm';
      dlBtn.href = fileUrl(f.id);
      dlBtn.setAttribute('download', f.fileName || 'download');
      dlBtn.textContent = 'Download';

      body.appendChild(name);
      body.appendChild(meta);
      body.appendChild(dlBtn);

      card.appendChild(preview);
      card.appendChild(body);
      filesList.appendChild(card);
    });
  }

  async function sendSnippet() {
    const text = snippetInput.value.trim();
    if (!text) return;
    sendSnippetBtn.disabled = true;
    try {
      const endpoint = state.isRoomMode ? '/api/room/snippets' : '/api/snippets';
      const res = await fetch(endpoint, {
        method: 'POST',
        headers: {
          'Content-Type': 'text/plain; charset=utf-8',
          'X-Peer-Name': encodeURIComponent('Web Browser'),
        },
        body: text,
      });
      if (res.ok) {
        snippetInput.value = '';
        showToast('Snippet sent');
        fetchState();
      } else {
        showToast('Could not send snippet');
      }
    } catch (_) {
      showToast('Connection lost');
    } finally {
      sendSnippetBtn.disabled = false;
    }
  }

  sendSnippetBtn.addEventListener('click', sendSnippet);
  snippetInput.addEventListener('keydown', (e) => {
    if ((e.ctrlKey || e.metaKey) && e.key === 'Enter') {
      sendSnippet();
    }
  });

  downloadAllBtn.addEventListener('click', () => {
    const list = state.files.filter(matchesFilter);
    if (!list.length) return;
    showToast('Downloading ' + list.length + ' files…');
    list.forEach((f, idx) => {
      setTimeout(() => {
        const a = document.createElement('a');
        a.href = fileUrl(f.id);
        a.download = f.fileName || 'file';
        a.style.display = 'none';
        document.body.appendChild(a);
        a.click();
        document.body.removeChild(a);
      }, idx * 280);
    });
  });

  searchInput.addEventListener('input', () => {
    state.search = searchInput.value;
    renderFiles();
  });

  filterPills.addEventListener('click', (e) => {
    const btn = e.target.closest('.filter-btn');
    if (!btn) return;
    state.filter = btn.dataset.filter || 'all';
    Array.from(filterPills.querySelectorAll('.filter-btn')).forEach((b) => {
      b.classList.toggle('active', b === btn);
    });
    renderFiles();
  });

  dropzone.addEventListener('click', () => {
    if (state.allowUploads) fileInput.click();
  });
  dropzone.addEventListener('keydown', (e) => {
    if ((e.key === 'Enter' || e.key === ' ') && state.allowUploads) {
      e.preventDefault();
      fileInput.click();
    }
  });
  dropzone.addEventListener('dragover', (e) => {
    e.preventDefault();
    if (state.allowUploads) dropzone.classList.add('drag');
  });
  dropzone.addEventListener('dragleave', () => dropzone.classList.remove('drag'));
  dropzone.addEventListener('drop', (e) => {
    e.preventDefault();
    dropzone.classList.remove('drag');
    if (state.allowUploads && e.dataTransfer && e.dataTransfer.files.length) {
      enqueueFiles(e.dataTransfer.files);
    }
  });
  fileInput.addEventListener('change', () => {
    if (fileInput.files.length) enqueueFiles(fileInput.files);
    fileInput.value = '';
  });

  function enqueueFiles(fileList) {
    Array.from(fileList).forEach((file) => {
      const ui = createQueueItem(file);
      uploadSingleFile(file, ui);
    });
  }

  function refreshQueueSummary() {
    if (!queueHeader || !queueSummaryText) return;
    const total = uploadQueueEl.children.length;
    const completed = uploadQueueEl.querySelectorAll('.queue-item[data-state="done"]').length;
    queueHeader.classList.toggle('hidden', total === 0);
    if (clearDoneBtn) clearDoneBtn.classList.toggle('hidden', completed === 0);
    if (total === 0) return;
    const active = uploadQueueEl.querySelectorAll('.queue-item[data-state="active"]').length;
    if (active > 0) {
      queueSummaryText.textContent = active + ' uploading • ' + completed + '/' + total + ' done';
    } else {
      queueSummaryText.textContent = completed + '/' + total + ' completed';
    }
  }

  if (clearDoneBtn) {
    clearDoneBtn.addEventListener('click', () => {
      uploadQueueEl.querySelectorAll('.queue-item[data-state="done"]').forEach((el) => el.remove());
      refreshQueueSummary();
    });
  }

  function createQueueItem(file) {
    const wrap = document.createElement('div');
    wrap.className = 'queue-item';
    wrap.dataset.state = 'active';

    const row = document.createElement('div');
    row.className = 'queue-row';

    const info = document.createElement('div');
    info.className = 'queue-info';

    if (file.type && file.type.startsWith('image/')) {
      const img = document.createElement('img');
      img.className = 'queue-thumb';
      const objUrl = URL.createObjectURL(file);
      img.src = objUrl;
      img.onload = () => URL.revokeObjectURL(objUrl);
      info.appendChild(img);
    } else {
      const badge = document.createElement('div');
      badge.className = 'queue-icon';
      badge.textContent = getExtension(file.name);
      info.appendChild(badge);
    }

    const textBox = document.createElement('div');
    textBox.className = 'queue-text';
    const nameEl = document.createElement('div');
    nameEl.className = 'queue-name';
    nameEl.textContent = file.name;
    const metaEl = document.createElement('div');
    metaEl.className = 'queue-meta';
    metaEl.textContent = formatBytes(file.size) + ' • Waiting…';
    textBox.appendChild(nameEl);
    textBox.appendChild(metaEl);
    info.appendChild(textBox);

    const actionBtn = document.createElement('button');
    actionBtn.type = 'button';
    actionBtn.className = 'btn btn-danger btn-sm';
    actionBtn.textContent = 'Cancel';

    row.appendChild(info);
    row.appendChild(actionBtn);

    const track = document.createElement('div');
    track.className = 'progress-track';
    const fill = document.createElement('div');
    fill.className = 'progress-fill';
    track.appendChild(fill);

    wrap.appendChild(row);
    wrap.appendChild(track);
    uploadQueueEl.prepend(wrap);
    refreshQueueSummary();

    return { wrap, metaEl, fill, actionBtn };
  }

  function uploadSingleFile(file, ui) {
    const startTs = performance.now();
    const xhr = new XMLHttpRequest();
    const endpoint = state.isRoomMode ? '/api/room/upload' : '/api/upload';

    ui.fill.className = 'progress-fill';
    ui.fill.style.width = '0%';
    ui.actionBtn.className = 'btn btn-danger btn-sm';
    ui.actionBtn.textContent = 'Cancel';
    ui.actionBtn.onclick = () => xhr.abort();

    xhr.open('POST', endpoint);
    xhr.timeout = 0;
    xhr.setRequestHeader('X-File-Name', encodeURIComponent(file.name));
    xhr.setRequestHeader('X-Mime-Type', file.type || 'application/octet-stream');
    xhr.setRequestHeader('X-Peer-Id', state.peerId);
    xhr.setRequestHeader('X-Peer-Name', encodeURIComponent('Web Browser'));

    xhr.upload.onprogress = (ev) => {
      if (!ev.lengthComputable) return;
      const pct = Math.min(100, Math.round((ev.loaded / ev.total) * 100));
      const elapsedSec = Math.max(0.05, (performance.now() - startTs) / 1000);
      const speed = ev.loaded / elapsedSec;
      const eta = speed > 0 ? (ev.total - ev.loaded) / speed : 0;
      ui.fill.style.width = pct + '%';
      ui.metaEl.textContent = pct + '% • ' + formatSpeed(speed) + ' • ETA ' + formatEta(eta);
    };

    const handleFailure = (label) => {
      ui.wrap.dataset.state = 'error';
      ui.fill.className = 'progress-fill error';
      ui.metaEl.textContent = label;
      ui.actionBtn.className = 'btn btn-secondary btn-sm';
      ui.actionBtn.textContent = 'Retry';
      ui.actionBtn.onclick = () => {
        ui.wrap.dataset.state = 'active';
        refreshQueueSummary();
        uploadSingleFile(file, ui);
      };
      refreshQueueSummary();
    };

    xhr.onload = () => {
      if (xhr.status >= 200 && xhr.status < 300) {
        ui.wrap.dataset.state = 'done';
        ui.fill.className = 'progress-fill done';
        ui.fill.style.width = '100%';
        const elapsedSec = Math.max(0.05, (performance.now() - startTs) / 1000);
        ui.metaEl.textContent = 'Completed • ' + formatSpeed(file.size / elapsedSec);
        ui.actionBtn.className = 'btn btn-ghost btn-sm';
        ui.actionBtn.textContent = 'Done';
        ui.actionBtn.onclick = () => {
          ui.wrap.remove();
          refreshQueueSummary();
        };
        refreshQueueSummary();
        showToast('Uploaded ' + file.name);
        fetchState();
      } else {
        handleFailure('Failed (' + xhr.status + ')');
      }
    };
    xhr.onerror = () => handleFailure('Network error');
    xhr.onabort = () => handleFailure('Cancelled');
    xhr.send(file);
  }

  async function fetchState() {
    try {
      const res = await fetch('/api/state', { cache: 'no-store' });
      if (!res.ok) return;
      const data = await res.json();
      applyStatePayload(data);
    } catch (_) {
      liveTransportChip.textContent = 'RECONNECTING';
    }
  }

  function startSseIfRoom() {
    if (!state.isRoomMode || typeof EventSource === 'undefined' || state.sseActive) return;
    try {
      const es = new EventSource('/api/room/events');
      state.sseActive = true;
      liveTransportChip.textContent = 'SSE LIVE';
      es.onmessage = (ev) => {
        try {
          applyStatePayload(JSON.parse(ev.data));
        } catch (_) {}
      };
      es.onerror = () => {
        state.sseActive = false;
        liveTransportChip.textContent = 'POLLING';
        es.close();
      };
    } catch (_) {
      state.sseActive = false;
    }
  }

  async function init() {
    await fetchState();
    if (state.isRoomMode) {
      startSseIfRoom();
      setInterval(() => {
        fetch('/api/room/heartbeat', {
          method: 'POST',
          headers: {
            'X-Peer-Id': state.peerId,
            'X-Peer-Name': encodeURIComponent('Web Browser'),
          },
        }).catch(() => {});
        if (!state.sseActive) fetchState();
      }, 4500);
    } else {
      setInterval(fetchState, 2500);
    }
  }

  init();
})();
