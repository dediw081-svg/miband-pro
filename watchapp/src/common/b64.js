// Pengurai base64 sederhana buatan sendiri (tanpa atob/Buffer).
const CHARS = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/'
const REV = new Int16Array(128)
for (let k = 0; k < 128; k++) REV[k] = -1
for (let k = 0; k < CHARS.length; k++) REV[CHARS.charCodeAt(k)] = k

export function decodeBase64(input) {
  if (typeof input !== 'string' || input.length === 0) throw new Error('base64 kosong')
  let n = input.length
  while (n > 0 && input.charCodeAt(n - 1) === 61) n--
  if (n % 4 === 1) throw new Error('panjang base64 salah')
  const out = new Uint8Array(Math.floor((n * 6) / 8))
  let acc = 0
  let bits = 0
  let pos = 0
  for (let i = 0; i < n; i++) {
    const c = input.charCodeAt(i)
    const v = c < 128 ? REV[c] : -1
    if (v < 0) throw new Error('karakter base64 salah di posisi ' + i)
    acc = (acc << 6) | v
    bits += 6
    if (bits >= 8) {
      bits -= 8
      out[pos] = (acc >> bits) & 255
      pos++
      acc = acc & ((1 << bits) - 1)
    }
  }
  return out
}

export default { decodeBase64 }
