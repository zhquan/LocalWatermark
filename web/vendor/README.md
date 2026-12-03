# Librerías de PDF

Archivos locales usados por la demo web para procesar todas las páginas de un
PDF:

- [PDF.js](https://mozilla.github.io/pdf.js/) 6.5.438, licencia Apache-2.0
  (ver `LICENSE`): `pdf.min.mjs` y `pdf.worker.min.mjs`, para renderizar cada
  página. La carga usa `isEvalSupported: false` y `enableScripting: false`.
- [pdf-lib](https://pdf-lib.js.org/) 1.17.1, licencia MIT (ver
  `LICENSE-pdf-lib.md`): `pdf-lib.min.js`, para generar el PDF final con todas
  las páginas marcadas. No se usa para cargar PDFs de entrada.
