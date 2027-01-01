export async function ensurePyodide() {
  if (window.__pyodide) return window.__pyodide;
  if (window.__pyodideLoading) return window.__pyodideLoading;

  window.__pyodideLoading = new Promise((resolve, reject) => {
    const script = document.createElement('script');
    script.src = 'https://cdn.jsdelivr.net/pyodide/v0.25.0/full/pyodide.js';
    script.onload = async () => {
      try {
        const py = await window.loadPyodide({
          indexURL: 'https://cdn.jsdelivr.net/pyodide/v0.25.0/full/'
        });
        window.__pyodide = py;
        resolve(py);
      } catch (e) {
        reject(e);
      }
    };
    script.onerror = () => reject(new Error('Pyodide script failed to load'));
    document.head.appendChild(script);
  });

  return window.__pyodideLoading;
}
