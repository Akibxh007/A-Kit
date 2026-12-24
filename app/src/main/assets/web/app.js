(function() {
  const snippetInput = document.getElementById('snippetInput');
  const sendSnippetBtn = document.getElementById('sendSnippetBtn');
  const snippetsList = document.getElementById('snippetsList');
  const filesList = document.getElementById('filesList');
  const filesCountBadge = document.getElementById('filesCountBadge');
  const fileInput = document.getElementById('fileInput');
  const dropzone = document.getElementById('dropzone');
  const progressWrap = document.getElementById('progressWrap');
  const progressFill = document.getElementById('progressFill');
  const progressLabel = document.getElementById('progressLabel');
  const toastEl = document.getElementById('toast');
  const openInAppBtn = document.getElementById('openInAppBtn');

  if (openInAppBtn) {
    openInAppBtn.href = 'akit://drop?url=' + encodeURIComponent(window.location.origin);
  }

  function showToast(msg) {
    toastEl.textContent = msg;
    toastEl.style.display = 'block';
    clearTimeout(window.__akitToastTimer);
    window.__akitToastTimer = setTimeout(() => { toastEl.style.display = 'none'; }, 2400);
  }

  function copyText(text) {
    if (navigator.clipboard && window.isSecureContext) {
      navigator.clipboard.writeText(text).then(() => showToast('Copied to clipboard'));
    } else {
      const ta = document.createElement('textarea');
      ta.value = text;
      ta.style.position = 'fixed';
      ta.style.opacity = '0';
      document.body.appendChild(ta);
      ta.select();
      try { document.execCommand('copy'); showToast('Copied to clipboard'); } catch (_) {}
      document.body.removeChild(ta);
    }
  }

  async function sendSnippet() {
    const text = snippetInput.value.trim();
    if (!text) return;
    sendSnippetBtn.disabled = true;
    try {
      const res = await fetch('/api/snippets', {
        method: 'POST',
        headers: { 'Content-Type': 'text/plain; charset=utf-8' },
        body: text
      });
      if (res.ok) {
        snippetInput.value = '';
        showToast('Sent to phone');
        fetchState();
      }
    } finally {
      sendSnippetBtn.disabled = false;
    }
  }

  sendSnippetBtn.addEventListener('click', sendSnippet);

  dropzone.addEventListener('click', () => fileInput.click());
  dropzone.addEventListener('dragover', (e) => { e.preventDefault(); dropzone.classList.add('drag'); });
  dropzone.addEventListener('dragleave', () => dropzone.classList.remove('drag'));
  dropzone.addEventListener('drop', (e) => {
    e.preventDefault();
    dropzone.classList.remove('drag');
    if (e.dataTransfer && e.dataTransfer.files.length) uploadFiles(e.dataTransfer.files);
  });
  fileInput.addEventListener('change', () => {
    if (fileInput.files.length) uploadFiles(fileInput.files);
    fileInput.value = '';
  });

  async function uploadFiles(fileList) {
    let okCount = 0;
    for (let i = 0; i < fileList.length; i++) {
      const ok = await uploadSingleFile(fileList[i], i + 1, fileList.length);
      if (ok) okCount++;
    }
    progressWrap.style.display = 'none';
    if (okCount === fileList.length) {
      showToast('Saved ' + okCount + ' file(s) to Downloads/A-Kit');
    } else if (okCount > 0) {
      showToast('Saved ' + okCount + '/' + fileList.length + ' file(s)');
    } else {
      showToast('Upload failed — check connection and retry');
    }
    fetchState();
  }

  function uploadSingleFile(file, idx, total) {
    return new Promise((resolve) => {
      progressWrap.style.display = 'flex';
      progressFill.style.width = '0%';
      progressLabel.textContent = 'Uploading (' + idx + '/' + total + '): ' + file.name;
      const xhr = new XMLHttpRequest();
      xhr.open('POST', '/api/upload');
      xhr.timeout = 0;
      xhr.setRequestHeader('X-File-Name', encodeURIComponent(file.name));
      xhr.setRequestHeader('X-Mime-Type', file.type || 'application/octet-stream');
      xhr.upload.onprogress = (ev) => {
        if (ev.lengthComputable) {
          const pct = Math.round((ev.loaded / ev.total) * 100);
          progressFill.style.width = pct + '%';
          progressLabel.textContent = file.name + ' (' + pct + '%)';
        }
      };
      xhr.onload = () => resolve(xhr.status >= 200 && xhr.status < 300);
      xhr.onerror = () => resolve(false);
      xhr.onabort = () => resolve(false);
      xhr.send(file);
    });
  }

  function renderSnippets(items) {
    snippetsList.innerHTML = '';
    if (!items.length) {
      const empty = document.createElement('p');
      empty.className = 'empty';
      empty.textContent = 'No snippets yet. Send text from this browser or from A-Kit on your phone.';
      snippetsList.appendChild(empty);
      return;
    }
    items.forEach((s) => {
      const card = document.createElement('div');
      card.className = 'item';

      const top = document.createElement('div');
      top.className = 'item-top';

      const meta = document.createElement('span');
      meta.className = 'item-meta';
      meta.textContent = s.sender + ' • ' + s.time;

      const copyBtn = document.createElement('button');
      copyBtn.className = 'btn-secondary';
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

  function renderFiles(files) {
    filesCountBadge.textContent = files.length + (files.length === 1 ? ' FILE' : ' FILES');
    filesList.innerHTML = '';
    if (!files.length) {
      const empty = document.createElement('p');
      empty.className = 'empty';
      empty.textContent = 'No files shared in this session yet.';
      filesList.appendChild(empty);
      return;
    }
    files.forEach((f) => {
      const card = document.createElement('div');
      card.className = 'item';

      const row = document.createElement('div');
      row.className = 'file-row';

      const left = document.createElement('div');
      left.className = 'file-left';

      if (f.isImage) {
        const img = document.createElement('img');
        img.className = 'thumb';
        img.src = '/api/files/' + encodeURIComponent(f.id);
        img.alt = f.fileName;
        left.appendChild(img);
      }

      const info = document.createElement('div');
      info.className = 'file-info';

      const name = document.createElement('div');
      name.className = 'file-name';
      name.textContent = f.fileName;

      const meta = document.createElement('div');
      meta.className = 'item-meta';
      meta.textContent = f.sizeLabel + ' • ' + f.sourceLabel;

      info.appendChild(name);
      info.appendChild(meta);
      left.appendChild(info);

      const dl = document.createElement('a');
      dl.className = 'btn-link btn-primary';
      dl.href = '/api/files/' + encodeURIComponent(f.id);
      dl.setAttribute('download', f.fileName);
      dl.textContent = 'Download';

      row.appendChild(left);
      row.appendChild(dl);
      card.appendChild(row);
      filesList.appendChild(card);
    });
  }

  async function fetchState() {
    try {
      const res = await fetch('/api/state', { cache: 'no-store' });
      if (!res.ok) return;
      const data = await res.json();
      renderSnippets(data.snippets || []);
      renderFiles(data.files || []);
    } catch (_) {}
  }

  fetchState();
  setInterval(fetchState, 2500);
})();
