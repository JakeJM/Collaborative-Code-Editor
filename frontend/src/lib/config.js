export const GATEWAY = 'http://localhost:8080';
export const KC_URL = 'http://localhost:8081';

export function colorFromString(str) {
  const colors = ['#e06c75', '#98c379', '#e5c07b', '#61afef', '#c678dd', '#56b6c2', '#d19a66'];
  let h = 0;
  for (let i = 0; i < str.length; i++) {
    h = ((h * 31) + str.charCodeAt(i)) | 0;
  }
  return colors[Math.abs(h) % colors.length];
}

export function encodePath(p) {
  return p.split('/').map(encodeURIComponent).join('/');
}

export async function apiRequest(token, method, path, body) {
  const res = await fetch(GATEWAY + path, {
    method,
    headers: {
      Authorization: 'Bearer ' + token,
      'Content-Type': 'application/json'
    },
    body: body !== undefined ? JSON.stringify(body) : undefined
  });

  if (!res.ok) {
    const text = await res.text().catch(() => '');
    throw new Error(`${method} ${path} -> ${res.status} ${text}`);
  }
  if (res.status === 204) return null;
  return res.json();
}
