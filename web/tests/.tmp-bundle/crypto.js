// src/lib/crypto.ts
var ADMIN_CODE = "6792";
var LEGACY_ADMIN_CODE = "441";
var ALL_SCOPE_CODE = "ALL";
var BOOTSTRAPPED_ADMIN_EMAIL = "talat2023@gmail.com";
var ROLE_ADMIN = "ADMIN";
var ROLE_EMPLOYEE = "EMPLOYEE";
function normalizeEmployeeCode(rawCode) {
  return rawCode.trim().toUpperCase();
}
function salaryScopeCodeForEmployee(employeeCode) {
  const clean = (employeeCode ?? "").trim();
  if (!clean || clean === ADMIN_CODE || clean === LEGACY_ADMIN_CODE) return ADMIN_CODE;
  return normalizeEmployeeCode(clean);
}
function isValidEmployeeCodeFormat(rawCode) {
  const normalized = normalizeEmployeeCode(rawCode);
  return normalized.length > 0 && normalized.length <= 32 && normalized !== ADMIN_CODE && normalized !== LEGACY_ADMIN_CODE && /^[a-zA-Z0-9_-]+$/.test(normalized);
}
function sha256Fallback(ascii) {
  const bytes = new TextEncoder().encode(ascii);
  const K = new Uint32Array([
    1116352408,
    1899447441,
    3049323471,
    3921009573,
    961987163,
    1508970993,
    2453635748,
    2870763221,
    3624381080,
    310598401,
    607225278,
    1426881987,
    1925078388,
    2162078206,
    2614888103,
    3248222580,
    3835390401,
    4022224774,
    264347078,
    604807628,
    770255983,
    1249150122,
    1555081692,
    1996064986,
    2554220882,
    2821834349,
    2952996808,
    3210313671,
    3336571891,
    3584528711,
    113926993,
    338241895,
    666307205,
    773529912,
    1294757372,
    1396182291,
    1695183700,
    1986661051,
    2177026350,
    2456956037,
    2730485921,
    2820302411,
    3259730800,
    3345764771,
    3516065817,
    3600352804,
    4094571909,
    275423344,
    430227734,
    506948616,
    659060556,
    883997877,
    958139571,
    1322822218,
    1537002063,
    1747873779,
    1955562222,
    2024104815,
    2227730452,
    2361852424,
    2428436474,
    2756734187,
    3204031479,
    3329325298
  ]);
  const H = new Uint32Array([
    1779033703,
    3144134277,
    1013904242,
    2773480762,
    1359893119,
    2600822924,
    528734635,
    1541459225
  ]);
  const bitLen = bytes.length * 8;
  const paddedLen = Math.ceil((bytes.length + 9) / 64) * 64;
  const padded = new Uint8Array(paddedLen);
  padded.set(bytes);
  padded[bytes.length] = 128;
  const view = new DataView(padded.buffer);
  view.setUint32(paddedLen - 8, Math.floor(bitLen / 4294967296), false);
  view.setUint32(paddedLen - 4, bitLen >>> 0, false);
  const w = new Uint32Array(64);
  const rotr = (n, x) => x >>> n | x << 32 - n;
  for (let i = 0; i < paddedLen; i += 64) {
    for (let t = 0; t < 16; t++) {
      w[t] = view.getUint32(i + t * 4, false);
    }
    for (let t = 16; t < 64; t++) {
      const s0 = rotr(7, w[t - 15]) ^ rotr(18, w[t - 15]) ^ w[t - 15] >>> 3;
      const s1 = rotr(17, w[t - 2]) ^ rotr(19, w[t - 2]) ^ w[t - 2] >>> 10;
      w[t] = w[t - 16] + s0 + w[t - 7] + s1 >>> 0;
    }
    let [a, b, c, d, e, f, g, h] = H;
    for (let t = 0; t < 64; t++) {
      const S1 = rotr(6, e) ^ rotr(11, e) ^ rotr(25, e);
      const ch = e & f ^ ~e & g;
      const temp1 = h + S1 + ch + K[t] + w[t] >>> 0;
      const S0 = rotr(2, a) ^ rotr(13, a) ^ rotr(22, a);
      const maj = a & b ^ a & c ^ b & c;
      const temp2 = S0 + maj >>> 0;
      h = g;
      g = f;
      f = e;
      e = d + temp1 >>> 0;
      d = c;
      c = b;
      b = a;
      a = temp1 + temp2 >>> 0;
    }
    H[0] = H[0] + a >>> 0;
    H[1] = H[1] + b >>> 0;
    H[2] = H[2] + c >>> 0;
    H[3] = H[3] + d >>> 0;
    H[4] = H[4] + e >>> 0;
    H[5] = H[5] + f >>> 0;
    H[6] = H[6] + g >>> 0;
    H[7] = H[7] + h >>> 0;
  }
  return Array.from(H).map((x) => x.toString(16).padStart(8, "0")).join("");
}
async function sha256Password(employeeCode, password) {
  const normalizedCode = normalizeEmployeeCode(employeeCode);
  const input = `${normalizedCode}:${password}`;
  if (typeof globalThis.crypto !== "undefined" && globalThis.crypto.subtle) {
    const encoded = new TextEncoder().encode(input);
    const hashBuffer = await globalThis.crypto.subtle.digest("SHA-256", encoded);
    return Array.from(new Uint8Array(hashBuffer)).map((b) => b.toString(16).padStart(2, "0")).join("");
  }
  return sha256Fallback(input);
}
export {
  ADMIN_CODE,
  ALL_SCOPE_CODE,
  BOOTSTRAPPED_ADMIN_EMAIL,
  LEGACY_ADMIN_CODE,
  ROLE_ADMIN,
  ROLE_EMPLOYEE,
  isValidEmployeeCodeFormat,
  normalizeEmployeeCode,
  salaryScopeCodeForEmployee,
  sha256Password
};
