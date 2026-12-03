import * as pdfjsLib from './vendor/pdf.min.mjs';

pdfjsLib.GlobalWorkerOptions.workerSrc =
  new URL('./vendor/pdf.worker.min.mjs', import.meta.url).href;
window.pdfjsLib = pdfjsLib;

(() => {
  'use strict';

  const preview = document.getElementById('preview');
  const canvas = document.getElementById('canvas');
  const context = canvas.getContext('2d');
  const emptyState = document.getElementById('emptyState');
  const fileInput = document.getElementById('fileInput');
  const pickButton = document.getElementById('pickButton');
  const saveButton = document.getElementById('saveButton');
  const textInput = document.getElementById('textInput');
  const clearTextButton = document.getElementById('clearText');
  const graySwitch = document.getElementById('graySwitch');
  const swatches = document.getElementById('swatches');
  const opacitySlider = document.getElementById('opacitySlider');
  const opacityValue = document.getElementById('opacityValue');
  const toast = document.getElementById('toast');

  const FONT_STACK = '"Segoe UI", system-ui, -apple-system, "Helvetica Neue", Arial, sans-serif';
  const MIN_ZOOM = 0.1;
  const MAX_ZOOM = 8;

  const TEXT_COLORS = [
    { value: '#ffffff', name: 'Blanco' },
    { value: '#000000', name: 'Negro' },
    { value: '#ffd54f', name: 'Amarillo' },
    { value: '#ff7043', name: 'Naranja' },
    { value: '#ef5350', name: 'Rojo' },
    { value: '#66bb6a', name: 'Verde' },
    { value: '#42a5f5', name: 'Azul' },
    { value: '#ab47bc', name: 'Morado' },
  ];

  const state = {
    image: null,
    pdf: null,
    gray: false,
    offsetX: 0,
    offsetY: 0,
    zoom: 1,
    rotation: 0,
    textColor: '#ffffff',
    textOpacity: 1,
  };

  let imageRect = null;
  let toastTimer = 0;
  let grayPreviewCanvas = null;
  let grayPreviewSource = null;

  const pointers = new Map();
  let lastSingle = null;
  let pinch = null;

  /* ------------------------------- utilidades ------------------------------ */

  function clamp(value, min, max) {
    return Math.min(max, Math.max(min, value));
  }

  function showToast(message) {
    toast.textContent = message;
    toast.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = window.setTimeout(() => toast.classList.remove('show'), 2200);
  }

  function resetTransform() {
    state.offsetX = 0;
    state.offsetY = 0;
    state.zoom = 1;
    state.rotation = 0;
  }

  function applyTextStyle(target, size) {
    target.font = `700 ${size}px ${FONT_STACK}`;
    if ('letterSpacing' in target) target.letterSpacing = '0.02em';
  }

  function textLuminance(hex) {
    const value = hex.replace('#', '');
    const red = parseInt(value.slice(0, 2), 16);
    const green = parseInt(value.slice(2, 4), 16);
    const blue = parseInt(value.slice(4, 6), 16);
    return (red * 0.299 + green * 0.587 + blue * 0.114) / 255;
  }

  // Convierte los píxeles a gris sin usar ctx.filter, que no está disponible
  // en todos los navegadores.
  function applyGrayscalePixels(target, width, height) {
    const frame = target.getImageData(0, 0, width, height);
    const data = frame.data;
    for (let i = 0; i < data.length; i += 4) {
      const gray = Math.round(
        data[i] * 0.299 + data[i + 1] * 0.587 + data[i + 2] * 0.114
      );
      data[i] = gray;
      data[i + 1] = gray;
      data[i + 2] = gray;
    }
    target.putImageData(frame, 0, 0);
  }

  function getGrayPreview(image) {
    if (grayPreviewSource === image && grayPreviewCanvas) return grayPreviewCanvas;

    const width = image.naturalWidth || image.width;
    const height = image.naturalHeight || image.height;
    const scale = Math.min(1, 1600 / Math.max(width, height));
    const canvasElement = document.createElement('canvas');
    canvasElement.width = Math.max(1, Math.round(width * scale));
    canvasElement.height = Math.max(1, Math.round(height * scale));

    const target = canvasElement.getContext('2d');
    target.drawImage(image, 0, 0, canvasElement.width, canvasElement.height);
    applyGrayscalePixels(target, canvasElement.width, canvasElement.height);

    grayPreviewSource = image;
    grayPreviewCanvas = canvasElement;
    return canvasElement;
  }

  /* --------------------------------- dibujo -------------------------------- */

  function currentWatermarkSpec() {
    if (!imageRect || imageRect.w <= 0 || imageRect.h <= 0) return null;
    return {
      text: textInput.value.trim(),
      color: state.textColor,
      opacity: state.textOpacity,
      zoom: state.zoom,
      rotation: state.rotation,
      offsetXRatio: state.offsetX / imageRect.w,
      offsetYRatio: state.offsetY / imageRect.h,
    };
  }

  function drawWatermark(target, rect) {
    const spec = currentWatermarkSpec();
    if (spec) drawWatermarkWithSpec(target, rect, spec);
  }

  function drawWatermarkWithSpec(target, rect, spec) {
    const text = spec.text;
    if (!text || !rect) return;

    const lines = text.split('\n');
    const maxTextWidth = rect.w * 0.96;
    let fontSize = Math.max(Math.min(rect.w, rect.h) * 0.10 * spec.zoom, 8);

    applyTextStyle(target, fontSize);
    const widestLine = lines.reduce(
      (widest, line) => Math.max(widest, target.measureText(line).width),
      0
    );
    if (widestLine > maxTextWidth && widestLine > 0) {
      fontSize = Math.max((fontSize * maxTextWidth) / widestLine, 8);
      applyTextStyle(target, fontSize);
    }

    const tileTextWidth = lines.reduce(
      (widest, line) => Math.max(widest, target.measureText(line).width),
      0
    );
    const lineHeight = fontSize * 1.22;
    const blockHeight = lineHeight * lines.length;
    const tileWidth = Math.max(tileTextWidth + fontSize * 1.8, 1);
    const rowHeight = Math.max(blockHeight + fontSize * 0.8, 1);
    const offsetX = spec.offsetXRatio * rect.w;
    const offsetY = spec.offsetYRatio * rect.h;
    const centerX = rect.x + rect.w / 2 + offsetX;
    const centerY = rect.y + rect.h / 2 + offsetY;

    // Radio suficiente para cubrir la página aunque el patrón esté girado.
    const coverage = Math.hypot(rect.w, rect.h) +
      Math.hypot(offsetX, offsetY) +
      Math.max(tileWidth, rowHeight);
    const columns = Math.max(1, Math.min(60, Math.ceil(coverage / tileWidth)));
    const rows = Math.max(1, Math.min(60, Math.ceil(coverage / rowHeight)));

    target.save();
    target.beginPath();
    target.rect(rect.x, rect.y, rect.w, rect.h);
    target.clip();
    target.translate(centerX, centerY);
    target.rotate((spec.rotation * Math.PI) / 180);
    target.textAlign = 'center';
    target.textBaseline = 'middle';
    target.lineJoin = 'round';
    const lightText = textLuminance(spec.color) > 0.55;
    target.strokeStyle = lightText ? 'rgba(0, 0, 0, 0.55)' : 'rgba(255, 255, 255, 0.65)';
    target.lineWidth = Math.max(fontSize * 0.07, 1);
    target.fillStyle = spec.color;
    target.globalAlpha = spec.opacity;
    target.shadowColor = 'rgba(0, 0, 0, 0.55)';
    target.shadowBlur = fontSize * 0.18;
    target.shadowOffsetY = fontSize * 0.06;

    for (let row = -rows; row <= rows; row++) {
      for (let column = -columns; column <= columns; column++) {
        const tileX = column * tileWidth;
        const tileY = row * rowHeight;
        lines.forEach((line, index) => {
          const y = tileY - blockHeight / 2 + lineHeight / 2 + index * lineHeight;
          target.strokeText(line, tileX, y);
          target.fillText(line, tileX, y);
        });
      }
    }
    target.restore();
  }

  function draw() {
    const width = preview.clientWidth;
    const height = preview.clientHeight;
    if (!width || !height) return;

    const dpr = Math.min(window.devicePixelRatio || 1, 3);
    const pixelWidth = Math.round(width * dpr);
    const pixelHeight = Math.round(height * dpr);
    if (canvas.width !== pixelWidth || canvas.height !== pixelHeight) {
      canvas.width = pixelWidth;
      canvas.height = pixelHeight;
    }

    context.setTransform(dpr, 0, 0, dpr, 0, 0);
    context.clearRect(0, 0, width, height);
    context.fillStyle = '#0d0f14';
    context.fillRect(0, 0, width, height);

    imageRect = null;
    if (!state.image) return;

    const imageWidth = state.image.naturalWidth || state.image.width;
    const imageHeight = state.image.naturalHeight || state.image.height;
    if (!imageWidth || !imageHeight) return;

    const scale = Math.min(width / imageWidth, height / imageHeight);
    const drawWidth = imageWidth * scale;
    const drawHeight = imageHeight * scale;
    imageRect = {
      x: (width - drawWidth) / 2,
      y: (height - drawHeight) / 2,
      w: drawWidth,
      h: drawHeight,
    };

    const imageToDraw = state.gray ? getGrayPreview(state.image) : state.image;
    context.drawImage(imageToDraw, imageRect.x, imageRect.y, drawWidth, drawHeight);

    drawWatermark(context, imageRect);
  }

  /* ------------------------------- exportar -------------------------------- */

  function canvasToBlob(canvasElement, type, quality) {
    return new Promise((resolve, reject) => {
      canvasElement.toBlob(
        (blob) => {
          if (blob) resolve(blob);
          else reject(new Error('No se pudo generar el archivo'));
        },
        type,
        quality
      );
    });
  }

  function downloadBlob(blob, extension, message) {
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    const stamp = new Date().toISOString().replace(/[:T]/g, '-').slice(0, 19);
    link.href = url;
    link.download = `marca_agua_${stamp}.${extension}`;
    document.body.appendChild(link);
    link.click();
    link.remove();
    window.setTimeout(() => URL.revokeObjectURL(url), 1500);
    showToast(message);
  }

  async function exportImage() {
    if (!state.image) return;

    const imageWidth = state.image.naturalWidth || state.image.width;
    const imageHeight = state.image.naturalHeight || state.image.height;
    if (!imageWidth || !imageHeight) return;

    const spec = currentWatermarkSpec();
    const output = document.createElement('canvas');
    output.width = imageWidth;
    output.height = imageHeight;
    const outputContext = output.getContext('2d');

    outputContext.drawImage(state.image, 0, 0, imageWidth, imageHeight);
    if (state.gray) applyGrayscalePixels(outputContext, imageWidth, imageHeight);
    if (spec) {
      drawWatermarkWithSpec(
        outputContext,
        { x: 0, y: 0, w: imageWidth, h: imageHeight },
        spec
      );
    }

    try {
      const blob = await canvasToBlob(output, 'image/jpeg', 0.95);
      downloadBlob(blob, 'jpg', 'Imagen descargada');
    } catch (error) {
      showToast('No se pudo generar la imagen');
    }
  }

  async function exportPdf() {
    if (!state.pdf) return;
    if (!window.PDFLib || !window.pdfjsLib) {
      showToast('No se pudo cargar el generador de PDF');
      return;
    }

    const spec = currentWatermarkSpec();
    if (!spec) return;

    saveButton.disabled = true;
    pickButton.disabled = true;
    saveButton.textContent = 'Guardando…';
    let source = null;
    let loadingTask = null;

    try {
      loadingTask = pdfjsLib.getDocument({
        data: state.pdf.data.slice(0),
        isEvalSupported: false,
        enableScripting: false,
      });
      source = await loadingTask.promise;
      const pageCount = source.numPages;
      const output = await PDFLib.PDFDocument.create();

      for (let index = 1; index <= pageCount; index++) {
        const page = await source.getPage(index);
        const baseViewport = page.getViewport({ scale: 1 });
        const scale = Math.min(2.5, 2400 / Math.max(baseViewport.width, baseViewport.height));
        const viewport = page.getViewport({ scale });
        const pageCanvas = document.createElement('canvas');
        pageCanvas.width = Math.max(1, Math.ceil(viewport.width));
        pageCanvas.height = Math.max(1, Math.ceil(viewport.height));
        const pageContext = pageCanvas.getContext('2d');

        pageContext.fillStyle = '#ffffff';
        pageContext.fillRect(0, 0, pageCanvas.width, pageCanvas.height);
        await page.render({ canvasContext: pageContext, viewport }).promise;
        if (state.gray) {
          applyGrayscalePixels(pageContext, pageCanvas.width, pageCanvas.height);
        }
        drawWatermarkWithSpec(
          pageContext,
          { x: 0, y: 0, w: pageCanvas.width, h: pageCanvas.height },
          spec
        );

        const jpegBlob = await canvasToBlob(pageCanvas, 'image/jpeg', 0.92);
        const embedded = await output.embedJpg(await jpegBlob.arrayBuffer());
        const outputPage = output.addPage([baseViewport.width, baseViewport.height]);
        outputPage.drawImage(embedded, {
          x: 0,
          y: 0,
          width: baseViewport.width,
          height: baseViewport.height,
        });
        page.cleanup();
      }

      const bytes = await output.save();
      const label = pageCount === 1 ? 'página' : 'páginas';
      downloadBlob(
        new Blob([bytes], { type: 'application/pdf' }),
        'pdf',
        `PDF descargado (${pageCount} ${label})`
      );
    } catch (error) {
      console.error(error);
      showToast('No se pudo generar el PDF');
    } finally {
      if (loadingTask) await loadingTask.destroy();
      saveButton.disabled = !state.image;
      pickButton.disabled = false;
      saveButton.textContent = 'Guardar';
    }
  }

  function exportFile() {
    if (state.pdf) exportPdf();
    else exportImage();
  }

  /* -------------------------------- imagen --------------------------------- */

  function openPicker() {
    fileInput.value = '';
    fileInput.click();
  }

  function setMedia(source, pdfInfo = null) {
    state.image = source;
    state.pdf = pdfInfo;
    grayPreviewCanvas = null;
    grayPreviewSource = null;
    resetTransform();
    emptyState.classList.add('hidden');
    saveButton.disabled = false;
    draw();
    if (!textInput.value.trim()) textInput.focus();
  }

  function loadImageFile(file) {
    const url = URL.createObjectURL(file);
    const image = new Image();

    image.onload = () => {
      URL.revokeObjectURL(url);
      setMedia(image);
    };

    image.onerror = () => {
      URL.revokeObjectURL(url);
      showToast('No se pudo abrir la imagen');
    };

    image.src = url;
  }

  async function loadPdfFile(file) {
    if (!window.pdfjsLib) {
      showToast('No se pudo cargar el lector de PDF');
      return;
    }

    pickButton.disabled = true;
    saveButton.disabled = true;
    showToast('Cargando PDF…');

    try {
      const data = await file.arrayBuffer();
      const loadingTask = pdfjsLib.getDocument({
        data: data.slice(0),
        isEvalSupported: false,
        enableScripting: false,
      });
      const pdf = await loadingTask.promise;
      const pageCount = pdf.numPages;
      const page = await pdf.getPage(1);
      const baseViewport = page.getViewport({ scale: 1 });
      const scale = Math.min(2.5, 2400 / Math.max(baseViewport.width, baseViewport.height));
      const viewport = page.getViewport({ scale });
      const pdfCanvas = document.createElement('canvas');
      pdfCanvas.width = Math.max(1, Math.ceil(viewport.width));
      pdfCanvas.height = Math.max(1, Math.ceil(viewport.height));
      const pdfContext = pdfCanvas.getContext('2d');
      pdfContext.fillStyle = '#ffffff';
      pdfContext.fillRect(0, 0, pdfCanvas.width, pdfCanvas.height);
      await page.render({ canvasContext: pdfContext, viewport }).promise;
      page.cleanup();
      await loadingTask.destroy();
      setMedia(pdfCanvas, { data, pageCount });
      const label = pageCount === 1 ? 'página' : 'páginas';
      showToast(`PDF cargado (${pageCount} ${label}): la marca se aplicará a todas`);
    } catch (error) {
      console.error('Error al abrir el PDF', error);
      showToast('No se pudo abrir el PDF');
    } finally {
      pickButton.disabled = false;
      saveButton.disabled = !state.image;
    }
  }

  function loadFile(file) {
    if (!file) return;
    if (file.type === 'application/pdf' || /\.pdf$/i.test(file.name)) {
      loadPdfFile(file);
    } else {
      loadImageFile(file);
    }
  }

  /* -------------------------------- gestos --------------------------------- */

  function pointOf(event) {
    const rect = preview.getBoundingClientRect();
    return { x: event.clientX - rect.left, y: event.clientY - rect.top };
  }

  function startPinch() {
    const [first, second] = [...pointers.values()];
    if (!first || !second) return;
    const dx = second.x - first.x;
    const dy = second.y - first.y;
    pinch = {
      distance: Math.hypot(dx, dy),
      angle: (Math.atan2(dy, dx) * 180) / Math.PI,
      midX: (first.x + second.x) / 2,
      midY: (first.y + second.y) / 2,
    };
  }

  preview.addEventListener('pointerdown', (event) => {
    if (!state.image) return;
    event.preventDefault();
    preview.setPointerCapture(event.pointerId);
    pointers.set(event.pointerId, pointOf(event));

    if (pointers.size === 1) {
      lastSingle = pointOf(event);
      pinch = null;
    } else {
      startPinch();
    }
  });

  preview.addEventListener('pointermove', (event) => {
    if (!state.image || !pointers.has(event.pointerId)) return;
    event.preventDefault();
    const point = pointOf(event);
    pointers.set(event.pointerId, point);

    if (pointers.size === 1 && lastSingle) {
      state.offsetX += point.x - lastSingle.x;
      state.offsetY += point.y - lastSingle.y;
      lastSingle = point;
      draw();
      return;
    }

    if (pointers.size >= 2 && pinch) {
      const [first, second] = [...pointers.values()];
      const dx = second.x - first.x;
      const dy = second.y - first.y;
      const distance = Math.hypot(dx, dy);
      const angle = (Math.atan2(dy, dx) * 180) / Math.PI;
      const midX = (first.x + second.x) / 2;
      const midY = (first.y + second.y) / 2;

      if (pinch.distance > 0 && distance > 0) {
        state.zoom = clamp(state.zoom * (distance / pinch.distance), MIN_ZOOM, MAX_ZOOM);
      }

      let deltaAngle = angle - pinch.angle;
      while (deltaAngle > 180) deltaAngle -= 360;
      while (deltaAngle < -180) deltaAngle += 360;
      state.rotation = (state.rotation + deltaAngle + 360) % 360;

      state.offsetX += midX - pinch.midX;
      state.offsetY += midY - pinch.midY;

      pinch = { distance, angle, midX, midY };
      draw();
    }
  });

  function endPointer(event) {
    pointers.delete(event.pointerId);
    if (pointers.size === 1) {
      lastSingle = [...pointers.values()][0];
      pinch = null;
    } else if (pointers.size >= 2) {
      startPinch();
    } else {
      lastSingle = null;
      pinch = null;
    }
  }

  preview.addEventListener('pointerup', endPointer);
  preview.addEventListener('pointercancel', endPointer);

  preview.addEventListener(
    'wheel',
    (event) => {
      if (!state.image) return;
      event.preventDefault();
      if (event.shiftKey) {
        state.rotation = (state.rotation + (event.deltaY > 0 ? 5 : -5) + 360) % 360;
      } else {
        state.zoom = clamp(state.zoom * Math.exp(-event.deltaY * 0.0015), MIN_ZOOM, MAX_ZOOM);
      }
      draw();
    },
    { passive: false }
  );

  /* ------------------------------- controles -------------------------------- */

  pickButton.addEventListener('click', openPicker);
  emptyState.addEventListener('click', openPicker);

  fileInput.addEventListener('change', () => {
    const file = fileInput.files && fileInput.files[0];
    loadFile(file);
  });

  textInput.addEventListener('input', () => {
    clearTextButton.hidden = textInput.value.length === 0;
    draw();
  });

  clearTextButton.addEventListener('click', () => {
    textInput.value = '';
    clearTextButton.hidden = true;
    textInput.focus();
    draw();
  });

  graySwitch.addEventListener('change', () => {
    state.gray = graySwitch.checked;
    draw();
  });

  function selectTextColor(value, button) {
    state.textColor = value;
    swatches.querySelectorAll('.swatch').forEach((element) => {
      const selected = element === button;
      element.classList.toggle('selected', selected);
      element.setAttribute('aria-pressed', String(selected));
    });
    draw();
  }

  function buildSwatches() {
    TEXT_COLORS.forEach((entry, index) => {
      const button = document.createElement('button');
      button.type = 'button';
      button.className = 'swatch' + (index === 0 ? ' selected' : '');
      button.style.setProperty('--swatch', entry.value);
      button.dataset.color = entry.value;
      button.title = entry.name;
      button.setAttribute('aria-label', entry.name);
      button.setAttribute('aria-pressed', index === 0 ? 'true' : 'false');
      button.addEventListener('click', () => selectTextColor(entry.value, button));
      swatches.appendChild(button);
    });
  }

  opacitySlider.addEventListener('input', () => {
    state.textOpacity = Number(opacitySlider.value) / 100;
    opacityValue.textContent = `${opacitySlider.value}%`;
    draw();
  });

  buildSwatches();

  saveButton.addEventListener('click', exportFile);

  if ('ResizeObserver' in window) {
    new ResizeObserver(draw).observe(preview);
  } else {
    window.addEventListener('resize', draw);
  }

  draw();
  document.documentElement.dataset.demo = 'ready';
})();
